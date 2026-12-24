package com.lqk.core.update.data

data class UpdateConfig(
    val baseUrl: String,              // 例如 "https://19891030.xyz"
    val versionJsonPath: String,      // 例如 "app1_version.json" 或 "app2_version.json"
    val referer: String = baseUrl,    // 下载 APK 时携带的 Referer，默认使用 baseUrl
    val apkFileNamePrefix: String = "update", // 下载到缓存目录的 APK 文件名前缀
) {
    val normalizedBaseUrl: String
        get() = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

    // 去掉开头的斜杠，避免与 baseUrl 拼接时出现双斜杠
    val normalizedJsonPath: String
        get() = versionJsonPath.trimStart('/')
}
