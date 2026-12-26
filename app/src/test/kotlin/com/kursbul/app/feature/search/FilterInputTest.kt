package com.kursbul.app.feature.search

import com.kursbul.core.search.SearchFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/** The number boxes of the filter sheet. */
class FilterInputTest {
    @Test
    fun aCommaIsADecimalPoint() {
        assertEquals("1,5", decimalInput("1,5", "1,", SearchFilters.MAX_HOURS))
        assertEquals(1.5, decimalValue("1,5")!!, 0.0)
        assertEquals(1.5, decimalValue("1.5")!!, 0.0)
        assertNull(decimalValue(""))
    }

    @Test
    fun aNumberOverTheLimitIsNotTaken() {
        assertEquals("16", decimalInput("169", "16", SearchFilters.MAX_HOURS))
        assertEquals("168", decimalInput("168", "16", SearchFilters.MAX_HOURS))
        assertEquals("10", wholeInput("101", "10", SearchFilters.MAX_SESSIONS))
        assertEquals("1000000", wholeInput("1000000", "100000", SearchFilters.MAX_PRICE))
        assertEquals("1000000", wholeInput("10000009", "1000000", SearchFilters.MAX_PRICE))
        assertEquals("", wholeInput("", "5", SearchFilters.MAX_SESSIONS))
    }

    @Test
    fun aSecondCommaIsNotTaken() {
        assertEquals("1,5", decimalInput("1,5,", "1,5", SearchFilters.MAX_HOURS))
    }

    @Test
    fun theNumberIsWrittenInTheLanguageOfTheApp() {
        assertEquals("1,5", numberText(1.5, Locale.forLanguageTag("tr")))
        assertEquals("1.5", numberText(1.5, Locale.ENGLISH))
        assertEquals("2", numberText(2.0, Locale.ENGLISH))
    }
}
