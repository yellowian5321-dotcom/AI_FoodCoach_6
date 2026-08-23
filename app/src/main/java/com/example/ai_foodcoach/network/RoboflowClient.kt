package com.example.ai_foodcoach.network

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RoboflowClient {

    private const val BASE_URL =
        "https://serverless.roboflow.com/"

    private val loggingInterceptor =
        HttpLoggingInterceptor().apply {
            level =
                HttpLoggingInterceptor.Level.BODY
        }

    private val okHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(
                loggingInterceptor
            )
            .connectTimeout(
                60,
                TimeUnit.SECONDS
            )
            .readTimeout(
                120,
                TimeUnit.SECONDS
            )
            .writeTimeout(
                120,
                TimeUnit.SECONDS
            )
            .build()

    val api: RoboflowApiService by lazy {

        Retrofit.Builder()
            .baseUrl(
                BASE_URL
            )
            .client(
                okHttpClient
            )
            .addConverterFactory(
                GsonConverterFactory.create()
            )
            .build()
            .create(
                RoboflowApiService::class.java
            )
    }
}