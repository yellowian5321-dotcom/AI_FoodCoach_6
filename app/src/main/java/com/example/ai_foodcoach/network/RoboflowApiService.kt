package com.example.ai_foodcoach.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface RoboflowApiService {

    @POST(
        "skripsi-2osqx/workflows/" +
                "v-cizzm-25-rfdetr-medium-t1-logic"
    )
    suspend fun detectFood(
        @Body request: RoboflowRequest
    ): Response<RoboflowResponse>
}