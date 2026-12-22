package com.cw.remote.download.app.server

import io.ktor.http.HttpHeaders
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.header
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object KtorServer {
    private val server by lazy {
        embeddedServer(CIO, port = 8080) {
            routing {
                get("/download") {
                    call.request.queryParameters["path"]?.apply {
                        val file = File(this)
                        if (file.exists()) {
                            // RFC 5987：filename 用 URL 编码兜底，filename* 供支持 UTF-8 的客户端还原中文文件名
                            val encoded = URLEncoder.encode(file.name, StandardCharsets.UTF_8.name())
                                .replace("+", "%20")
                            call.response.header(
                                HttpHeaders.ContentDisposition,
                                "attachment; filename=\"$encoded\"; filename*=UTF-8''$encoded"
                            )
                            call.respondFile(file)
                        } else {
                            call.respondText("找不到你要下载的文件")
                        }
                    }
                }
            }
        }
    }

    /** 启动服务器 */
    fun start() {
        server.start(wait = false)
    }

    /** 停止服务器 */
    fun stop() {
        server.stop(1_000, 2_000)
    }
}
