package com.kursbul.app.feature.auth

import com.kursbul.app.R
import com.kursbul.app.data.AuthBackend
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.LegalText
import com.kursbul.core.model.LegalVersions
import java.util.Locale

/** The current legal versions from `GET /legal/versions`; sign-up and the accept screen send these back (API doc 26). */
sealed interface LegalLoad {
    data object Loading : LegalLoad

    data class Failed(val error: ErrorText) : LegalLoad

    data class Ready(val versions: LegalVersions) : LegalLoad
}

internal suspend fun loadLegal(backend: AuthBackend): LegalLoad = try {
    LegalLoad.Ready(backend.legalVersions())
} catch (e: ApiException) {
    LegalLoad.Failed(ErrorText.Plain(R.string.legal_load_error))
}

/** The web page for a legal text in the person's language (Turkish unless the app is in English). Only https is opened. */
fun legalUrl(text: LegalText, locale: Locale): String? {
    val url = if (locale.language == "en") text.urlEn ?: text.urlTr else text.urlTr ?: text.urlEn
    return url?.takeIf { it.startsWith("https://") }
}
