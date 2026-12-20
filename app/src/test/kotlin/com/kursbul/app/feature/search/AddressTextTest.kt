package com.kursbul.app.feature.search

import com.kursbul.core.model.ExactVenue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddressTextTest {
    @Test
    fun anAddressThatOnlyRepeatsTheLabelIsLeftOut() {
        assertNull(ExactVenue(label = "Kadıköy rıhtım", addressLine = "Kadıköy Rıhtım").addressOrNull())
        assertNull(ExactVenue(label = "Salon", addressLine = " ").addressOrNull())
        assertNull(ExactVenue(label = "Salon", addressLine = null).addressOrNull())
    }

    @Test
    fun aDifferentAddressStays() {
        assertEquals("Gülhane Parkı", ExactVenue(label = "Moda Spor Salonu", addressLine = "Gülhane Parkı").addressOrNull())
        assertEquals("Sok. 1", ExactVenue(label = null, addressLine = "Sok. 1").addressOrNull())
    }
}
