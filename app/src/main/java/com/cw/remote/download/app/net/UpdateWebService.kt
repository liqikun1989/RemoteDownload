package com.cw.remote.download.app.net

import com.cw.remote.download.app.data.AppVersionInfo
import retrofit2.http.GET

interface UpdateWebService {
    @GET("app1_version.json")
    suspend fun getLatestVersion(): AppVersionInfo
}