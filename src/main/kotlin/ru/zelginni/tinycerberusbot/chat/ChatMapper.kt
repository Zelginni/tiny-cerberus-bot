package ru.zelginni.tinycerberusbot.chat

fun ChatInsertDto.toDbModel(): Chat
    = Chat(
        telegramId = telegramId,
        name = name,
        warnLimit = warnLimit,
        fullStatisticsLimit = fullStatisticsLimit,
        ignoredStatisticsMessageThreadIds = ignoredStatisticsMessageThreadIds.toMutableSet(),
    )

fun Chat.toViewModel(): ChatViewDto
    = ChatViewDto(
    id = id,
    name = name,
    telegramId = telegramId,
    enabled = enabled,
    warnLimit = warnLimit,
    bayanEnabled = bayanEnabled,
    digestEnabled = digestEnabled,
    rulesEnabled = rulesEnabled,
    statisticsEnabled = statisticsEnabled,
    individualGreeting = individualGreeting,
    pythiaEnabled = pythiaEnabled,
    fullStatisticsLimit = fullStatisticsLimit,
    ignoredStatisticsMessageThreadIds = ignoredStatisticsMessageThreadIds.sorted(),
)
