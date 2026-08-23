package com.example.ai_foodcoach.assistant

data class MealSuggestionInput(
    val foodNames: List<String>,
    val caloriesKcal: Int,
    val carbsG: Double,
    val proteinG: Double,
    val fatG: Double,
    val fiberG: Double,
    val sodiumMg: Double
) {
    fun displayFoodNames(): String {
        return foodNames
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("、")
            .ifBlank { "未取得明確食材名稱" }
    }
}