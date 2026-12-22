package com.cw.remote.download.app

import com.cw.remote.download.app.net.UpdateRepository
import com.cw.remote.download.app.net.UpdateRepositoryImpl
import com.cw.remote.download.app.net.UpdateWebService
import com.cw.remote.download.app.net.GsonTypeAdapterFactory
import com.google.gson.GsonBuilder
import com.google.gson.Strictness
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 应用级依赖容器（手动 DI 的 composition root）。
 * 所有单例依赖都在这里懒加载并统一装配，ViewModel / Activity 不再自己创建网络组件。
 */
object AppContainer {

    // 1. 线程安全懒加载默认 OkHttpClient（使用系统安全的 HTTPS 校验）
    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    // 2. 派生专用于下载大文件 APK 的客户端（共享连接池，仅放宽读取超时）
    val downloadClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .readTimeout(5, TimeUnit.MINUTES)
            .build()
    }

    private val gsonConverterFactory: GsonConverterFactory by lazy {
        val gson = GsonBuilder()
            .setStrictness(Strictness.LENIENT)
            .registerTypeAdapterFactory(GsonTypeAdapterFactory())
            .create()
        GsonConverterFactory.create(gson)
    }

    // 3. 专用于检查 App 升级的 Retrofit 实例（指向你的搬瓦工 + CF 域名）
    private val updateRetrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl("https://19891030.xyz")
            .addConverterFactory(gsonConverterFactory)
            .client(okHttpClient)
            .build()
    }

    private val updateApi: UpdateWebService by lazy {
        updateRetrofit.create(UpdateWebService::class.java)
    }

    val updateRepository: UpdateRepository by lazy {
        UpdateRepositoryImpl(api = updateApi, downloadClient = downloadClient)
    }
}
