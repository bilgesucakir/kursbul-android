package com.kursbul.core.chat

import com.kursbul.core.api.Chat
import com.kursbul.core.model.ChatMessage
import com.kursbul.core.model.Conversation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The pure rules of the chat screens (web `chat/helpers.ts`): merging pages, day lines, the length check, the accent colour of a kurum.
 * Message bodies only pass through here as values; nothing is logged or stored.
 */
public object ChatLogic {
    /** Days are Istanbul days, as on the web. */
    public val ZONE: ZoneId = ZoneId.of("Europe/Istanbul")

    /** How many of the five type colours a kurum can wear. */
    private const val HUES = 5

    /** The characters left are shown only this close to the limit. */
    private const val SHOW_LEFT_FROM = 200

    /** The id of a list's first and last message, for the `before` and `after` cursors. */
    public fun firstId(items: List<ChatMessage>): String? = items.firstOrNull()?.id
    public fun lastId(items: List<ChatMessage>): String? = items.lastOrNull()?.id

    /** Older messages go in front; one that is already there is not added twice. */
    public fun mergeOlder(current: List<ChatMessage>, older: List<ChatMessage>): List<ChatMessage> {
        val have = current.mapTo(HashSet()) { it.id }
        return older.filter { it.id !in have } + current
    }

    /** Newer messages go at the end; one that is already there (a sent one, a repeated poll) is not added twice. */
    public fun mergeNewer(current: List<ChatMessage>, newer: List<ChatMessage>): List<ChatMessage> {
        val have = current.mapTo(HashSet()) { it.id }
        return current + newer.filter { it.id !in have }
    }

    /** A date line or a message, in the order they are drawn (oldest first). */
    public sealed interface ThreadItem {
        public val key: String

        public data class Day(val date: LocalDate) : ThreadItem {
            override val key: String get() = "day-$date"
        }

        public data class Item(val message: ChatMessage) : ThreadItem {
            override val key: String get() = message.id
        }
    }

    /** Messages (oldest first) with a date line before the first message of each day. A message without a time stays in the day before it. */
    public fun withDayLines(messages: List<ChatMessage>, zone: ZoneId = ZONE): List<ThreadItem> {
        val out = ArrayList<ThreadItem>(messages.size + 4)
        var last: LocalDate? = null
        for (m in messages) {
            val day = m.createdAt?.let { dayOf(it, zone) } ?: last
            if (day != null && day != last) {
                out += ThreadItem.Day(day)
                last = day
            }
            out += ThreadItem.Item(m)
        }
        return out
    }

    public fun dayOf(instant: Instant, zone: ZoneId = ZONE): LocalDate = instant.atZone(zone).toLocalDate()

    /** Where a moment sits relative to [now]: the list shows the clock today, "Dün" yesterday, otherwise the date. */
    public enum class DayRelation { TODAY, YESTERDAY, EARLIER }

    public fun relation(instant: Instant, now: Instant = Instant.now(), zone: ZoneId = ZONE): DayRelation {
        val day = dayOf(instant, zone)
        val today = dayOf(now, zone)
        return when (day) {
            today -> DayRelation.TODAY
            today.minusDays(1) -> DayRelation.YESTERDAY
            else -> DayRelation.EARLIER
        }
    }

    /** The result of checking a message before it is sent. */
    public sealed interface BodyCheck {
        public data class Ok(val body: String) : BodyCheck
        public data object Empty : BodyCheck
        public data object TooLong : BodyCheck
    }

    /** 1 to [Chat.MESSAGE_MAX] characters after trimming. */
    public fun checkBody(text: String): BodyCheck {
        val body = text.trim()
        return when {
            body.isEmpty() -> BodyCheck.Empty
            body.length > Chat.MESSAGE_MAX -> BodyCheck.TooLong
            else -> BodyCheck.Ok(body)
        }
    }

    /** Characters left, shown only close to the limit (the last 200); null before that. It can be negative once over. */
    public fun charsLeft(text: String): Int? {
        val left = Chat.MESSAGE_MAX - text.trim().length
        return if (left <= SHOW_LEFT_FROM) left else null
    }

    /** The row of a conversation that changed, put in front of the others (a new message moves its thread to the top). */
    public fun bumpToTop(items: List<Conversation>, row: Conversation): List<Conversation> = listOf(row) + items.filter { it.id != row.id }

    /** The accent of a kurum among the five type colours, the same every time (a stable hash of its id, as the web `hueClass`). */
    public fun hueIndex(id: String): Int {
        var h = 0L
        var i = 0
        while (i < id.length) {
            val cp = id.codePointAt(i)
            h = (h * 31 + cp) and 0xFFFFFFFFL
            i += Character.charCount(cp)
        }
        return (h % HUES).toInt()
    }
}
