package com.example.ai_foodcoach.database

data class RecognizedFoodItem(
    val roboflowName: String,
    val displayName: String,
    val confidence: Double,
    val weightGrams: Double,
    val caloriesKcal: Double,
    val proteinG: Double,
    val fatG: Double,
    val carbsG: Double,
    val fiberG: Double
)