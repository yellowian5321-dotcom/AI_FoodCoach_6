package com.example.ai_foodcoach.data

data class ChatMessage(
    val messageId: Long,
    val sessionId: Long,
    val role: String,
    val content: String,
    val createdAt: Long
) {
    companion object {
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"
        const val ROLE_SYSTEM = "system"
    }
}