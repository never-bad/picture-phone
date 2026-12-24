package com.family.videotel.sync

import com.family.videotel.data.ApiResponse
import com.family.videotel.data.DeviceConfig
import com.family.videotel.data.EmptyData
import com.family.videotel.data.RegisterResult
import com.family.videotel.data.ReportRequest
import retrofit2.http.Body
import retrofit2.http.POST

/** 平板端 API（device_0001..0003，无口令，device_id 区分） */
interface VtelApi {

    @POST("api/device/register")
    suspend fun register(@Body body: RegisterBody): ApiResponse<RegisterResult>

    @POST("api/device/pull_config")
    suspend fun pullConfig(@Body body: PullBody): ApiResponse<DeviceConfig>

    @POST("api/device/report")
    suspend fun report(@Body body: ReportRequest): ApiResponse<EmptyData>

    @POST("api/device/upload_workflow")
    suspend fun uploadWorkflow(@Body body: UploadWorkflowBody): ApiResponse<EmptyData>

    @kotlinx.serialization.Serializable
    data class RegisterBody(val name: String)

    @kotlinx.serialization.Serializable
    data class PullBody(val deviceId: String, val version: Int)

    /** 工作流录制上传：steps 为 v2 剧本步骤数组（服务端兼容升格旧版扁平步骤） */
    @kotlinx.serialization.Serializable
    data class UploadWorkflowBody(
        val deviceId: String,
        val recordedAt: Long,
        val steps: kotlinx.serialization.json.JsonElement,
        val version: Int = 2,
    )
}
