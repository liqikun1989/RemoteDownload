package com.cw.remote.download.app

import android.app.Application
import coil.ImageLoader
import coil.decode.VideoFrameDecoder

object ImageLoaderHolder {
    lateinit var instance: ImageLoader
}

class MyApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // 创建全局 ImageLoader，并添加视频帧解码器
        val imageLoader = ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory()) // 关键：启用视频帧解码
            }
            .build()

        // 将全局 ImageLoader 保存起来，供 Compose 使用
        ImageLoaderHolder.instance = imageLoader
    }
}