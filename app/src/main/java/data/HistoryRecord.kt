package com.example.ai_foodcoach.data

data class HistoryRecord(
    val photoPath: String,
    val kcal: Int,
    val advice: String,
    val foodName: String,
    val timestamp: Long
)