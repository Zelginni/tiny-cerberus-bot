package ru.zelginni.tinycerberusbot.rules

import org.springframework.stereotype.Service
import org.springframework.web.util.HtmlUtils
import ru.zelginni.tinycerberusbot.chat.ChatService
import ru.zelginni.tinycerberusbot.telegram.IncomingChatMembers
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramCommandSender

@Service
class NewChatMembersGreetingService(
    private val chatService: ChatService,
    private val rulesService: RulesService,
    private val telegramCommandSender: TelegramCommandSender,
) {

    fun greet(members: IncomingChatMembers) {
        if (members.members.isEmpty()) {
            return
        }

        val chat = chatService.getEnabledChatByTelegramId(members.chatId.toString())
        if (chat?.rulesEnabled == false) {
            return
        }

        val ruleSet = chat?.let { rulesService.getRules(it)?.ruleset }
        val rules = if (ruleSet == null) {
            "Правил у нас пока нет, располагайся."
        } else {
            "Ознакомься с правилами чата:\n$ruleSet"
        }
        if (chat?.individualGreeting == true) {
            sendEphemeralGreetings(members, rules)
        } else {
            sendPublicGreeting(members, rules)
        }
    }

    private fun sendEphemeralGreetings(members: IncomingChatMembers, rules: String) {
        for (member in members.members.filterNot { it.isBot }) {
            val name = member.username?.let { "@$it" } ?: HtmlUtils.htmlEscape(member.displayName)
            telegramCommandSender.sendEphemeralMessage(
                members.chatId, member.userId, "Привет, $name!\n\n$rules", members.messageThreadId,
            )
        }
    }

    private fun sendPublicGreeting(members: IncomingChatMembers, rules: String) {
        if (members.members.any { it.isBot }) return
        val names = members.members.joinToString(" ") { "@${it.username}" }
        telegramCommandSender.sendReplyMessage(
            members.chatId,
            members.messageId,
            "Привет, $names!\n\n$rules",
            members.messageThreadId,
        )
    }
}
