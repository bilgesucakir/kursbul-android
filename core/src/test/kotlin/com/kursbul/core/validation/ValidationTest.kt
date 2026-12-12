package com.kursbul.core.validation

import com.kursbul.core.validation.ValidationError.ADULT_REQUIRED
import com.kursbul.core.validation.ValidationError.BIRTH_DATE_INVALID
import com.kursbul.core.validation.ValidationError.BIRTH_DATE_REQUIRED
import com.kursbul.core.validation.ValidationError.EMAIL_INVALID
import com.kursbul.core.validation.ValidationError.EMAIL_REQUIRED
import com.kursbul.core.validation.ValidationError.NAME_INVALID
import com.kursbul.core.validation.ValidationError.NAME_REQUIRED
import com.kursbul.core.validation.ValidationError.NAME_TOO_LONG
import com.kursbul.core.validation.ValidationError.PASSWORD_WEAK
import java.time.LocalDate
import org.junit.Test
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertNull

// Same cases as kursbul-vue-ui/src/validation.test.ts.
class ValidationTest {
    private val today = LocalDate.of(2026, 12, 6)

    @Test
    fun namesAcceptTurkishAndOtherLettersSpacesApostrophesHyphensDots() {
        for (n in listOf("Ayşe", "Çağrı Öztürk", "O'Brien", "Jean-Luc", "Mehmet A.", "İpek", "D’Arcy")) {
            assertNull(checkName(n), n)
        }
    }

    @Test
    fun namesRefuseEmptyDigitsLeadingSymbolAndOver100Characters() {
        assertEquals(NAME_REQUIRED, checkName("   "))
        assertEquals(NAME_INVALID, checkName("Ali2"))
        assertEquals(NAME_INVALID, checkName("-Ali"))
        assertEquals(NAME_TOO_LONG, checkName("a".repeat(101)))
        assertNull(checkName("a".repeat(100)))
    }

    @Test
    fun namesCollapseSpacesLikeTheApi() {
        assertEquals("Ayşe Nur", normalizeName("  Ayşe   Nur "))
        assertEquals("Ayşe Nur", normalizeName("Ayşe  Nur"))
        assertEquals("Ayşe Nur", normalizeName("Ayşe Nur "))
    }

    @Test
    fun emailAcceptsANormalAddressAndRefusesBrokenOnes() {
        assertNull(checkEmail(" veli@example.com "))
        assertEquals(EMAIL_REQUIRED, checkEmail(""))
        for (e in listOf("veli@", "veli@example", "a b@example.com", "a@@example.com")) {
            assertEquals(EMAIL_INVALID, checkEmail(e), e)
        }
        assertEquals(EMAIL_INVALID, checkEmail("a".repeat(250) + "@b.co"))
    }

    @Test
    fun newPasswordNeeds10To128CharactersWithALetterAndADigit() {
        assertNull(checkNewPassword("kursbul2026"))
        assertEquals(PASSWORD_WEAK, checkNewPassword("kısa1"))
        assertEquals(PASSWORD_WEAK, checkNewPassword("sadeceharfler"))
        assertEquals(PASSWORD_WEAK, checkNewPassword("1234567890"))
        assertEquals(PASSWORD_WEAK, checkNewPassword("a1" + "x".repeat(127)))
        assertNull(checkNewPassword("a1" + "x".repeat(126)))
    }

    @Test
    fun birthDateNeedsAFullDateNotInTheFutureAnd18OrOlder() {
        assertEquals(BIRTH_DATE_REQUIRED, checkBirthDate("", today))
        assertEquals(BIRTH_DATE_INVALID, checkBirthDate("2030-01-01", today))
        assertEquals(BIRTH_DATE_INVALID, checkBirthDate("1899-12-31", today))
        assertEquals(ADULT_REQUIRED, checkBirthDate("2008-12-07", today))
        assertNull(checkBirthDate("2008-12-06", today))
    }

    @Test
    fun birthDateThatIsNotARealDateIsInvalid() {
        assertEquals(BIRTH_DATE_INVALID, checkBirthDate("1990-02-30", today))
        assertEquals(BIRTH_DATE_INVALID, checkBirthDate("17.05.1990", today))
    }

    @Test
    fun birthDateTextFromThePickers() {
        assertEquals("1990-05-07", birthDateIso(7, 5, 1990))
        assertEquals("", birthDateIso(null, 5, 1990))
        assertEquals("", birthDateIso(7, null, 1990))
        assertEquals("", birthDateIso(7, 5, null))
        assertEquals("", birthDateIso(31, 2, 1990), "31 Şubat does not exist")
        assertEquals("2000-02-29", birthDateIso(29, 2, 2000))
    }
}
