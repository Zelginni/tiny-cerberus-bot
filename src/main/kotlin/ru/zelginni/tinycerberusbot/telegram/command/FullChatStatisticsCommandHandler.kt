package ru.zelginni.tinycerberusbot.telegram.command

import org.springframework.stereotype.Component
import ru.zelginni.tinycerberusbot.statistics.ChatMemberStatisticsView
import ru.zelginni.tinycerberusbot.statistics.FullChatStatisticsService
import ru.zelginni.tinycerberusbot.statistics.StatisticsFeatureService
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramChatMemberService
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramCommandSender
import java.time.Clock

@Component
class FullChatStatisticsCommandHandler(
    telegramCommandSender: TelegramCommandSender,
    chatMemberService: TelegramChatMemberService,
    statisticsFeatureService: StatisticsFeatureService,
    statisticsService: FullChatStatisticsService,
    clock: Clock,
) : ChatStatisticsCommandHandler<ChatMemberStatisticsView>(
    sender = telegramCommandSender,
    chatMemberService = chatMemberService,
    statisticsFeatureService = statisticsFeatureService,
    clock = clock,
    title = "Статистика участников",
    loadStatistics = statisticsService::getLimitedStatistics,
    displayName = ChatMemberStatisticsView::displayName,
    messageCount = ChatMemberStatisticsView::messageCount,
) {
    override val commandName = "stats"
}
