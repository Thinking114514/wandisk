package com.panwear.watch.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.QueryMap

interface BaiduPanService {
    @GET("{path}")
    suspend fun get(
        @Path("path", encoded = true) path: String,
        @QueryMap(encoded = true) params: Map<String, String>,
    ): Response<ResponseBody>
}
