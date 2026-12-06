package ru.zelginni.tinycerberusbot.telegram.command

import org.springframework.stereotype.Component
import ru.zelginni.tinycerberusbot.rules.InvalidRules
import ru.zelginni.tinycerberusbot.rules.RulesService
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramChatMemberService
import ru.zelginni.tinycerberusbot.telegram.gateway.TelegramCommandSender

@Component
class AddRulesCommandHandler(
    telegramCommandSender: TelegramCommandSender,
    chatMemberService: TelegramChatMemberService,
    private val rulesService: RulesService,
) : AbstractCommandHandler(telegramCommandSender, chatMemberService) {

    override val commandName = "addrules"

    override fun handleCommand(command: ChatCommand) {
        val chat = rulesService.getChatWithRulesEnabled(command.chatId)
        if (chat == null) {
            reply(command, "Аид запретил мне оперировать правилами в этом чате.")
            return
        }

        try {
            rulesService.addRules(chat, command.arguments)
        } catch (e: InvalidRules) {
            return reply(command, e.message!!)
        }
        reply(command, "Правила чата обновлены.")
    }
}
