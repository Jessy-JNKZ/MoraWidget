package com.mora.widget

/** Nombre de messages récents envoyés à Gemini comme contexte. */
private const val CONTEXT_SIZE = 12

/**
 * Prépare l'historique pour l'API : sans les erreurs ni les questions restées
 * sans réponse, en commençant par l'utilisateur et en alternant les rôles.
 */
fun conversationContext(history: List<ChatMessage>): List<ChatMessage> {
    val valid = mutableListOf<ChatMessage>()
    for (message in history) {
        if (message.isError) {
            if (valid.lastOrNull()?.isUser == true) valid.removeAt(valid.lastIndex)
        } else {
            valid.add(message)
        }
    }

    val merged = mutableListOf<ChatMessage>()
    for (message in valid.takeLast(CONTEXT_SIZE).dropWhile { !it.isUser }) {
        val previous = merged.lastOrNull()
        if (previous?.role == message.role) {
            merged[merged.lastIndex] = previous.copy(
                text = previous.text + "\n" + message.text,
                attachment = message.attachment ?: previous.attachment,
            )
        } else {
            merged.add(message)
        }
    }
    return merged
}
