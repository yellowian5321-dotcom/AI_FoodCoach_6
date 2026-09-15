package com.example.ai_foodcoach.data

data class HistoryRecord(
    val photoPath: String,
    val kcal: Int,
    val advice: String,
    val foodName: String,
    val timestamp: Long,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val potassiumMg: Double = 0.0,
    val nutritionRecorded: Boolean = false
)