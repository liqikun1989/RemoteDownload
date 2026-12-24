package com.lqk.core.update

import com.google.gson.GsonBuilder
import com.google.gson.Strictness
import com.lqk.core.update.data.UpdateConfig
import com.lqk.core.update.net.GsonTypeAdapterFactory
import com.lqk.core.update.net.UpdateRepository
import com.lqk.core.update.net.UpdateRepositoryImpl
import com.lqk.core.update.net.UpdateWebService
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 应用级依赖容器（手动 DI 的 composition root）。
 * 所有单例依赖都在这里懒加载并统一装配，ViewModel / Activity 不再自己创建网络组件。
 */
class UpdateContainer(val config: UpdateConfig) {

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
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

    private val updateRetrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(config.normalizedBaseUrl)
            .addConverterFactory(gsonConverterFactory)
            .client(okHttpClient)
            .build()
    }

    private val updateApi: UpdateWebService by lazy {
        updateRetrofit.create(UpdateWebService::class.java)
    }

    val updateRepository: UpdateRepository by lazy {
        UpdateRepositoryImpl(
            api = updateApi,
            downloadClient = downloadClient,
            referer = config.referer
        )
    }
}
