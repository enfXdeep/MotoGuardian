package com.example.motoguardian.core.network

import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query

interface GoogleAqiService {
    @POST("v1/currentConditions:lookup")
    suspend fun getAqi(
        @Query("key") apiKey: String,
        @Body request: AqiRequest
    ): GoogleAqiResponse
}