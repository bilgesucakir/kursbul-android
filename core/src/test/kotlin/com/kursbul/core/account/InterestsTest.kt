package com.kursbul.core.account

import com.kursbul.core.model.BranchInterest
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertTrue
import org.junit.Test
import java.util.Locale

/** The same cases as the web `src/account/interests.test.ts`. */
class InterestsTest {
    private val tr = Locale.forLanguageTag("tr")
    private val en = Locale.ENGLISH

    private fun b(id: Int, tr: String, en: String = tr) = BranchInterest(id = id, nameTr = tr, nameEn = en)

    @Test
    fun tickingAddsAndUntickingRemoves() {
        assertEquals(Toggle(listOf(1, 2), false), toggleInterest(listOf(1), 2, on = true))
        assertEquals(Toggle(listOf(1), false), toggleInterest(listOf(1, 2), 2, on = false))
        assertEquals(Toggle(listOf(1), false), toggleInterest(listOf(1), 1, on = true))
        assertEquals(Toggle(listOf(1), false), toggleInterest(listOf(1), 9, on = false))
    }

    @Test
    fun tickingPastTheLimitIsRefusedButUntickingStillWorks() {
        val full = (1..MAX_INTERESTS).toList()
        assertEquals(Toggle(full, blocked = true), toggleInterest(full, 99, on = true))
        assertEquals(MAX_INTERESTS - 1, toggleInterest(full, 3, on = false).ids.size)
    }

    @Test
    fun theOrderDoesNotMakeAChange() {
        assertTrue(sameSelection(listOf(1, 2, 3), listOf(3, 1, 2)))
        assertFalse(sameSelection(listOf(1, 2), listOf(1, 2, 3)))
        assertTrue(sameSelection(emptyList(), emptyList()))
    }

    @Test
    fun searchFollowsTurkishLetters() {
        val list = listOf(b(1, "Işık Sanatı"), b(2, "İp Atlama"), b(3, "Yüzme"))
        assertEquals(listOf(1), filterByName(list, "ışık", tr).map { it.id })
        assertEquals(listOf(2), filterByName(list, "İP", tr).map { it.id })
        assertEquals(3, filterByName(list, "  ", tr).size)
    }

    @Test
    fun namesFollowTheLanguage() {
        val list = listOf(b(1, "Yüzme", "Swimming"), b(2, "Çello", "Cello"), b(3, "Bale", "Ballet"))
        assertEquals(listOf("Bale", "Çello", "Yüzme"), sortByName(list, tr).map { it.nameIn(tr) })
        assertEquals(listOf("Ballet", "Cello", "Swimming"), sortByName(list, en).map { it.nameIn(en) })
        assertEquals(listOf(1), filterByName(list, "swim", en).map { it.id })
    }

    @Test
    fun aLongGroupShowsTenPlusTheChosenOnes() {
        val items = (1..30).toList()
        assertEquals((1..10).toList() + 25, shownBranches(items, listOf(25), "", opened = false, id = { it }))
        assertEquals(30, shownBranches(items, emptyList(), "", opened = true, id = { it }).size)
        assertEquals(30, shownBranches(items, emptyList(), "y", opened = false, id = { it }).size)
        assertEquals(5, shownBranches((1..5).toList(), emptyList(), "", opened = false, id = { it }).size)
    }
}
