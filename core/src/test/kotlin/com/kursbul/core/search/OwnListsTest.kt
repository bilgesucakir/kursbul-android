package com.kursbul.core.search

import com.kursbul.core.model.CourseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnListsTest {
    private val yuzme = OwnRow(CourseType.SPORTS, "Yüzme", "Deniz Spor", "Ada Işık")
    private val cizim = OwnRow(CourseType.ART, "Çizim", "Renk Atölyesi", "Can Işık")
    private val dans = OwnRow(CourseType.ART, "Dans", "Deniz Spor", "Ada Işık")
    private val all = listOf(yuzme, cizim, dans)

    private fun shown(q: OwnQuery) = q.apply(all) { it }

    @Test
    fun theSearchLooksAtCourseKurumAndStudentWithoutTurkishLetters() {
        assertEquals(listOf(yuzme), shown(OwnQuery(text = "yuzme")))
        assertEquals(all, shown(OwnQuery(text = "ISIK")))
        assertEquals(all, shown(OwnQuery(text = "isik")))
        assertEquals(listOf(dans), shown(OwnQuery(text = " ada  dans ")))
        assertEquals(listOf(yuzme, dans), shown(OwnQuery(text = "deniz")))
    }

    @Test
    fun filtersWorkTogether() {
        assertEquals(listOf(dans), shown(OwnQuery(type = CourseType.ART, provider = "Deniz Spor")))
        assertEquals(listOf(cizim), shown(OwnQuery(student = "Can Işık")))
    }

    @Test
    fun theOrders() {
        assertEquals(all, shown(OwnQuery()))
        assertEquals(listOf(dans, cizim, yuzme), shown(OwnQuery(sort = OwnSort.OLDEST)))
        assertEquals(listOf(cizim, dans, yuzme), shown(OwnQuery(sort = OwnSort.NAME_ASC)))
        assertEquals(listOf(yuzme, dans, cizim), shown(OwnQuery(sort = OwnSort.NAME_DESC)))
    }

    @Test
    fun clearingKeepsTheOrder() {
        val q = OwnQuery("a", CourseType.ART, "x", "y", OwnSort.NAME_ASC)
        assertEquals(3, q.active)
        assertTrue(q.narrowed)
        assertEquals(OwnQuery(sort = OwnSort.NAME_ASC), q.cleared())
        assertFalse(q.cleared().narrowed)
    }

    @Test
    fun onlyWhatIsInTheListIsOfferedAndOnlyWhenThereIsAChoice() {
        val c = OwnChoices.of(all)
        assertEquals(listOf(CourseType.SPORTS, CourseType.ART), c.types)
        assertEquals(listOf("Ada Işık", "Can Işık"), c.students)
        assertEquals(listOf("Deniz Spor", "Renk Atölyesi"), c.providers)
        assertEquals(0, OwnChoices.of(listOf(yuzme)).filters)
    }
}
