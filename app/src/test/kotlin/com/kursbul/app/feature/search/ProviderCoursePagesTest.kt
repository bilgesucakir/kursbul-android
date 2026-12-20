package com.kursbul.app.feature.search

import org.junit.Assert.assertEquals
import org.junit.Test

/** The kurum page shows its courses 10 a page (web ProviderView `COURSES_PER_PAGE`). */
class ProviderCoursePagesTest {
    private val courses = (1..23).toList()

    @Test
    fun countsPagesOfTen() {
        assertEquals(1, pageCount(0))
        assertEquals(1, pageCount(10))
        assertEquals(3, pageCount(23))
    }

    @Test
    fun slicesThePageAndKeepsInsideTheList() {
        assertEquals((1..10).toList(), pageOf(courses, 1))
        assertEquals(listOf(21, 22, 23), pageOf(courses, 3))
        assertEquals(listOf(21, 22, 23), pageOf(courses, 9))
        assertEquals(emptyList<Int>(), pageOf(emptyList<Int>(), 1))
    }
}
