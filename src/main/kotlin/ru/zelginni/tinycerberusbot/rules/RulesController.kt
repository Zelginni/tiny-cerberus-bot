package ru.zelginni.tinycerberusbot.rules

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

data class ChatRulesDto(val ruleset: String)

@RestController
@RequestMapping("/admin/chat/{telegramId}/rules")
class RulesController(private val rulesService: RulesService) {
    @GetMapping
    fun getChatRules(@PathVariable telegramId: Long): ChatRulesDto {
        val text = rulesService.getRules(availableChat(telegramId))?.ruleset
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Rules not set")
        return ChatRulesDto(text)
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun updateChatRules(@PathVariable telegramId: Long, @RequestBody request: ChatRulesDto) {
        try {
            rulesService.addRules(availableChat(telegramId), request.ruleset)
        } catch (e: InvalidRules) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, e.message, e)
        }
    }

    private fun availableChat(telegramId: Long) = rulesService.getChatWithRulesEnabled(telegramId)
        ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Rules unavailable for chat $telegramId")
}
