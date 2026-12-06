package ru.zelginni.tinycerberusbot.chat

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import ru.zelginni.tinycerberusbot.bot.BotState
import ru.zelginni.tinycerberusbot.bot.SetBotStateRequest
import ru.zelginni.tinycerberusbot.statistics.ForgetKnownChatMembersRequest
import ru.zelginni.tinycerberusbot.statistics.MessageStatisticsService
import ru.zelginni.tinycerberusbot.telegram.IncomingChatMessage
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramKnownChatMember
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramKnownChatMemberId
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramKnownChatMemberRepository
import ru.zelginni.tinycerberusbot.user.User
import ru.zelginni.tinycerberusbot.user.UserRepository
import ru.zelginni.tinycerberusbot.warn.Warn
import ru.zelginni.tinycerberusbot.warn.WarnRepository
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDateTime

@SpringBootTest
@AutoConfigureMockMvc
class ChatControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var chatRepository: ChatRepository

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var warnRepository: WarnRepository

    @Autowired
    private lateinit var knownChatMemberRepository: TelegramKnownChatMemberRepository

    @Autowired
    private lateinit var messageStatisticsService: MessageStatisticsService

    @Test
    @WithMockUser
    fun monthlyStatisticsUseUtcBoundariesAndChatSettings() {
        val chatId = -777150L
        chatRepository.saveAndFlush(
            Chat(
                telegramId = chatId.toString(),
                statisticsEnabled = true,
                fullStatisticsLimit = 1,
                ignoredStatisticsMessageThreadIds = mutableSetOf(42),
            )
        )
        val before = Instant.parse("2025-12-31T23:59:59Z")
        val after = Instant.parse("2026-01-01T00:00:00Z")
        val message = IncomingChatMessage(
            chatId = chatId, userId = 1, messageId = 1, text = "test", sentAt = after,
        )
        messageStatisticsService.recordMessage(message)
        messageStatisticsService.recordMessage(message.copy(messageId = 2, sentAt = before))
        messageStatisticsService.recordMessage(message.copy(messageId = 3, messageThreadId = 42))
        messageStatisticsService.recordMessage(message.copy(messageId = 4, automaticForward = true))
        messageStatisticsService.recordMessage(message.copy(messageId = 5, userId = 2))
        messageStatisticsService.recordMessage(message.copy(messageId = 6))

        val url = "/admin/bot/statistics/chats/$chatId"
        mockMvc.get("$url/top_month?month=2025-12").andExpect {
            jsonPath("$[0].messageCount") { value(1) }
        }
        mockMvc.get("$url/top_month?month=2026-01").andExpect {
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].messageCount") { value(2) }
        }
        mockMvc.get("$url/stats_month?month=2026-01").andExpect {
            jsonPath("$.length()") { value(1) }
            jsonPath("$[0].messageCount") { value(2) }
        }
        mockMvc.get("$url/stats_month?month=2026-13").andExpect { status { isBadRequest() } }
        val total = messageStatisticsService.getChatTop(chatId).first()
        assertEquals(3L, total.messageCount)
        assertEquals(after, total.lastMessageAt)
    }

    @Test
    @WithMockUser
    fun editAndReadChatRules() {
        val telegramId = "-777014"
        chatRepository.saveAndFlush(Chat(telegramId = telegramId, rulesEnabled = true))
        val url = "/admin/chat/$telegramId/rules"
        mockMvc.get(url).andExpect { status { isNotFound() } }
        for (text in listOf("First rules", "Updated rules")) {
            mockMvc.put(url) {
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(mapOf("ruleset" to text))
            }.andExpect { status { isNoContent() } }
            mockMvc.get(url).andExpect { jsonPath("$.ruleset") { value(text) } }
        }
        for (invalid in listOf(" ", "a".repeat(3001))) {
            mockMvc.put(url) {
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(mapOf("ruleset" to invalid))
            }.andExpect { status { isBadRequest() } }
        }
        mockMvc.get(url).andExpect { jsonPath("$.ruleset") { value("Updated rules") } }
    }

    @Test
    @WithMockUser
    fun createChat() {
        val chatName = "Web test chat"
        val telegramId = "-12321"
        mockMvc.post("/admin/chat") {
            content = objectMapper.writeValueAsString(
                ChatInsertDto(
                    name = chatName,
                    telegramId = telegramId,
                    fullStatisticsLimit = 10,
                    ignoredStatisticsMessageThreadIds = listOf(100, 200),
                )
            )
            contentType = MediaType.APPLICATION_JSON
        }
            .andDo { print() }
            .andExpect { status().isOk }

        val result = chatRepository.findByTelegramId(telegramId)
        assertEquals(chatName, result?.name)
        assertEquals(10, result?.fullStatisticsLimit)
        assertEquals(setOf(100, 200), result?.ignoredStatisticsMessageThreadIds)
    }

    @Test
    @WithMockUser
    fun getAllChats() {
        val chatName = "Web test chat 2"
        val telegramId = "-123213333"
        chatRepository.saveAndFlush(Chat(name = chatName, telegramId = telegramId))

        mockMvc.get("/admin/chat/all")
            .andDo { print() }
            .andExpect { status().isOk }
            .andExpect { jsonPath("$.chats[?(@.telegramId == '$telegramId')].name") { value(chatName) } }
    }

    @Test
    @WithMockUser
    fun disableChat() {
        val chatName = "Web test chat 3"
        val telegramId = "-33333333"
        val chat = Chat(name = chatName, telegramId = telegramId)
        chatRepository.saveAndFlush(chat)

        mockMvc.put("/admin/chat/disable?telegramId=$telegramId")
            .andDo { print() }
            .andExpect { status().isOk }

        val modifiedChat = chatRepository.findById(chat.id!!).orElse(null)
        assertEquals(false, modifiedChat.enabled)
    }

    @Test
    @WithMockUser
    fun enableChat() {
        val chatName = "Web test chat 4"
        val telegramId = "-444444444"
        val chat = Chat(name = chatName, telegramId = telegramId, enabled = false)
        chatRepository.saveAndFlush(chat)

        mockMvc.put("/admin/chat/enable?telegramId=$telegramId")
            .andDo { print() }
            .andExpect { status().isOk }

        val modifiedChat = chatRepository.findById(chat.id!!).orElse(null)
        assertEquals(true, modifiedChat.enabled)
    }

    @Test
    @WithMockUser
    fun changeWarnLimit() {
        val chatName = "Web test chat 5"
        val telegramId = "-555555555"
        val chat = Chat(name = chatName, telegramId = telegramId, warnLimit = 3)
        chatRepository.saveAndFlush(chat)

        mockMvc.put("/admin/chat/warn-limit?telegramId=$telegramId&warnLimit=5")
            .andDo { print() }
            .andExpect { status().isOk }

        val modifiedChat = chatRepository.findById(chat.id!!).orElse(null)
        assertEquals(5, modifiedChat.warnLimit)
    }

    @Test
    @WithMockUser
    fun changeFullStatisticsLimit() {
        val chatName = "Web test chat 6"
        val telegramId = "-666666666"
        val chat = Chat(name = chatName, telegramId = telegramId, fullStatisticsLimit = 3)
        chatRepository.saveAndFlush(chat)

        mockMvc.put("/admin/chat/full-statistics-limit?telegramId=$telegramId&fullStatisticsLimit=15")
            .andDo { print() }
            .andExpect { status().isOk }

        val modifiedChat = chatRepository.findById(chat.id!!).orElse(null)
        assertEquals(15, modifiedChat.fullStatisticsLimit)
    }

    @Test
    @WithMockUser
    fun changeIgnoredStatisticsTopics() {
        val chatName = "Web test chat ignored topics"
        val telegramId = "-888888888"
        val chat = Chat(name = chatName, telegramId = telegramId)
        chatRepository.saveAndFlush(chat)

        mockMvc.put("/admin/chat/ignored-statistics-topics?telegramId=$telegramId") {
            content = objectMapper.writeValueAsString(
                IgnoredStatisticsTopicsRequest(
                    ignoredStatisticsMessageThreadIds = listOf(11, 22, 11),
                )
            )
            contentType = MediaType.APPLICATION_JSON
        }
            .andDo { print() }
            .andExpect { status().isOk }

        val modifiedChat = chatRepository.findById(chat.id!!).orElse(null)
        assertEquals(setOf(11, 22), modifiedChat.ignoredStatisticsMessageThreadIds)
    }

    @Test
    @WithMockUser
    fun enableStatisticsFeature() {
        val chatName = "Web test chat 7"
        val telegramId = "-777777777"
        val chat = Chat(name = chatName, telegramId = telegramId, statisticsEnabled = false)
        chatRepository.saveAndFlush(chat)

        mockMvc.put("/admin/chat/enable/STATISTICS?telegramId=$telegramId")
            .andDo { print() }
            .andExpect { status().isOk }

        val modifiedChat = chatRepository.findById(chat.id!!).orElse(null)
        assertEquals(true, modifiedChat.statisticsEnabled)
    }

    @Test
    @WithMockUser
    fun enablePythiaFeature() {
        val chatName = "Web test pythia chat"
        val telegramId = "-1777777777"
        val chat = Chat(name = chatName, telegramId = telegramId, pythiaEnabled = false)
        chatRepository.saveAndFlush(chat)

        mockMvc.put("/admin/chat/enable/PYTHIA?telegramId=$telegramId")
            .andDo { print() }
            .andExpect { status().isOk }

        val modifiedChat = chatRepository.findById(chat.id!!).orElse(null)
        assertEquals(true, modifiedChat.pythiaEnabled)
    }

    @Test
    @WithMockUser
    fun getChatWarnStatistics() {
        val telegramId = "-999999999"
        val chat = chatRepository.saveAndFlush(Chat(name = "Warn statistics chat", telegramId = telegramId, warnLimit = 3))
        val user = userRepository.saveAndFlush(User(telegramId = "12345", username = "warned-user", chat = chat))
        warnRepository.saveAllAndFlush(
            listOf(
                Warn(
                    dateCreated = Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 12, 0)),
                    authorTelegramId = "1",
                    authorUsername = "admin",
                    user = user,
                ),
                Warn(
                    dateCreated = Timestamp.valueOf(LocalDateTime.of(2026, 1, 2, 12, 0)),
                    authorTelegramId = "2",
                    authorUsername = "admin-2",
                    user = user,
                ),
            )
        )

        mockMvc.get("/admin/bot/statistics/chats/$telegramId/warns")
            .andDo { print() }
            .andExpect { status().isOk }
            .andExpect { jsonPath("$.chatId") { value(telegramId.toLong()) } }
            .andExpect { jsonPath("$.warnLimit") { value(3) } }
            .andExpect { jsonPath("$.users[0].telegramId") { value("12345") } }
            .andExpect { jsonPath("$.users[0].username") { value("warned-user") } }
            .andExpect { jsonPath("$.users[0].warnCount") { value(2) } }
    }

    @Test
    @WithMockUser
    fun forgetKnownChatMember() {
        val chatId = -123456789L
        val userId = 987654321L
        val id = TelegramKnownChatMemberId(chatId = chatId, userId = userId)
        knownChatMemberRepository.saveAndFlush(
            TelegramKnownChatMember(
                id = id,
                displayName = "Known member",
                lastSeenAt = Instant.EPOCH,
            )
        )

        mockMvc.delete("/admin/bot/statistics/chats/$chatId/known-members/$userId")
            .andDo { print() }
            .andExpect { status().isOk }

        assertEquals(false, knownChatMemberRepository.existsById(id))
    }

    @Test
    @WithMockUser
    fun getKnownChatMembers() {
        val chatId = -222222222L
        knownChatMemberRepository.saveAllAndFlush(
            listOf(
                TelegramKnownChatMember(
                    id = TelegramKnownChatMemberId(chatId = chatId, userId = 2L),
                    displayName = "Beta member",
                    lastSeenAt = Instant.EPOCH,
                    username = "beta_member",
                ),
                TelegramKnownChatMember(
                    id = TelegramKnownChatMemberId(chatId = chatId, userId = 1L),
                    displayName = "Alpha member",
                    lastSeenAt = Instant.EPOCH,
                    username = "alpha_member",
                ),
            )
        )

        mockMvc.get("/admin/bot/statistics/chats/$chatId/known-members")
            .andDo { print() }
            .andExpect { status().isOk }
            .andExpect { jsonPath("$[0].userId") { value(1) } }
            .andExpect { jsonPath("$[0].displayName") { value("Alpha member") } }
            .andExpect { jsonPath("$[0].username") { value("alpha_member") } }
            .andExpect { jsonPath("$[1].userId") { value(2) } }
            .andExpect { jsonPath("$[1].displayName") { value("Beta member") } }
            .andExpect { jsonPath("$[1].username") { value("beta_member") } }
    }

    @Test
    @WithMockUser
    fun forgetKnownChatMembers() {
        val chatId = -333333333L
        val firstId = TelegramKnownChatMemberId(chatId = chatId, userId = 1L)
        val secondId = TelegramKnownChatMemberId(chatId = chatId, userId = 2L)
        val untouchedId = TelegramKnownChatMemberId(chatId = chatId, userId = 3L)
        knownChatMemberRepository.saveAllAndFlush(
            listOf(
                TelegramKnownChatMember(id = firstId, displayName = "First", lastSeenAt = Instant.EPOCH),
                TelegramKnownChatMember(id = secondId, displayName = "Second", lastSeenAt = Instant.EPOCH),
                TelegramKnownChatMember(id = untouchedId, displayName = "Untouched", lastSeenAt = Instant.EPOCH),
            )
        )

        mockMvc.delete("/admin/bot/statistics/chats/$chatId/known-members") {
            content = objectMapper.writeValueAsString(ForgetKnownChatMembersRequest(userIds = listOf(1L, 2L, 2L)))
            contentType = MediaType.APPLICATION_JSON
        }
            .andDo { print() }
            .andExpect { status().isOk }

        assertEquals(false, knownChatMemberRepository.existsById(firstId))
        assertEquals(false, knownChatMemberRepository.existsById(secondId))
        assertEquals(true, knownChatMemberRepository.existsById(untouchedId))
    }

    @Test
    @WithMockUser
    fun setBotState() {
        mockMvc.put("/admin/bot/state") {
            content = objectMapper.writeValueAsString(SetBotStateRequest(BotState.ENABLED))
            contentType = MediaType.APPLICATION_JSON
        }
            .andDo { print() }
            .andExpect { status().isOk }
            .andExpect { jsonPath("$.state") { value(BotState.ENABLED.name) } }
    }
}
