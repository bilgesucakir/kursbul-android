package com.kursbul.core.panel

import com.kursbul.core.api.AdminLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFormsTest {
    @Test
    fun aDistrictCentreIsNotAPin() {
        val f = LocationForms.fromLocation(AdminLocation(id = "l", districtId = 3, neighborhoodId = 9, latitude = 41.0, longitude = 29.0, hasCoordinates = false))
        assertFalse(f.hasPin)
        assertNull(f.accessibility["ACCESSIBLE_TOILET"])
    }

    @Test
    fun checks() {
        val e = LocationForms.validate(LocationForms.Form(showExactAddress = true))
        assertEquals(FormProblem.Code.DISTRICT_REQUIRED, e["districtId"]?.code)
        assertEquals(FormProblem.Code.ADDRESS_FOR_EXACT, e["addressLine"]?.code)
        assertEquals(FormProblem.Code.PIN_FOR_EXACT, e["showExactAddress"]?.code)
        assertEquals(FormProblem.Code.ACCESSIBILITY_INCOMPLETE, e["accessibility"]?.code)
        val ok = LocationForms.Form(districtId = 1, neighborhoodId = 2, accessibility = LocationForms.FEATURES.associateWith { false })
        assertTrue(LocationForms.validate(ok).isEmpty())
    }

    @Test
    fun removingThePinHidesTheAddress() {
        val f = LocationForms.withPin(LocationForms.Form(showExactAddress = true, latitude = 1.0, longitude = 2.0), null, null)
        assertFalse(f.showExactAddress)
        val r = LocationForms.request(LocationForms.Form(districtId = 1, neighborhoodId = 2, showExactAddress = true, label = " "), 4)
        assertFalse(r.showExactAddress)
        assertNull(r.label)
        assertEquals(4, r.version)
    }
}
