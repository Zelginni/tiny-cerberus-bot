package ru.zelginni.tinycerberusbot.telegram.command

import org.springframework.stereotype.Component
import ru.zelginni.tinycerberusbot.statistics.TopChatMemberView
import ru.zelginni.tinycerberusbot.statistics.TopChatMemberService
import ru.zelginni.tinycerberusbot.statistics.StatisticsFeatureService
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramChatMemberService
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramCommandSender
import java.time.Clock

@Component
class TopChatMembersCommandHandler(
    telegramCommandSender: TelegramCommandSender,
    chatMemberService: TelegramChatMemberService,
    statisticsFeatureService: StatisticsFeatureService,
    statisticsService: TopChatMemberService,
    clock: Clock,
) : ChatStatisticsCommandHandler<TopChatMemberView>(
    sender = telegramCommandSender,
    chatMemberService = chatMemberService,
    statisticsFeatureService = statisticsFeatureService,
    clock = clock,
    title = "Топ-5 участников по сообщениям",
    loadStatistics = statisticsService::getTopMembers,
    displayName = TopChatMemberView::displayName,
    messageCount = TopChatMemberView::messageCount,
) {
    override val commandName = "top"
}
