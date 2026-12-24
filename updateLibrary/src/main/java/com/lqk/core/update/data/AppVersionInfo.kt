package com.lqk.core.update.data

data class AppVersionInfo(
    val versionCode: Int,
    val versionName: String,
    val forceUpdate: Boolean,
    val downloadUrl: String,
    val updateLog: String,
)
