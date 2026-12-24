package com.lqk.core.update.net

import com.lqk.core.update.data.AppVersionInfo
import com.lqk.core.update.data.UpdateState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 升级功能的数据层接口，便于在测试中替换为假实现。
 */
interface UpdateRepository {
    suspend fun checkUpdate(jsonPath: String): AppVersionInfo
    fun downloadApk(info: AppVersionInfo, targetFile: File): Flow<UpdateState>
}

internal class UpdateRepositoryImpl(
    private val api: UpdateWebService,
    private val downloadClient: OkHttpClient,
    private val referer: String,
) : UpdateRepository {

    override suspend fun checkUpdate(jsonPath: String): AppVersionInfo = api.getLatestVersion(jsonPath)

    override fun downloadApk(info: AppVersionInfo, targetFile: File): Flow<UpdateState> = callbackFlow {
        val completed = AtomicBoolean(false)
        trySendBlocking(UpdateState.Downloading(0, info))
        val request = Request.Builder()
            .url(info.downloadUrl)
            .header("Referer", referer)
            .build()
        val call = downloadClient.newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!completed.get()) targetFile.delete()
                close(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { resp ->
                        if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                        val body = resp.body ?: throw IOException("Empty response body")
                        val totalBytes = body.contentLength()
                        var downloadedBytes = 0L
                        var lastProgress = -1

                        body.byteStream().use { input ->
                            targetFile.outputStream().use { output ->
                                val buffer = ByteArray(8 * 1024)
                                while (true) {
                                    if (call.isCanceled()) throw IOException("下载已取消")
                                    val bytesRead = input.read(buffer)
                                    if (bytesRead == -1) break
                                    output.write(buffer, 0, bytesRead)
                                    downloadedBytes += bytesRead
                                    if (totalBytes > 0) {
                                        val progress = ((downloadedBytes * 100) / totalBytes).toInt()
                                        if (progress != lastProgress) {
                                            lastProgress = progress
                                            trySendBlocking(UpdateState.Downloading(progress, info))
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
                    val result = trySendBlocking(UpdateState.ReadyToInstall(targetFile, info))
                    if (result.isSuccess) completed.set(true)
                    close()
                } catch (e: Exception) {
                    if (!completed.get()) targetFile.delete()
                    close(e)
                }
            }
        })
        awaitClose {
            // 协程取消时立即中断阻塞中的网络读写，并清理未完成的临时文件
            call.cancel()
            if (!completed.get()) targetFile.delete()
        }
    }
}

private fun File.isApkFile(): Boolean {
    return !(!exists() || length() < 2) && inputStream().use { input ->
        input.read() == 'P'.code && input.read() == 'K'.code
    }
}
