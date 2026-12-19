package com.mora.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class ConversationTest {
    private fun user(text: String) = ChatMessage(ChatMessage.ROLE_USER, text)
    private fun mora(text: String, error: Boolean = false) = ChatMessage(ChatMessage.ROLE_MORA, text, error)

    @Test
    fun failedExchangeIsLeftOut() {
        val result = conversationContext(listOf(user("a"), mora("Erreur", error = true), user("b")))
        assertEquals(listOf(user("b")), result)
    }

    @Test
    fun startsWithUserAndKeepsOnlyRecentMessages() {
        val history = (1..20).flatMap { listOf(user("q$it"), mora("r$it")) } + user("fin")
        val result = conversationContext(history)
        assertEquals(true, result.first().isUser)
        assertEquals(user("fin"), result.last())
        assertEquals(11, result.size)
    }

    @Test
    fun consecutiveRolesAreMerged() {
        assertEquals(listOf(user("a\nb")), conversationContext(listOf(user("a"), user("b"))))
    }
}
