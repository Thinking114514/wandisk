package com.panwear.watch.data.remote

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.QueryMap

interface BaiduPanService {
    @GET("{path}")
    suspend fun get(
        @Path("path", encoded = true) path: String,
        @QueryMap(encoded = true) params: Map<String, String>,
    ): Response<ResponseBody>

    /** 表单 POST（precreate/create 等上传相关接口必须是 POST，GET 会被服务端判 errno=2）。 */
    @POST("{path}")
    suspend fun post(
        @Path("path", encoded = true) path: String,
        @QueryMap(encoded = true) params: Map<String, String>,
        @Body body: RequestBody,
    ): Response<ResponseBody>
}
