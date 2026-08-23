package com.example.ai_foodcoach.data

data class WorkoutRecord(
    val id: Long = 0L,
    val recordKey: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val name: String,
    val category: String,
    val bodyPart: String,
    val durationMinutes: Int,
    val sets: Int? = null,
    val reps: Int? = null,
    val weightKg: Double? = null,
    val distanceKm: Double? = null,
    val caloriesKcal: Double? = null,
    val caloriesEstimated: Boolean = false,
    val source: String,
    val healthConnectType: Int? = null,
    val isDeleted: Boolean = false
) {
    companion object {
        const val SOURCE_MANUAL =
            "手動輸入"

        const val SOURCE_HEALTH_CONNECT =
            "Health Connect"
    }
}