package com.kursbul.core.model

import com.kursbul.core.api.KursbulJson
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertFailsWith
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import kotlinx.serialization.SerializationException
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

// Every fixture is made-up data.
class DecodingTest {
    private fun signIn(text: String): SignInOutcome = KursbulJson.decodeFromString<SignInResponse>(text).toOutcome()

    @Test
    fun loginSessionAnswer() {
        val outcome = signIn(
            """{"result":"SESSION","accessToken":"acc-1","refreshToken":"ref-1","accessTokenExpiresIn":900,
               "accountId":"00000000-0000-0000-0000-000000000001","emailVerified":true}""",
        )
        val tokens = (outcome as SignInOutcome.Session).tokens
        assertEquals("acc-1", tokens.accessToken)
        assertEquals("ref-1", tokens.refreshToken)
        assertEquals(900L, tokens.accessTokenExpiresIn)
        assertEquals("00000000-0000-0000-0000-000000000001", tokens.accountId)
        assertTrue(tokens.emailVerified)
    }

    @Test
    fun loginTwoFactorAnswer() {
        val outcome = signIn("""{"result":"TWO_FACTOR_REQUIRED","challengeToken":"chal-1","challengeExpiresIn":300}""")
        outcome as SignInOutcome.TwoFactorRequired
        assertEquals("chal-1", outcome.challengeToken)
        assertEquals(300L, outcome.expiresInSeconds)
    }

    @Test
    fun socialSignupRequiredAnswerWithNullNames() {
        val outcome = signIn("""{"result":"SIGNUP_REQUIRED","signupToken":"sig-1","email":"ayse@example.com","firstName":null,"lastName":"Yılmaz"}""")
        outcome as SignInOutcome.SignupRequired
        assertEquals("sig-1", outcome.signupToken)
        assertEquals("ayse@example.com", outcome.email)
        assertNull(outcome.firstName)
        assertEquals("Yılmaz", outcome.lastName)
    }

    @Test
    fun anUnknownOrIncompleteSignInAnswerNeverCrashes() {
        assertEquals(SignInOutcome.Unknown, signIn("""{"result":"SOMETHING_NEW","x":1}"""))
        assertEquals(SignInOutcome.Unknown, signIn("""{"result":"SESSION","accessToken":"a"}"""))
        assertEquals(SignInOutcome.Unknown, signIn("""{}"""))
    }

    @Test
    fun refreshAnswerHasNoResultField() {
        val t = KursbulJson.decodeFromString<SessionTokens>(
            """{"accessToken":"a2","refreshToken":"r2","accessTokenExpiresIn":900,"accountId":"acc","emailVerified":false,"newField":true}""",
        )
        assertEquals("r2", t.refreshToken)
        assertFalse(t.emailVerified)
    }

    @Test
    fun accountAnswerForAUser() {
        val account = KursbulJson.decodeFromString<Account>(
            """{
              "id":"00000000-0000-0000-0000-000000000002","accountType":"USER","email":"ayse@example.com","emailVerified":true,
              "firstName":"Ayşe","lastName":"Yılmaz","phone":"+905320000000","birthDate":"1990-05-17","status":"ACTIVE","hasPassword":true,
              "homeCityId":34,"homeCityName":"İstanbul","homeDistrictId":1,"homeDistrictName":"Örnek",
              "homeNeighborhoodId":null,"homeNeighborhoodName":null,"language":"TR","createdAt":"2026-12-01T10:15:30.123Z",
              "acceptedTermsVersion":"2026-12-01","acceptedPrivacyVersion":"2026-12-01","legalUpdateRequired":false,"brandNewField":{"a":1}
            }""",
        )
        assertEquals(AccountType.USER, account.accountType)
        assertEquals(AccountStatus.ACTIVE, account.status)
        assertEquals(AccountLanguage.TR, account.language)
        assertEquals(LocalDate.of(1990, 5, 17), account.birthDate)
        assertEquals(Instant.parse("2026-12-01T10:15:30.123Z"), account.createdAt)
        assertEquals(34, account.homeCityId)
        assertNull(account.homeNeighborhoodId)
        assertFalse(account.legalUpdateRequired)
    }

