package com.kursbul.app.ui

import com.kursbul.app.ui.components.pagerItems
import org.junit.Assert.assertEquals
import org.junit.Test

/** The same page numbers as the web PagerNav. */
class PagerItemsTest {
    @Test
    fun onePageIsJust1() = assertEquals(listOf(1), pagerItems(1, 1))

    @Test
    fun noPagesStillShows1() = assertEquals(listOf(1), pagerItems(1, 0))

    @Test
    fun fewPagesAreAllShown() = assertEquals(listOf(1, 2, 3), pagerItems(2, 3))

    @Test
    fun theMiddleHasGapsOnBothSides() = assertEquals(listOf(1, null, 4, 5, 6, null, 20), pagerItems(5, 20))

    @Test
    fun theStartHasOneGap() = assertEquals(listOf(1, 2, null, 20), pagerItems(1, 20))

    @Test
    fun theEndHasOneGap() = assertEquals(listOf(1, null, 19, 20), pagerItems(20, 20))

    @Test
    fun noGapForASingleMissingNeighbour() = assertEquals(listOf(1, 2, 3, 4, null, 10), pagerItems(3, 10))
}
