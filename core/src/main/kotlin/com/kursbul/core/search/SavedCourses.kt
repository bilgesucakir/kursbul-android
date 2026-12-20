package com.kursbul.core.search

import com.kursbul.core.api.ApiException
import com.kursbul.core.api.UserActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The ids of the courses the signed-in person saved, for the hearts on rows and the course page (the web `saved.ts`): read once per account,
 * then kept up to date after each save or removal. Memory only. Ids of another account are never used: a new account empties the list.
 * The API's [ApiException] of a save goes to the caller, who shows it in words.
 */
public class SavedCourses(private val actions: UserActions) {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    public val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    private var owner: String? = null
    private var loaded = false

    private fun adopt(accountId: String) {
        if (owner != accountId) {
            owner = accountId
            loaded = false
            _ids.value = emptySet()
        }
    }

    /** Loads the ids once. A failed read is not fatal (hearts show as not saved) and is tried again by the next page. */
    public suspend fun ensureLoaded(accountId: String) {
        adopt(accountId)
        if (loaded) return
        try {
            val list = actions.savedIds(accountId)
            if (owner == accountId) {
                _ids.value = list.toSet()
                loaded = true
            }
        } catch (e: ApiException) {
            // not fatal
        }
    }

    /** Saves ([saved] true) or removes a course; the id list follows only when the API said yes. */
    public suspend fun set(accountId: String, courseId: String, saved: Boolean) {
        if (saved) actions.save(accountId, courseId) else actions.unsave(accountId, courseId)
        adopt(accountId)
        _ids.value = if (saved) _ids.value + courseId else _ids.value - courseId
    }

    /** Sign-out: forget everything. */
    public fun clear() {
        owner = null
        loaded = false
        _ids.value = emptySet()
    }
}
