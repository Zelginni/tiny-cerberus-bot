package ru.zelginni.tinycerberusbot.rules

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.zelginni.tinycerberusbot.chat.Chat
import ru.zelginni.tinycerberusbot.chat.ChatService

@Service
class RulesService(
    private val rulesRepository: RulesRepository,
    private val chatService: ChatService,
) {
    fun getChatWithRulesEnabled(telegramId: Long): Chat? =
        chatService.getEnabledChatByTelegramId(telegramId.toString())?.takeUnless { it.rulesEnabled == false }

    @Transactional
    fun addRules(chat: Chat, ruleset: String?) {
        if (ruleset.isNullOrBlank()) throw InvalidRules("Правила не могут быть без текста.")
        if (ruleset.length > 3000) throw InvalidRules("Объем правил не может превышать 3000 символов.")

        val rules = rulesRepository.findByChatId(
                chat.id ?: throw IllegalStateException("How does chat not have its id?!"))
                ?: Rules(null, ruleset, chat)
        rules.ruleset = ruleset
        rulesRepository.saveAndFlush(rules)
    }

    @Transactional
    fun removeRules(chat: Chat) {
        rulesRepository.deleteByChatId(
                chat.id ?: throw IllegalStateException("How does chat not have its id?!"))
    }

    fun getRules(chat: Chat): Rules? {
        return rulesRepository.findByChatId(
                chat.id ?: throw IllegalStateException("How does chat not have its id?!"))
    }
}

class InvalidRules(message: String) : IllegalArgumentException(message)
