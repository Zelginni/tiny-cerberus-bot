package ru.zelginni.tinycerberusbot.telegram.command

import ru.zelginni.tinycerberusbot.statistics.StatisticsFeatureService
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramChatMemberService
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramCommandSender
import java.time.Clock
import java.time.YearMonth

abstract class ChatStatisticsCommandHandler<T>(
    private val sender: TelegramCommandSender,
    chatMemberService: TelegramChatMemberService,
    private val statisticsFeatureService: StatisticsFeatureService,
    private val clock: Clock,
    private val title: String,
    private val loadStatistics: (Long, YearMonth?) -> List<T>,
    private val displayName: (T) -> String,
    private val messageCount: (T) -> Long,
) : AbstractCommandHandler(sender, chatMemberService) {

    final override fun supports(command: ChatCommand): Boolean =
        when (command.command.lowercase()) {
            commandName, "${commandName}_month", "${commandName}_last_month" -> true
            else -> false
        }

    final override fun handleCommand(command: ChatCommand) {
        if (!statisticsFeatureService.isEnabled(command.chatId)) {
            sender.sendMessage(command.chatId, statisticsFeatureService.disabledMessage(), command.messageThreadId)
            return
        }

        val month = when (command.command.lowercase()) {
            "${commandName}_month" -> YearMonth.now(clock)
            "${commandName}_last_month" -> YearMonth.now(clock).minusMonths(1)
            else -> null
        }
        val text = CommandResponseFormatter.formatNumberedStatistics(
            title = month?.let { "$title за $it (UTC):" } ?: "$title:",
            items = loadStatistics(command.chatId, month),
            emptyText = if (month == null) "Пока никто ничего не написал" else "Нет данных за $month (UTC)",
            displayName = displayName,
            messageCount = messageCount,
        )
        sender.sendMessage(command.chatId, text, command.messageThreadId)
    }
}
