package com.example.ai_foodcoach.data

data class ChatSession(
    val sessionId: Long,
    val userId: Long,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val messageCount: Int,
    val lastMessage: String
)