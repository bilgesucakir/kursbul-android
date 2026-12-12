package com.kursbul.core.api

import com.kursbul.core.model.AcceptLegalRequest
import com.kursbul.core.model.Account
import com.kursbul.core.model.LegalVersions

/** Account calls (API docs 17 and 26). The account id always travels in the path; there is no `/me`. */
public class AccountApi(private val api: ApiClient) {
    /** Allowed for an account whose email is not verified yet. */
    public suspend fun get(accountId: String): Account = api.get(listOf("accounts", accountId))

    /** `POST /accounts/{accountId}/consents`: accepts the current terms and privacy notice (204). */
    public suspend fun acceptLegal(accountId: String, termsVersion: String, privacyVersion: String) {
        api.postNoContent(listOf("accounts", accountId, "consents"), AcceptLegalRequest(termsVersion, privacyVersion))
    }
}

/** Public legal calls (API doc 26). */
public class LegalApi(private val api: ApiClient) {
    public suspend fun versions(): LegalVersions = api.get(listOf("legal", "versions"), authenticated = false)
}
