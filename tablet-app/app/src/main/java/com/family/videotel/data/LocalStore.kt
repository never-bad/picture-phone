package com.family.videotel.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * 本地存储（规则 §8）：device_id、服务端地址、etag 快照、白名单、待上报事件/指令、配置快照。
 * 禁止本地数据库——配置真相在服务端，本地只做缓存。
 */
class LocalStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("videotel", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    var deviceId: String?
        get() = prefs.getString(KEY_DEVICE_ID, null)
        set(value) = prefs.edit().putString(KEY_DEVICE_ID, value).apply()

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER_URL, null) ?: ""
        set(value) = prefs.edit().putString(KEY_SERVER_URL, value).apply()

    var syncedVersion: Int
        get() = prefs.getInt(KEY_SYNCED_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_SYNCED_VERSION, value).apply()

    /** 本地缓存照片文件名 → etag，用于增量下载比对 */
    var cachedEtags: Map<String, String>
        get() = prefs.getString(KEY_ETAGS, null)?.let { runCatching {
            json.decodeFromString(EtagMapSerializer, it)
        }.getOrNull() } ?: emptyMap()
        set(value) = prefs.edit().putString(KEY_ETAGS, json.encodeToString(EtagMapSerializer, value)).apply()

    /** 家人白名单备注名（来自配置同步，自动接听比对用） */
    var whitelistNames: List<String>
        get() = prefs.getString(KEY_WHITELIST, null)?.let { runCatching {
            json.decodeFromString(StrListSerializer, it)
        }.getOrNull() } ?: emptyList()
        set(value) = prefs.edit().putString(KEY_WHITELIST, json.encodeToString(StrListSerializer, value)).apply()

    /** 拨打/接听待上报事件队列（重启不丢） */
    var pendingCallEvents: List<CallEvent>
        get() = prefs.getString(KEY_CALL_EVENTS, null)?.let { runCatching {
            json.decodeFromString(CallEventListSerializer, it)
        }.getOrNull() } ?: emptyList()
        set(value) = prefs.edit().putString(KEY_CALL_EVENTS, json.encodeToString(CallEventListSerializer, value)).apply()

    /** 待上报的远程指令执行结果 */
    var pendingExecutedCommands: List<ExecutedCommand>
        get() = prefs.getString(KEY_EXEC_CMDS, null)?.let { runCatching {
            json.decodeFromString(ExecCmdListSerializer, it)
        }.getOrNull() } ?: emptyList()
        set(value) = prefs.edit().putString(KEY_EXEC_CMDS, json.encodeToString(ExecCmdListSerializer, value)).apply()

    var lastConfig: String
        get() = prefs.getString(KEY_LAST_CONFIG, null) ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_CONFIG, value).apply()

    /** 待上传的工作流录制 JSON（WorkflowRecorder 产出，Syncer 上报成功后清除；重启不丢） */
    var pendingWorkflow: String?
        get() = prefs.getString(KEY_PENDING_WORKFLOW, null)
        set(value) = prefs.edit().putString(KEY_PENDING_WORKFLOW, value).apply()

    /** 专用机锁定状态：true = 返回键不退出照片墙（默认锁定） */
    var lockEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCK, true)
        set(value) = prefs.edit().putBoolean(KEY_LOCK, value).apply()

    /** 录制期临时解锁的残留标记（崩溃后 KeepAliveService 启动时据此恢复锁定） */
    var recordingUnlocked: Boolean
        get() = prefs.getBoolean(KEY_REC_UNLOCKED, false)
        set(value) = prefs.edit().putBoolean(KEY_REC_UNLOCKED, value).apply()

    /** 服务端下发的拨打剧本 JSON 缓存（WorkflowEngine 离线可按最近版本执行；空 = 回退硬编码流程） */
    var scriptJson: String?
        get() = prefs.getString(KEY_SCRIPT, null)
        set(value) = prefs.edit().putString(KEY_SCRIPT, value).apply()

    /** 最近一次下发到照片墙的设置快照（供接听监测读取，避免每次解析整包配置） */
    var settings: SettingsDto
        get() = prefs.getString(KEY_SETTINGS, null)?.let { runCatching {
            json.decodeFromString(SettingsDto.serializer(), it)
        }.getOrNull() } ?: SettingsDto()
        set(value) = prefs.edit().putString(KEY_SETTINGS, json.encodeToString(SettingsDto.serializer(), value)).apply()

    fun enqueueCallEvent(event: CallEvent) {
        pendingCallEvents = (pendingCallEvents + event).takeLast(200)
    }

    fun enqueueExecutedCommand(cmd: ExecutedCommand) {
        pendingExecutedCommands = (pendingExecutedCommands + cmd).takeLast(50)
    }

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_SYNCED_VERSION = "synced_version"
        private const val KEY_ETAGS = "cached_etags"
        private const val KEY_WHITELIST = "whitelist_names"
        private const val KEY_CALL_EVENTS = "pending_call_events"
        private const val KEY_EXEC_CMDS = "pending_exec_cmds"
        private const val KEY_LAST_CONFIG = "last_config"
        private const val KEY_PENDING_WORKFLOW = "pending_workflow"
        private const val KEY_LOCK = "lock_enabled"
        private const val KEY_REC_UNLOCKED = "recording_unlocked"
        private const val KEY_SCRIPT = "script_cache"
        private const val KEY_SETTINGS = "settings_snapshot"
        private val EtagMapSerializer = MapSerializer(String.serializer(), String.serializer())
        private val StrListSerializer = ListSerializer(String.serializer())
        private val CallEventListSerializer = ListSerializer(CallEvent.serializer())
        private val ExecCmdListSerializer = ListSerializer(ExecutedCommand.serializer())
    }
}
