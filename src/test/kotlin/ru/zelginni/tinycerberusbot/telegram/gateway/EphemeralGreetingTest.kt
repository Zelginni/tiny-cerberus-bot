package ru.zelginni.tinycerberusbot.telegram.gateway

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import org.telegram.telegrambots.meta.generics.TelegramClient

class EphemeralGreetingTest {
    @Test
    fun serializesRecipientAlongsideChatAndTopic() {
        val client = mock(TelegramClient::class.java)
        TelegramApiCommandSender(client).sendEphemeralMessage(-100L, 5000000000L, "Hello", 17)
        val request = ArgumentCaptor.forClass(SendMessage::class.java)
        verify(client).execute(request.capture())
        val mapper = ObjectMapper()
        val json = mapper.readTree(mapper.writeValueAsString(request.value))

        assertEquals("-100", json["chat_id"].asText())
        assertEquals(17, json["message_thread_id"].asInt())
        assertEquals(5000000000L, json["ephemeral_message_parameters"]["receiver_user_id"].asLong())
    }
}
