package com.cw.remote.download.app.data

import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Available(val info: AppVersionInfo) : UpdateState
    data object Dismissed : UpdateState
    data class Downloading(val progress: Int, val info: AppVersionInfo) : UpdateState // 0 ~ 100
    data class ReadyToInstall(val apkFile: File, val info: AppVersionInfo) : UpdateState
    data class Error(val message: String, val info: AppVersionInfo) : UpdateState
}