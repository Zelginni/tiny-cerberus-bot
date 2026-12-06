package ru.zelginni.tinycerberusbot.statistics

import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.zelginni.tinycerberusbot.chat.DEFAULT_FULL_STATISTICS_LIMIT
import ru.zelginni.tinycerberusbot.telegram.IncomingChatMessage
import java.time.Instant
import java.time.YearMonth

@Service
class MessageStatisticsService(
    private val repository: MessageStatisticRepository,
    private val statisticsFeatureService: StatisticsFeatureService,
    private val monthlyRepository: MonthlyMessageStatisticsRepository,
) {
    @Transactional
    fun recordMessage(message: IncomingChatMessage) {
        if (!statisticsFeatureService.shouldRecordMessage(message)) {
            logger.debug(
                "Skip message statistics recording chatId={} messageThreadId={}",
                message.chatId,
                message.messageThreadId,
            )
            return
        }

        monthlyRepository.increment(message)
    }

    @Transactional(readOnly = true)
    fun getChatTop(chatId: Long, limit: Int = 20, month: YearMonth? = null): List<MessageStatisticView> =
        getChatStatistics(chatId, limit, month)

    @Transactional(readOnly = true)
    fun getChatStatistics(chatId: Long, limit: Int, month: YearMonth? = null): List<MessageStatisticView> {
        if (month != null) {
            return monthlyRepository.find(chatId, month, limit.takeUnless { it == DEFAULT_FULL_STATISTICS_LIMIT })
        }
        val statistics = if (limit == DEFAULT_FULL_STATISTICS_LIMIT) {
            repository.findByChatIdOrderByMessageCountDesc(chatId)
        } else {
            repository.findByChatIdOrderByMessageCountDesc(chatId, PageRequest.of(0, limit))
        }

        return statistics.map { it.toView() }
    }

    @Transactional(readOnly = true)
    fun getActiveUserIdsSince(chatId: Long, since: Instant): Set<Long> =
        repository.findByChatIdAndLastMessageAtGreaterThanEqual(chatId, since)
            .map { it.userId }
            .toSet()

    private companion object {
        private val logger = LoggerFactory.getLogger(MessageStatisticsService::class.java)
    }
}

data class MessageStatisticView(
    val chatId: Long,
    val userId: Long,
    val messageCount: Long,
    val lastMessageAt: Instant?,
)

private fun MessageStatistic.toView(): MessageStatisticView =
    MessageStatisticView(
        chatId = chatId,
        userId = userId,
        messageCount = messageCount,
        lastMessageAt = lastMessageAt,
    )