    @Test
    fun accountAnswerForAProviderManagerWithLegalUpdateRequired() {
        val account = KursbulJson.decodeFromString<Account>(
            """{"id":"x","accountType":"PROVIDER_MANAGER","email":"kurum@example.com","emailVerified":false,"firstName":"Can","lastName":"Demir",
               "phone":null,"birthDate":"1985-01-31","status":"ACTIVE","hasPassword":false,"language":"EN","createdAt":"2026-12-01T13:15:30+03:00",
               "acceptedTermsVersion":null,"acceptedPrivacyVersion":"2026-01-01","legalUpdateRequired":true}""",
        )
        assertEquals(AccountType.PROVIDER_MANAGER, account.accountType)
        assertTrue(account.legalUpdateRequired)
        assertNull(account.acceptedTermsVersion)
        assertEquals(Instant.parse("2026-12-01T10:15:30Z"), account.createdAt)
    }

    @Test
    fun anUnknownEnumValueDecodesToUnknown() {
        val account = KursbulJson.decodeFromString<Account>(
            """{"id":"x","accountType":"SUPERHERO","email":"a@example.com","firstName":"A","lastName":"B","status":"FROZEN","language":"DE"}""",
        )
        assertEquals(AccountType.UNKNOWN, account.accountType)
        assertEquals(AccountStatus.UNKNOWN, account.status)
        assertEquals(AccountLanguage.UNKNOWN, account.language)
    }

    @Test
    fun theUnknownValueIsNeverSent() {
        assertFailsWith<SerializationException> { KursbulJson.encodeToString(AccountType.serializer(), AccountType.UNKNOWN) }
        assertEquals("\"ADMIN\"", KursbulJson.encodeToString(AccountType.serializer(), AccountType.ADMIN))
    }

    @Test
    fun accountToStringHidesPersonalData() {
        val account = KursbulJson.decodeFromString<Account>("""{"id":"x","email":"secret@example.com","firstName":"Gizli","lastName":"Ad"}""")
        assertFalse(account.toString().contains("secret@example.com"))
        assertFalse(account.toString().contains("Gizli"))
    }

    @Test
    fun legalVersions() {
        val v = KursbulJson.decodeFromString<LegalVersions>(
            """{"terms":{"version":"2026-12-01","urlTr":"https://example.test/tr","urlEn":"https://example.test/en"},
               "privacy":{"version":"2026-12-02","urlTr":"https://example.test/p","urlEn":"https://example.test/pe"},
               "healthConsent":{"version":"2026-12-01"},"guardian":{"version":"2026-12-01"},"cookies":{"version":"2026-12-01"}}""",
        )
        assertEquals("2026-12-01", v.terms.version)
        assertEquals("2026-12-02", v.privacy.version)
        assertEquals("https://example.test/en", v.terms.urlEn)
        assertNull(v.cookies?.urlTr)
    }

    @Test
    fun requestsEncodeLikeTheApiExpects() {
        val register = RegisterRequest(
            email = "ayse@example.com", password = "kursbul2026", firstName = "Ayşe", lastName = "Yılmaz",
            birthDate = LocalDate.of(1990, 5, 17), accountType = SignUpAccountType.PROVIDER_MANAGER,
            acceptedTermsVersion = "2026-12-01", acceptedPrivacyVersion = "2026-12-01",
        )
        assertEquals(
            """{"email":"ayse@example.com","password":"kursbul2026","firstName":"Ayşe","lastName":"Yılmaz","birthDate":"1990-05-17",""" +
                """"accountType":"PROVIDER_MANAGER","acceptedTermsVersion":"2026-12-01","acceptedPrivacyVersion":"2026-12-01"}""",
            KursbulJson.encodeToString(RegisterRequest.serializer(), register),
        )
        assertEquals(
            """{"handoff":"h1","rawNonce":"n1","deviceLabel":"Android app (Test)"}""",
            KursbulJson.encodeToString(AppleHandoffRequest.serializer(), AppleHandoffRequest("h1", "n1", "Android app (Test)")),
        )
        assertEquals(
            """{"identityToken":"t","rawNonce":"n"}""",
            KursbulJson.encodeToString(AppleSignInRequest.serializer(), AppleSignInRequest("t", "n")),
        )
    }

    @Test
    fun requestsAndTokensHideSecretsInToString() {
        assertFalse(LoginRequest("a@example.com", "pass-word-1").toString().contains("pass-word-1"))
        assertFalse(SessionTokens("acc-secret", "ref-secret", 900, "id").toString().contains("secret"))
        assertFalse(RefreshRequest("ref-secret").toString().contains("secret"))
        assertFalse(SignInOutcome.TwoFactorRequired("chal-secret", 300).toString().contains("secret"))
    }
}
