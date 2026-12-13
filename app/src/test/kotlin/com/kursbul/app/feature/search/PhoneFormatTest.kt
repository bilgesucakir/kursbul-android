package com.kursbul.app.feature.search

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneFormatTest {
    @Test
    fun turkishNumberIsGroupedLikeTheWeb() {
        assertEquals("+90 850 000 00 01", formatPhone("+908500000001"))
        assertEquals("+90 532 123 45 67", formatPhone(" +905321234567 "))
    }

    @Test
    fun anythingElseStaysAsItIs() {
        assertEquals("+4930123456", formatPhone("+4930123456"))
        assertEquals("0532 123 45 67", formatPhone("0532 123 45 67"))
    }
}
