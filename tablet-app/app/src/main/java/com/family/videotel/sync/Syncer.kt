package com.family.videotel.sync

import com.family.videotel.data.DeviceConfig
import com.family.videotel.data.ExecutedCommand
import com.family.videotel.data.LocalStore
import com.family.videotel.keep.CommandExecutor
import com.family.videotel.util.AppLog
import com.family.videotel.util.EventBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 配置同步器（详设 §7.6）：注册 → 拉配置 → 落缓存/白名单/设置 → 下载照片 → 执行指令 → 回报。
 * 全流程失败静默重试（规则 §7），不弹任何提示。
 */
class Syncer(
    private val store: LocalStore,
    private val cache: PhotoCache,
    private val commands: CommandExecutor,
) {

    /** 串行化同步轮次：网络回调补拉与 60s 轮询可能并发，竞态会弄丢照片/错乱版本号 */
    private val syncMutex = Mutex()

    /** 一轮完整同步；返回 true 表示本轮有进展（配置有更新并已生效） */
    suspend fun syncOnce(): Boolean = withContext(Dispatchers.IO) {
        syncMutex.withLock {
        val api = Net.api(store) ?: run {
            AppLog.d("未配置服务端地址，跳过同步")
            return@withContext false
        }
        try {
            // 1. 注册（幂等，已持久化后不再发起）
            ensureRegistered(api)

            // 2. 按版本拉配置
            val resp = api.pullConfig(VtelApi.PullBody(store.deviceId!!, store.syncedVersion))
            if (resp.code != 200) {
                AppLog.e("拉配置失败 code=${resp.code} ${resp.message}")
                drainReport(api)
                return@withContext false
            }
            val config = resp.data ?: run {
                drainReport(api)
                return@withContext false
            }

            val changed = config.latestVersion > store.syncedVersion
            if (changed) applyConfig(api, config)

            // 3. 心跳与待上报队列（每轮都发）
            drainReport(api)
            drainWorkflow(api)
            changed
        } catch (e: Exception) {
            // 断网静默：恢复后第一次轮询全量补齐（详设 §7.6）
            AppLog.d("同步轮询失败：${e.message}")
            false
        }
        }
    }

    private suspend fun ensureRegistered(api: VtelApi) {
        if (store.deviceId != null) return
        val resp = api.register(VtelApi.RegisterBody(android.os.Build.MODEL ?: "平板"))
        val id = resp.data?.deviceId
        if (resp.code == 200 && id != null) {
            store.deviceId = id
            AppLog.i("设备注册成功")
        } else {
            throw IllegalStateException("注册失败 code=${resp.code}")
        }
    }

    private suspend fun applyConfig(api: VtelApi, config: DeviceConfig) {
        val baseUrl = store.serverUrl
        // 照片先落缓存再切界面，避免断网期间引用缺失文件
        val cacheOk = cache.syncPhotos(config.photos, baseUrl)
        if (!cacheOk) {
            AppLog.d("照片缓存未完整，本轮延迟生效")
            return // 不推进版本号，下轮重拉直到照片齐
        }
        store.lastConfig = json.encodeToString(DeviceConfig.serializer(), config)
        store.whitelistNames = config.whitelistNames
        config.settings?.let { store.settings = it }
        // 拨打剧本下发：落本地缓存（离线可拨打）+ 引擎即时换装；null 视为清空（回退硬编码）
        val scriptRaw = config.script?.toString()
        store.scriptJson = scriptRaw
        if (!com.family.videotel.wechat.WorkflowEngine.loadScript(scriptRaw)) {
            AppLog.d("无可用拨打剧本，工作流引擎回退硬编码流程")
        }

        store.syncedVersion = config.latestVersion
        AppLog.i("配置已生效 version=${config.latestVersion}")
        EventBus.emitConfigChanged()

        // 指令在配置生效后执行（详设 §7.6：先看到新配置、后重启/解锁）。
        // 先记录结果并回报，再执行副作用——restart_app 会自杀进程，回报必须先行
        for (cmd in config.pendingCommands) {
            store.enqueueExecutedCommand(
                ExecutedCommand(cmd.commandId, "executed", cmd.action)
            )
        }
        if (config.pendingCommands.isNotEmpty()) {
            drainReport(api)
            for (cmd in config.pendingCommands) {
                if (!commands.execute(cmd.action)) {
                    // 执行失败（罕见）：登记失败结果，下一轮补报
                    store.enqueueExecutedCommand(
                        ExecutedCommand(cmd.commandId, "failed", cmd.action)
                    )
                }
            }
        }
    }

    private suspend fun drainReport(api: VtelApi) {
        val cmds = store.pendingExecutedCommands
        val events = store.pendingCallEvents
        if (cmds.isEmpty() && events.isEmpty() && store.syncedVersion == 0) return
        try {
            val resp = api.report(
                com.family.videotel.data.ReportRequest(
                    deviceId = store.deviceId ?: return,
                    syncedVersion = store.syncedVersion.takeIf { it > 0 },
                    executedCommands = cmds,
                    callEvents = events,
                )
            )
            if (resp.code == 200) {
                store.pendingExecutedCommands = emptyList()
                store.pendingCallEvents = emptyList()
            }
        } catch (e: Exception) {
            AppLog.d("上报失败，下轮重试：${e.message}")
        }
    }

    private suspend fun drainWorkflow(api: VtelApi) {
        val raw = store.pendingWorkflow ?: return
        try {
            // pendingWorkflow 为完整 v2 剧本对象（version/recordedAt/source/steps）
            val obj = json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonObject
                ?: run { store.pendingWorkflow = null; return }
            val steps = obj["steps"] ?: run { store.pendingWorkflow = null; return }
            val recordedAt = (obj["recordedAt"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                ?.toLongOrNull() ?: System.currentTimeMillis()
            val resp = api.uploadWorkflow(
                VtelApi.UploadWorkflowBody(
                    deviceId = store.deviceId ?: return,
                    recordedAt = recordedAt,
                    steps = steps,
                    version = (obj["version"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 2,
                )
            )
            if (resp.code == 200) {
                store.pendingWorkflow = null
                AppLog.i("工作流录制已上传服务端")
            }
        } catch (e: Exception) {
            AppLog.d("工作流上传失败，下轮重试：${e.message}")
        }
    }

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
}
