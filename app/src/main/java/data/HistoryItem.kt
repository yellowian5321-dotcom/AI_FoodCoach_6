package com.example.ai_foodcoach.data

data class HistoryItem(
    val imagePath: String,
    val foodName: String,
    val calories: Int,
    val comment: String,
    val time: String
)