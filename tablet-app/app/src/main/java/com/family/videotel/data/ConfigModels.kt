package com.family.videotel.data

import kotlinx.serialization.Serializable

/**
 * 服务端 /api/device 契约模型（字段 camelCase，见 doc/apiDoc/vtel-api.md device_0001..0003）。
 * 所有响应壳 ApiResponse 只取 data；非 200 抛 ApiError。
 */
@Serializable
data class ApiResponse<T>(
    val code: Int,
    val message: String = "",
    val data: T? = null,
)

/** device_0001 设备注册响应 */
@Serializable
data class RegisterResult(val deviceId: String)

/** device_0002 拉取配置响应（版本相同时仅 latestVersion，其余为 null） */
@Serializable
data class DeviceConfig(
    val latestVersion: Int,
    val contacts: List<ContactDto> = emptyList(),
    val photos: List<PhotoDto> = emptyList(),
    val photoLayout: PhotoLayout? = null,
    val whitelistNames: List<String> = emptyList(),
    val settings: SettingsDto? = null,
    /** 服务端下发的拨打剧本（dial_workflow 内容；null = 未录制过/未启用） */
    val script: kotlinx.serialization.json.JsonObject? = null,
    val pendingCommands: List<PendingCommandDto> = emptyList(),
)

@Serializable
data class ContactDto(
    val contactId: Int,
    val name: String,
    val avatarFile: String? = null,
    val isFamily: Boolean = false,
)

@Serializable
data class PhotoDto(
    val photoId: Int,
    val fileName: String,
    val etag: String,
    val kind: String,
)

/** 照片布局（详设 §7.5）：grid 为拨打网格、album 为相册带，各按 page 升序 + sort 升序渲染 */
@Serializable
data class PhotoLayout(
    val grid: List<LayoutGridItem> = emptyList(),
    val album: List<LayoutAlbumItem> = emptyList(),
)

@Serializable
data class LayoutGridItem(
    val photoId: Int,
    val file: String,
    val contactId: Int? = null,
    val big: Boolean = false,
    val page: Int = 0,
    val sort: Int = 0,
)

@Serializable
data class LayoutAlbumItem(
    val photoId: Int,
    val file: String,
    val page: Int = 0,
    val sort: Int = 0,
)

/** 开关与设置（免打扰时段随配置下发，平板按本地时间判断） */
@Serializable
data class SettingsDto(
    val autoAnswer: Boolean = true,
    val autoSpeakerphone: Boolean = true,
    val dndEnabled: Boolean = false,
    val dndStart: String = "21:00",
    val dndEnd: String = "07:00",
    val uiTheme: String = "dark",
    /** 工作流引擎灰度开关（默认关：false 时拨打 100% 走硬编码流程，可随时回退） */
    val workflowEngineEnabled: Boolean = false,
)

/** 远程指令：随配置拉取一次性下发（service 置 pending），执行结果经 report 回报 */
@Serializable
data class PendingCommandDto(
    val commandId: Int,
    val action: String,
)

// ---------- device_0003 上报 ----------

@Serializable
data class ReportRequest(
    val deviceId: String,
    val syncedVersion: Int? = null,
    val executedCommands: List<ExecutedCommand> = emptyList(),
    val callEvents: List<CallEvent> = emptyList(),
)

@Serializable
data class ExecutedCommand(
    val commandId: Int,
    val status: String,
    val result: String = "",
)

/** 拨打/接听事件：event 取值 dial_fail / dial_timeout / answer / unknown_caller（apiDoc device_0003） */
@Serializable
data class CallEvent(
    val event: String,
    val contactName: String = "",
    val ts: String = "",
)

@Serializable
data class EmptyData(val latestVersion: Int? = null)
