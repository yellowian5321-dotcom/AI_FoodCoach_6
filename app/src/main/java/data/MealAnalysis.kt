package com.example.ai_foodcoach.data

data class MealAnalysis(
    val mealName: String,
    val totalKcal: Int,
    val carbs: Float,
    val protein: Float,
    val fat: Float,
    val advice: String,
    val items: List<FoodItem>
)