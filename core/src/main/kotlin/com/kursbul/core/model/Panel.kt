package com.kursbul.core.model

import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * The kurum a manager works on (web `ProviderSummary`, `GET /accounts/{id}/provider`): one per account today.
 * [myRole] is OWNER or STAFF.
 */
@Serializable
public data class ProviderSummary(
    val id: String,
    val name: String = "",
    val myRole: String? = null,
    val logo: ImageRef? = null,
    /** Which course places it may use (course form, doc 16). */
    val providerType: ProviderType = ProviderType.UNKNOWN,
)

/** One line of the plan (API doc 27): a feature switch, or a limit with what is used of it. */
@Serializable
public data class Entitlement(
    val key: String,
    val enabled: Boolean = false,
    val limit: Int? = null,
    val used: Int? = null,
)

/** `GET /providers/{id}/membership` (API doc 27, web `Membership`). [state] is ACTIVE, GRACE or NONE; [planCode] STARTER or PRO. */
@Serializable
public data class Membership(
    val state: String = "NONE",
    val planCode: String? = null,
    val freeTrial: Boolean = false,
    @Serializable(with = InstantSerializer::class) val expiresAt: Instant? = null,
    val source: String? = null,
    val autoRenew: Boolean? = null,
    val purchasedByYou: Boolean = false,
    val entitlements: List<Entitlement> = emptyList(),
    val enforce: Boolean = false,
    val purchaseHint: String? = null,
)

/** The fields of a kurum course list row the panel uses (web `CourseSummary`). [status] DRAFT, PUBLISHED, CLOSED or ARCHIVED. */
@Serializable
public data class PanelCourse(
    val id: String,
    val name: String = "",
    val status: String = "",
    val type: String = "",
    val acceptingApplications: Boolean = false,
    val newApplicationCount: Int = 0,
    val pendingJoinCount: Int = 0,
    val version: Int = 0,
    val lessonFormat: String = "",
    val branch: NamedRef? = null,
    val customBranchName: String? = null,
    /** Kursbul stopped this course; [adminHoldNote] is the admin short reason. */
    val onAdminHold: Boolean = false,
    val adminHoldNote: String? = null,
    /** The price, as the Aidat page lists the paid courses. */
    val free: Boolean = false,
    val priceAmount: Double? = null,
    val currency: String? = null,
    val billingPeriod: BillingPeriod? = null,
    val discountedPriceAmount: Double? = null,
    val hasActiveDiscount: Boolean = false,
    @Serializable(with = InstantSerializer::class) val updatedAt: Instant? = null,
)

/** The fields of a kurum location the panel uses (web `ProviderLocation`). */
@Serializable
public data class PanelLocation(
    val id: String,
    val label: String? = null,
    val addressLine: String? = null,
    val districtName: String = "",
    val cityName: String = "",
    val hasCoordinates: Boolean = false,
    val primary: Boolean = false,
)

/** A kurum conversation row, as far as Genel bakış reads it (the unread count). */
@Serializable
public data class PanelConversation(val id: String, val unreadCount: Int = 0)

/** A kurum application row, as far as the counts need it. */
@Serializable
public data class PanelApplicationRow(val id: String, val status: String = "")
