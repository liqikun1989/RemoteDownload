package com.lqk.core.update

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import com.lqk.core.update.data.AppVersionInfo
import com.lqk.core.update.data.UpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

class UpdateManager(
    context: Context,
    private val container: UpdateContainer
) {
    private val appContext = context.applicationContext
    private val repository = container.updateRepository

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private val checkMutex = Mutex()

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    suspend fun checkUpdate(silent: Boolean = true) {
        // 下载中 / 待安装不能被重新检查覆盖状态；其余状态（包括 Dismissed、CheckFailed）允许再次检查
        if (isDownloadState(_updateState.value)) return
        if (!checkMutex.tryLock()) return
        try {
            try {
                val appVersionInfo = repository.checkUpdate(container.config.normalizedJsonPath)
                // 网络请求期间可能已经进入下载，避免把下载状态覆盖回 Available / Dismissed
                if (isDownloadState(_updateState.value)) return
                if (currentVersionCode() < appVersionInfo.versionCode.toLong()) {
                    _updateState.update { UpdateState.Available(appVersionInfo) }
                } else {
                    _updateState.update { UpdateState.Dismissed }
                }
            } catch (e: CancellationException) {
                // 协程被正常取消时必须重新抛出，不能吞掉
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "checkUpdate failed", e)
                if (!silent && !isDownloadState(_updateState.value)) {
                    // 仅在非静默（如手动点击检查）模式下更新为 Error 状态弹窗提示
                    _updateState.update {
                        UpdateState.CheckFailed(message = "检查更新失败，请检查网络连接")
                    }
                }
            }
        } finally {
            checkMutex.unlock()
        }
    }

    fun dismissUpdate(appVersionInfo: AppVersionInfo) {
        if (!appVersionInfo.forceUpdate) {
            _updateState.update { UpdateState.Dismissed }
        }
    }

    fun startUpdate(appVersionInfo: AppVersionInfo) {
        val state = _updateState.value
        if (state !is UpdateState.Available && state !is UpdateState.DownloadError) return

        downloadJob?.cancel()
        downloadJob = downloadScope.launch {
            try {
                delay(300L.milliseconds)
                val dir = appContext.externalCacheDir ?: appContext.cacheDir
                val safeVersion = appVersionInfo.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val prefix = container.config.apkFileNamePrefix
                val targetFile = File(dir, "${prefix}_v${safeVersion}.apk")

                // 直接复用你原本返回 Flow<UpdateState> 的 downloadApk 方法
                repository.downloadApk(appVersionInfo, targetFile).collect { newState ->
                    _updateState.update { newState }
                }
            } catch (e: CancellationException) {
                // 主动调用 cancelDownload() 触发的取消，正常忽略
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "downloadApk failed", e)
                _updateState.update {
                    UpdateState.DownloadError(message = "下载失败，请检查网络后重试", info = appVersionInfo)
                }
            }
        }
    }

    fun cancelDownload() {
        val state = _updateState.value
        if (state !is UpdateState.Downloading || state.info.forceUpdate) return
        downloadJob?.cancel()
        downloadJob = null
        _updateState.update { UpdateState.Dismissed }
    }

    /**
     * 释放下载协程作用域。
     * 若 Manager 不再使用（例如作为 ViewModel 局部对象），应调用此方法避免后台下载继续运行。
     */
    fun release() {
        downloadJob?.cancel()
        downloadJob = null
        downloadScope.cancel()
    }

    fun installApk(apkFile: File) {
        if (!apkFile.exists()) {
            toast("安装包不存在，请重新下载")
            return
        }
        // Android 8+ 需要「安装未知应用」权限，未授权时引导用户去系统设置
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            toast("请允许本应用安装未知应用后重试")
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    "package:${appContext.packageName}".toUri()
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
            } catch (e: Exception) {
                Log.w(TAG, "open install permission settings failed", e)
            }
            return
        }
        try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "install apk failed", e)
            toast("无法启动安装器")
        }
    }

    @Suppress("DEPRECATION")
    private fun currentVersionCode(): Long =
        PackageInfoCompat.getLongVersionCode(
            appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        )

    private fun isDownloadState(state: UpdateState): Boolean =
        state is UpdateState.Downloading || state is UpdateState.ReadyToInstall

    private fun toast(message: String) {
        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val TAG = "UpdateManager"
    }
}
