package com.cw.remote.download.app.net

import com.cw.remote.download.app.data.AppVersionInfo
import com.cw.remote.download.app.data.UpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * 升级功能的数据层接口，便于在测试中替换为假实现。
 */
interface UpdateRepository {
    suspend fun checkUpdate(): AppVersionInfo
    fun downloadApk(info: AppVersionInfo, targetFile: File): Flow<UpdateState>
}

class UpdateRepositoryImpl(
    private val api: UpdateWebService,
    private val downloadClient: OkHttpClient,
) : UpdateRepository {

    override suspend fun checkUpdate(): AppVersionInfo = api.getLatestVersion()

    override fun downloadApk(info: AppVersionInfo, targetFile: File): Flow<UpdateState> = flow {
        emit(UpdateState.Downloading(0, info))
        val request = Request.Builder()
            .url(info.downloadUrl)
            .header("Referer", "https://19891030.xyz")
            .build()
        val call = downloadClient.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty response body")
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastProgress = -1

                body.byteStream().use { input ->
                    targetFile.outputStream().use { output ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            // 协程被取消后尽快中断阻塞的 read（配合 catch 里的 call.cancel()）
                            currentCoroutineContext().ensureActive()
                            val bytesRead = input.read(buffer)
                            if (bytesRead == -1) break
                            output.write(buffer, 0, bytesRead)
                            downloadedBytes += bytesRead
                            if (totalBytes > 0) {
                                val progress = ((downloadedBytes * 100) / totalBytes).toInt()
                                if (progress != lastProgress) {
                                    lastProgress = progress
                                    emit(UpdateState.Downloading(progress, info))
                                }
                            }
                        }
                    }
                }
                if (totalBytes > 0 && downloadedBytes != totalBytes) {
                    throw IOException("下载不完整: $downloadedBytes/$totalBytes")
                }
            }
            if (!targetFile.isApkFile()) {
                throw IOException("下载的文件不是有效的 APK")
            }
            emit(UpdateState.ReadyToInstall(targetFile, info))
        } catch (e: CancellationException) {
            call.cancel()
            targetFile.delete()
            throw e
        } catch (e: Exception) {
            targetFile.delete()
            throw e
        }
    }.flowOn(Dispatchers.IO)
}

private fun File.isApkFile(): Boolean {
    return !(!exists() || length() < 2) && inputStream().use { input ->
        input.read() == 'P'.code && input.read() == 'K'.code
    }
}
