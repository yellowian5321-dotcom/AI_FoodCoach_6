package com.example.ai_foodcoach.network

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

data class RoboflowRequest(
    @SerializedName("api_key")
    val apiKey: String,
    val inputs: RoboflowInputs
)

data class RoboflowInputs(
    val image: RoboflowImageInput
)

data class RoboflowImageInput(
    val type: String,
    val value: String
)

data class RoboflowResponse(
    val outputs: List<JsonElement> = emptyList()
)