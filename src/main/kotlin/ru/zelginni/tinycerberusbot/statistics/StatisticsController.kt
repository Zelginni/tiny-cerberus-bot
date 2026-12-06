package ru.zelginni.tinycerberusbot.statistics

import org.slf4j.LoggerFactory
import java.time.Clock
import java.time.YearMonth
import java.time.format.DateTimeParseException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import ru.zelginni.tinycerberusbot.statistics.SilentChatMemberService.Companion.DEFAULT_SILENCE_DAYS
import ru.zelginni.tinycerberusbot.telegram.IncomingChatMemberLeft
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramChatMember
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramChatMemberRegistry

@RestController
@RequestMapping("/admin/bot/statistics")
class StatisticsController(
    private val statisticsService: MessageStatisticsService,
    private val silentChatMemberService: SilentChatMemberService,
    private val topChatMemberService: TopChatMemberService,
    private val fullChatStatisticsService: FullChatStatisticsService,
    private val warnStatisticsService: WarnStatisticsService,
    private val chatMemberRegistry: TelegramChatMemberRegistry,
    private val clock: Clock,
) {
    @GetMapping("/chats/{chatId}")
    fun getChatStatistics(@PathVariable chatId: Long): List<ChatMemberStatisticsView> {
        logger.info("Admin API call get chat statistics chatId={}", chatId)
        return fullChatStatisticsService.getLimitedStatistics(chatId)
    }

    @GetMapping("/chats/{chatId}/all")
    fun getCompleteChatStatistics(@PathVariable chatId: Long): List<ChatMemberStatisticsView> {
        logger.info("Admin API call get complete chat statistics chatId={}", chatId)
        return fullChatStatisticsService.getCompleteStatistics(chatId)
    }

    @GetMapping("/chats/{chatId}/top")
    fun getChatTop(@PathVariable chatId: Long): List<TopChatMemberView> {
        logger.info("Admin API call get chat top chatId={}", chatId)
        return topChatMemberService.getTopMembers(chatId)
    }

    @GetMapping("/chats/{chatId}/top_month")
    fun getChatTopForMonth(
        @PathVariable chatId: Long,
        @RequestParam(required = false) month: String?,
    ): List<TopChatMemberView> = topChatMemberService.getTopMembers(chatId, resolveMonth(month))

    @GetMapping("/chats/{chatId}/stats_month")
    fun getChatStatisticsForMonth(
        @PathVariable chatId: Long,
        @RequestParam(required = false) month: String?,
    ): List<ChatMemberStatisticsView> = fullChatStatisticsService.getLimitedStatistics(chatId, resolveMonth(month))

    private fun resolveMonth(month: String?): YearMonth {
        if (month == null) return YearMonth.now(clock)
        try {
            val parsed = YearMonth.parse(month)
            if (month.length == 7 && parsed.year in 1..9999) return parsed
        } catch (_: DateTimeParseException) {
            // Report the same format error for invalid dates and invalid years.
        }
        throw ResponseStatusException(HttpStatus.BAD_REQUEST, "month must be a valid YYYY-MM")
    }

    @GetMapping("/chats/{chatId}/silent-members")
    fun getSilentMembers(
        @PathVariable chatId: Long,
        @RequestParam(required = false) days: Long?,
    ): List<SilentChatMemberView> {
        logger.info("Admin API call get silent members chatId={} days={}", chatId, days)
        return silentChatMemberService.getSilentMembers(chatId, days = days.silenceDays())
    }

    @GetMapping("/chats/{chatId}/warns")
    fun getChatWarnStatistics(@PathVariable chatId: Long): ChatWarnStatisticsView {
        logger.info("Admin API call get chat warn statistics chatId={}", chatId)
        return warnStatisticsService.getChatWarnStatistics(chatId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Chat $chatId not found or disabled")
    }

    @GetMapping("/chats/{chatId}/known-members")
    fun getKnownChatMembers(@PathVariable chatId: Long): List<TelegramChatMember> {
        logger.info("Admin API call get known chat members chatId={}", chatId)
        return chatMemberRegistry.getKnownMembers(chatId)
    }

    @DeleteMapping("/chats/{chatId}/known-members")
    fun forgetKnownChatMembers(
        @PathVariable chatId: Long,
        @RequestBody request: ForgetKnownChatMembersRequest,
    ): ResponseEntity<String> {
        logger.info("Admin API call forget known chat members chatId={} userIds={}", chatId, request.userIds)
        chatMemberRegistry.forgetMembers(chatId, request.userIds)
        return ResponseEntity.ok("Known chat members in chat $chatId forgotten")
    }

    @DeleteMapping("/chats/{chatId}/known-members/{userId}")
    fun forgetKnownChatMember(
        @PathVariable chatId: Long,
        @PathVariable userId: Long,
    ): ResponseEntity<String> {
        logger.info("Admin API call forget known chat member chatId={} userId={}", chatId, userId)
        chatMemberRegistry.forgetMember(IncomingChatMemberLeft(chatId = chatId, userId = userId))
        return ResponseEntity.ok("Known chat member $userId in chat $chatId forgotten")
    }

    private fun Long?.silenceDays(): Long =
        this?.takeIf { it > 0 } ?: DEFAULT_SILENCE_DAYS

    private companion object {
        private val logger = LoggerFactory.getLogger(StatisticsController::class.java)
    }
}

data class ForgetKnownChatMembersRequest(
    val userIds: List<Long> = emptyList(),
)
