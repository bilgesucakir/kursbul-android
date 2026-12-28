package com.kursbul.core.model

import com.kursbul.core.account.Named
import kotlinx.serialization.Serializable

/** `PUT /accounts/{id}/password` (API doc 13). 204; the API then ends every session, this one too. Never logged. */
@Serializable
public data class ChangePasswordRequest(val currentPassword: String, val newPassword: String) {
    override fun toString(): String = "ChangePasswordRequest()"
}

/**
 * `POST /accounts/{id}/email-change` (doc 13 "Settings"): the new address and the proof, [currentPassword] for an account with a password,
 * [code] (mailed to the CURRENT address first) for one without. Never logged.
 */
@Serializable
public data class EmailChangeRequest(val newEmail: String, val currentPassword: String? = null, val code: String? = null) {
    override fun toString(): String = "EmailChangeRequest()"
}

/** A body that is only a 6-digit code (`POST .../email-change/confirm`). Never logged. */
@Serializable
public data class CodeRequest(val code: String) {
    override fun toString(): String = "CodeRequest()"
}

/** One switch of `GET/PUT /accounts/{id}/notification-preferences` (API doc 20): a notification type on a channel (`EMAIL`, `PUSH`). */
@Serializable
public data class NotificationPreference(val type: String, val channel: String, val enabled: Boolean)

/** The body and the answer of the preferences calls. A PUT changes only the switches it lists. */
@Serializable
public data class NotificationPreferences(val preferences: List<NotificationPreference> = emptyList())

/** One followed branch (API doc 17 "Branch interests"); USER accounts only. */
@Serializable
public data class BranchInterest(
    val id: Int,
    val slug: String = "",
    override val nameTr: String = "",
    override val nameEn: String = "",
    val type: CourseType = CourseType.UNKNOWN,
) : Named

/** `PUT /accounts/{id}/branch-interests`: the whole set (an empty list clears it; at most 20, no sub-branches). */
@Serializable
public data class BranchInterestsRequest(val branchIds: List<Int>)

/** The notification types the app shows a switch for (API doc 20 names; the web `NotificationType`). */
public object NotificationTypes {
    public const val APPLICATION_STATUS: String = "APPLICATION_STATUS"
    public const val TRYOUT_INVITE: String = "TRYOUT_INVITE"
    public const val NEW_MESSAGE: String = "NEW_MESSAGE"
    public const val DUES_REMINDER: String = "DUES_REMINDER"
    public const val NEW_APPLICATION: String = "NEW_APPLICATION"

    /** New courses in the chosen interests, once a week; only on the phone, off until it is switched on. */
    public const val NEW_COURSE_MATCH: String = "NEW_COURSE_MATCH"
    public const val EMAIL: String = "EMAIL"
    public const val PUSH: String = "PUSH"
}

/** The answer to a phone permission, as the phone reports it now (`PUT .../app-permissions/{platform}/{permission}`, API doc 17). */
@Serializable
public enum class AppPermissionStatus { GRANTED, DENIED }

/** Body of `PUT /accounts/{accountId}/app-permissions/android/location`. */
@Serializable
public data class AppPermissionRequest(val status: AppPermissionStatus)
