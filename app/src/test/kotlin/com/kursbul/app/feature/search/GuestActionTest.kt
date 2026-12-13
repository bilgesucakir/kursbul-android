package com.kursbul.app.feature.search

import com.kursbul.app.R
import com.kursbul.app.ui.navigation.startRoute
import com.kursbul.app.ui.navigation.Routes
import com.kursbul.app.session.AppState
import com.kursbul.app.ui.navigation.Side
import com.kursbul.app.testing.account
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File

class GuestActionTest {
    /** The `<string name="...">text</string>` pairs of a values file (the unit-test working directory is the `app` module). */
    private fun strings(dir: String): Map<String, String> {
        val text = File("src/main/res/$dir/strings.xml").readText()
        return Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }

    @Test
    fun everyGuestActionHasItsOwnSentence() {
        assertEquals(R.string.guest_dialog_save, GuestAction.SAVE.text)
        assertEquals(R.string.guest_dialog_apply, GuestAction.APPLY.text)
        assertEquals(R.string.guest_dialog_message, GuestAction.MESSAGE.text)
        assertEquals(GuestAction.entries.size, GuestAction.entries.map { it.text }.toSet().size)
    }

    @Test
    fun theTurkishDialogTextsAreTheWebTexts() {
        val tr = strings("values")
        assertEquals("Giriş yapın", tr["guest_dialog_title"])
        assertEquals("Bu kursu kaydetmek için giriş yapmanız gerekiyor.", tr["guest_dialog_save"])
        assertEquals("Bu kursa başvurmak için giriş yapmanız gerekiyor.", tr["guest_dialog_apply"])
        assertEquals("Mesaj göndermek için giriş yapmanız gerekiyor.", tr["guest_dialog_message"])
        assertEquals("Giriş yap", tr["action_sign_in"])
        assertEquals("Vazgeç", tr["action_cancel"])
        assertEquals("Kurslara göz at", tr["login_browse"])
    }

    @Test
    fun theEnglishDialogTextsAreTheWebTexts() {
        val en = strings("values-en")
        assertEquals("Sign in", en["guest_dialog_title"])
        assertEquals("You need to sign in to save this course.", en["guest_dialog_save"])
        assertEquals("You need to sign in to apply for this course.", en["guest_dialog_apply"])
        assertEquals("You need to sign in to send a message.", en["guest_dialog_message"])
        assertEquals("Browse courses", en["login_browse"])
    }

    @Test
    fun englishNeverSaysKurum() {
        for ((name, text) in strings("values-en")) assertNotEquals("$name says Kurum", true, text.contains("Kurum", ignoreCase = true))
    }

    @Test
    fun everyTurkishStringHasAnEnglishTwinAndTheOtherWayRound() {
        val tr = strings("values").filterKeys { it != "app_name" && it != "wordmark" }.keys
        val en = strings("values-en").keys
        assertEquals(emptySet<String>(), tr - en)
        assertEquals(emptySet<String>(), en - tr)
    }

    @Test
    fun theSignedOutAppStartsOnSignInAndEveryoneElseOnTheTabs() {
        assertEquals(Routes.SIGN_IN, startRoute(AppState.SignedOut))
        assertEquals(Routes.MAIN, startRoute(AppState.Ready(account(), Side.USER)))
        assertEquals(Routes.MAIN, startRoute(AppState.Ready(account(), Side.KURUM)))
        assertEquals(Routes.MAIN, startRoute(AppState.NeedsVerification(account())))
    }
}
