package com.kursbul.core.model

import kotlinx.serialization.Serializable

/** One legal text: its current version and the web pages that show it (API doc 26). */
@Serializable
public data class LegalText(val version: String, val urlTr: String? = null, val urlEn: String? = null)

/** `GET /legal/versions` (public). Sign-up and the accept screen send these versions back. */
@Serializable
public data class LegalVersions(
    val terms: LegalText,
    val privacy: LegalText,
    val healthConsent: LegalText? = null,
    val guardian: LegalText? = null,
    val cookies: LegalText? = null,
)

/** `POST /accounts/{accountId}/consents` after a new version (answer 204). */
@Serializable
public data class AcceptLegalRequest(val termsVersion: String, val privacyVersion: String)
