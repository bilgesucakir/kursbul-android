package com.kursbul.core.auth

import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertTrue
import org.junit.Test

class DeviceLabelTest {
    @Test
    fun usesTheModelNotTheUsersDeviceName() {
        assertEquals("Android app (Pixel 8)", DeviceLabel.forModel("Pixel 8"))
    }

    @Test
    fun withoutAModelItIsJustTheApp() {
        assertEquals("Android app", DeviceLabel.forModel(null))
        assertEquals("Android app", DeviceLabel.forModel("  \n"))
    }

    @Test
    fun controlCharactersAreDroppedAndTheLengthStaysWithin100() {
        assertEquals("Android app (AB)", DeviceLabel.forModel("A\u0000B"))
        assertTrue(DeviceLabel.forModel("M".repeat(300)).length <= 100)
    }
}
