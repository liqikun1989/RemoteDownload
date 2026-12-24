package com.lqk.core.update.net

import com.lqk.core.update.data.AppVersionInfo
import retrofit2.http.GET
import retrofit2.http.Path

interface UpdateWebService {
    @GET("{jsonPath}")
    suspend fun getLatestVersion(@Path(value = "jsonPath", encoded = true) jsonPath: String): AppVersionInfo
}