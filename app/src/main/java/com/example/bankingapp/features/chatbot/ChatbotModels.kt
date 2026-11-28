package com.example.bankingapp.features.chatbot

enum class ChatSender {
    USER,
    BOT
}

enum class ChatInputType {
    TEXT,
    QUICK_REPLY
}

enum class ChatActionType {
    NONE,
    NAVIGATE
}

data class ChatbotSession(
    val sessionId: String,
    val userId: String,
    val status: String = "ACTIVE",
    val startedAt: Long = System.currentTimeMillis(),
    val endedAt: Long? = null
)

data class ChatbotAction(
    val actionId: String,
    val actionType: ChatActionType,
    val destinationUri: String,
    val paramsJson: String,
    val label: String
) {
    fun isAutoFillEnabled(): Boolean = paramsJson.isNotBlank() && paramsJson != "{}"
}

data class ChatMessage(
    val messageId: String,
    val sessionId: String,
    val sender: ChatSender,
    val inputType: ChatInputType,
    val messageText: String,
    val detectedIntent: String? = null,
    val extractedEntitiesJson: String? = null,
    val actionType: ChatActionType = ChatActionType.NONE,
    val actionDestination: String? = null,
    val actionParamsJson: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun hasAction(): Boolean = actionType == ChatActionType.NAVIGATE && !actionDestination.isNullOrBlank()
}
