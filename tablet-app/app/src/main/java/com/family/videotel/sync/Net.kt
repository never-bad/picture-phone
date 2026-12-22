package com.family.videotel.sync

import com.family.videotel.data.LocalStore
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/** Retrofit/OkHttp 工厂：baseUrl 以本地存储的服务端地址为准（可为空，空则同步不发起） */
object Net {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun api(store: LocalStore): VtelApi? {
        val base = store.serverUrl
        if (base.isBlank()) return null
        val url = if (base.endsWith("/")) base else "$base/"
        return Retrofit.Builder()
            .baseUrl(url)
            .client(okHttp())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(VtelApi::class.java)
    }

    /** 图片/媒体下载客户端（media_0001，GET 带 ETag 服务端缓存） */
    fun mediaClient(): OkHttpClient = okHttp()
}
