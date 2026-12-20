package com.kursbul.core.chat

import com.kursbul.core.chat.ChatLogic.BodyCheck
import com.kursbul.core.chat.ChatLogic.DayRelation
import com.kursbul.core.chat.ChatLogic.ThreadItem
import com.kursbul.core.model.ChatMessage
import com.kursbul.core.model.Conversation
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ChatLogicTest {
    private fun m(id: String, at: String? = null) = ChatMessage(id = id, createdAt = at?.let { Instant.parse(it) })

    @Test
    fun olderGoInFrontAndRepeatsAreDropped() {
        val merged = ChatLogic.mergeOlder(listOf(m("3"), m("4")), listOf(m("1"), m("2"), m("3")))
        assertEquals(listOf("1", "2", "3", "4"), merged.map { it.id })
    }

    @Test
    fun newerGoAtTheEndAndRepeatsAreDropped() {
        val merged = ChatLogic.mergeNewer(listOf(m("1"), m("2")), listOf(m("2"), m("3")))
        assertEquals(listOf("1", "2", "3"), merged.map { it.id })
        assertEquals("1", ChatLogic.firstId(merged))
        assertEquals("3", ChatLogic.lastId(merged))
        assertNull(ChatLogic.lastId(emptyList()))
    }

    @Test
    fun aDayLineComesBeforeTheFirstMessageOfEachIstanbulDay() {
        // 21:30Z is already the next day in Istanbul (UTC+3)
        val items = ChatLogic.withDayLines(
            listOf(m("1", "2026-12-19T10:00:00Z"), m("2", "2026-12-19T20:59:00Z"), m("3", "2026-12-19T21:30:00Z"), m("4", null)),
        )
        assertEquals(
            listOf("day-2026-12-19", "1", "2", "day-2026-12-20", "3", "4"),
            items.map { it.key },
        )
        assertEquals(LocalDate.of(2026, 12, 20), (items[3] as ThreadItem.Day).date)
    }

    @Test
    fun aMomentIsTodayYesterdayOrEarlier() {
        val now = Instant.parse("2026-12-20T12:00:00Z")
        assertEquals(DayRelation.TODAY, ChatLogic.relation(Instant.parse("2026-12-20T01:00:00Z"), now))
        assertEquals(DayRelation.YESTERDAY, ChatLogic.relation(Instant.parse("2026-12-19T12:00:00Z"), now))
        assertEquals(DayRelation.EARLIER, ChatLogic.relation(Instant.parse("2026-12-10T12:00:00Z"), now))
    }

    @Test
    fun theBodyIsTrimmedAndChecked() {
        assertEquals(BodyCheck.Ok("Merhaba"), ChatLogic.checkBody("  Merhaba \n"))
        assertEquals(BodyCheck.Empty, ChatLogic.checkBody("  \n "))
        assertEquals(BodyCheck.Ok("a".repeat(2000)), ChatLogic.checkBody(" " + "a".repeat(2000)))
        assertEquals(BodyCheck.TooLong, ChatLogic.checkBody("a".repeat(2001)))
    }

    @Test
    fun charactersLeftShowOnlyNearTheLimit() {
        assertNull(ChatLogic.charsLeft("a".repeat(1700)))
        assertEquals(200, ChatLogic.charsLeft("a".repeat(1800)))
        assertEquals(-1, ChatLogic.charsLeft("a".repeat(2001)))
    }

    @Test
    fun aRowThatChangedGoesToTheTop() {
        val rows = listOf(Conversation("a"), Conversation("b"), Conversation("c"))
        assertEquals(listOf("c", "a", "b"), ChatLogic.bumpToTop(rows, Conversation("c", unreadCount = 1)).map { it.id })
    }

    @Test
    fun aKurumAlwaysWearsTheSameOfFiveColours() {
        val id = "0b6f6f1c-3f0d-4c0e-9a77-1d2f2d3a4b5c"
        assertEquals(ChatLogic.hueIndex(id), ChatLogic.hueIndex(id))
        assertTrue(ChatLogic.hueIndex(id) in 0..4)
        // the web hash of "a" is 97 and 97 % 5 = 2
        assertEquals(2, ChatLogic.hueIndex("a"))
    }
}
