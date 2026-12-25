package com.lqk.core.update.data

import java.io.File

sealed class UpdateState(open val info: AppVersionInfo? = null) {
    data object Idle : UpdateState()
    data class Available(override val info: AppVersionInfo) : UpdateState(info)
    data object Dismissed : UpdateState()
    data class Downloading(val progress: Int, override val info: AppVersionInfo) : UpdateState(info) // 0 ~ 100
    data class ReadyToInstall(val apkFile: File, override val info: AppVersionInfo) : UpdateState(info)
    data class DownloadError(val message: String, override val info: AppVersionInfo) : UpdateState(info)
    data class CheckFailed(val message: String) : UpdateState()
}