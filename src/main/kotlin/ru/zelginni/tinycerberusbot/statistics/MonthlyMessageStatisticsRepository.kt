package ru.zelginni.tinycerberusbot.statistics

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.support.JdbcUtils
import org.springframework.stereotype.Repository
import java.time.YearMonth
import java.time.ZoneOffset
import ru.zelginni.tinycerberusbot.telegram.IncomingChatMessage

@Repository
class MonthlyMessageStatisticsRepository(private val jdbc: JdbcTemplate) {
    private val postgres by lazy {
        JdbcUtils.extractDatabaseMetaData(jdbc.dataSource!!) { it.databaseProductName } == "PostgreSQL"
    }

    fun increment(message: IncomingChatMessage) {
        val sentAt = message.sentAt.atOffset(ZoneOffset.UTC)
        val monthStart = YearMonth.from(sentAt).atDay(1)
        jdbc.update(if (postgres) INCREMENT_TOTAL else MERGE_TOTAL, message.chatId, message.userId, sentAt)
        jdbc.update(if (postgres) INCREMENT_MONTH else MERGE_MONTH, message.chatId, monthStart, message.userId)
    }

    fun find(chatId: Long, month: YearMonth, limit: Int?): List<MessageStatisticView> {
        val sql = """
            select user_id, message_count from cerberus.monthly_message_statistics
            where chat_id = ? and month_start = ?
            order by message_count desc, user_id
        """.trimIndent()
        val monthStart = month.atDay(1)
        val rowMapper = org.springframework.jdbc.core.RowMapper { row, _ ->
            MessageStatisticView(chatId, row.getLong("user_id"), row.getLong("message_count"), null)
        }
        return if (limit == null) jdbc.query(sql, rowMapper, chatId, monthStart)
        else jdbc.query("$sql limit ?", rowMapper, chatId, monthStart, limit)
    }

    private companion object {
        const val INCREMENT_TOTAL = """
            insert into cerberus.message_statistics as totals (chat_id, user_id, last_message_at, message_count)
            values (?, ?, ?, 1)
            on conflict (chat_id, user_id) do update set
                message_count = totals.message_count + 1,
                last_message_at = greatest(totals.last_message_at, excluded.last_message_at)
        """
        const val INCREMENT_MONTH = """
            insert into cerberus.monthly_message_statistics as monthly (chat_id, month_start, user_id, message_count)
            values (?, ?, ?, 1)
            on conflict (chat_id, month_start, user_id) do update set message_count = monthly.message_count + 1
        """
        const val MERGE_TOTAL = """
            merge into cerberus.message_statistics t
            using (values (cast(? as bigint), cast(? as bigint), cast(? as timestamp with time zone)))
                s(chat_id, user_id, sent_at)
            on t.chat_id = s.chat_id and t.user_id = s.user_id
            when matched then update set message_count = t.message_count + 1,
                last_message_at = greatest(t.last_message_at, s.sent_at)
            when not matched then insert (chat_id, user_id, last_message_at, message_count)
                values (s.chat_id, s.user_id, s.sent_at, 1)
        """
        const val MERGE_MONTH = """
            merge into cerberus.monthly_message_statistics t
            using (values (cast(? as bigint), cast(? as date), cast(? as bigint))) s(chat_id, month_start, user_id)
            on t.chat_id = s.chat_id and t.month_start = s.month_start and t.user_id = s.user_id
            when matched then update set message_count = t.message_count + 1
            when not matched then insert (chat_id, month_start, user_id, message_count)
                values (s.chat_id, s.month_start, s.user_id, 1)
        """
    }
}
