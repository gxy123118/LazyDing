package com.gxy.bingtalk.net.api

import com.gxy.bingtalk.bean.PushMessage
import com.gxy.bingtalk.bean.PushResp
import retrofit2.http.Body
import retrofit2.http.POST

interface PushApi {
    @POST("v3/push")
    suspend fun pushMsg(@Body pushMessage: PushMessage): PushResp
}