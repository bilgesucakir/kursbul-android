package com.kursbul.app

import android.content.Context
import com.kursbul.app.data.ApiAuthBackend
import com.kursbul.app.data.AuthBackend
import com.kursbul.app.platform.LocationPermissionSync
import com.kursbul.app.platform.AppearanceStore
import com.kursbul.app.platform.KeystoreTokenStore
import com.kursbul.app.session.AppleReturnInbox
import com.kursbul.app.session.PendingSocialSignup
import com.kursbul.app.feature.profile.ApiProfileBackend
import com.kursbul.app.feature.profile.ProfileBackend
import com.kursbul.app.session.SessionManager
import com.kursbul.core.api.AccountApi
import com.kursbul.core.api.ApiClient
import com.kursbul.core.api.ApplicationApi
import com.kursbul.core.api.Applications
import com.kursbul.core.api.Chat
import com.kursbul.core.api.ChatApi
import com.kursbul.core.api.LegalApi
import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.api.ReferenceApi
import com.kursbul.core.api.ReferenceCatalog
import com.kursbul.core.api.UserActions
import com.kursbul.core.api.UserActionsApi
import com.kursbul.core.api.SearchApi
import com.kursbul.core.auth.AuthApi
import com.kursbul.core.auth.AuthSession
import com.kursbul.core.auth.DeviceLabel
import com.kursbul.core.auth.TokenStore
import com.kursbul.core.search.SavedCourses
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.HttpUrl

/**
 * The few long-lived objects the app shares, created once in [KursbulApp]. No dependency-injection library:
 * a ViewModel factory (or a screen) asks the container for what it needs.
 */
class AppContainer(context: Context, baseUrl: HttpUrl, deviceModel: String?) {
    private val http = ApiClient.defaultHttpClient()

    /** No session: sign-in, refresh, logout and public reads. */
    private val publicApi = ApiClient(baseUrl, http)

    val authApi = AuthApi(publicApi)
    val legalApi = LegalApi(publicApi)

    /** The public search, course and kurum reads (no sign-in needed). */
    val catalog: PublicCatalog = SearchApi(publicApi)

    /** The refresh token, encrypted with a Keystore key (cleared on sign-out, never backed up). */
    val tokenStore: TokenStore = KeystoreTokenStore(context.applicationContext)

    /** Görünüm: theme and language, kept on the device and read before the first frame. */
    val appearance = AppearanceStore(context, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    /** The refresh label is "Android app (<device model>)", never the name the user gave the phone. */
    private val deviceLabel = DeviceLabel.forModel(deviceModel)
    val session = AuthSession(authApi, tokenStore, deviceLabel)

    /** Every call that needs a signed-in person: adds the bearer token, refreshes once on 401. */
    val api = ApiClient(baseUrl, http, auth = session)
    val accountApi = AccountApi(api)

    /** The Profil pages: change the profile, the sessions, delete the account. */
    val profileBackend: ProfileBackend = ApiProfileBackend(accountApi)

    /** Cities, districts and branches for the filters (public, kept after the first read). */
    val reference: ReferenceCatalog = ReferenceApi(publicApi)

    /** Save, report and the tracking beacons. */
    val userActions: UserActions = UserActionsApi(api)

    /** Başvur and Başvurularım: send, list, read, withdraw (API doc 19). */
    val applications: Applications = ApplicationApi(api)

    /** Mesajlar: conversations, messages, block (API doc 21). */
    val chat: Chat = ChatApi(api)

    /** The kurum's side of the same threads (Kurum › Mesajlar). */
    val providerChat: Chat = ChatApi(api, root = "providers")

    /** Kurslarım and the kurs alanı (docs 20 and 21). */
    val myCourses: com.kursbul.core.api.MyCourses = com.kursbul.core.api.MyCoursesApi(api)

    /** Bildirimler: the inbox of the signed-in account. */
    val notifications: com.kursbul.core.api.Notifications = com.kursbul.core.api.NotificationsApi(api)

    /** The number on the bell: one for the app (web useUnreadNotifications). */
    val unreadNotifications = com.kursbul.app.feature.notifications.UnreadNotifications(notifications)

    /** The ids of the saved courses, for the hearts. */
    val saved = SavedCourses(userActions)

    /** The same calls as [authApi], but sent with the bearer token (email verification needs a signed-in person). */
    private val signedInAuthApi = AuthApi(api)

    val backend: AuthBackend = ApiAuthBackend(authApi, signedInAuthApi, session, accountApi, legalApi, deviceLabel)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** This phone as a push target of the signed-in account (API doc 35). */
    val push = com.kursbul.app.push.PushRegistration(context, com.kursbul.core.api.DeviceApi(api), appScope)

    /** The push the person tapped, until the signed-in shell opens its page. */
    val pushTaps = com.kursbul.app.push.PushTaps()

    /** The kurum side: the kurum of the signed-in manager and its plan (read at every kurum sign-in, cleared at sign-out). */
    val providers: com.kursbul.core.api.Providers = com.kursbul.core.api.ProviderApi(api)

    /** İstatistikler (API doc 22). */
    val stats: com.kursbul.core.api.Stats = com.kursbul.core.api.StatsApi(api)
    val providerApplications: com.kursbul.core.api.ProviderApplications = com.kursbul.core.api.ProviderApplicationApi(api)
    val spaceStaff: com.kursbul.core.api.SpaceStaff = com.kursbul.core.api.SpaceStaffApi(api)
    val courseMembers: com.kursbul.core.api.CourseMembers = com.kursbul.core.api.CourseMembersApi(api)
    val providerAdmin: com.kursbul.core.api.ProviderAdmin = com.kursbul.core.api.ProviderAdminApi(api)
    val locationAdmin: com.kursbul.core.api.LocationAdmin = com.kursbul.core.api.LocationAdminApi(api)
    val teamAdmin: com.kursbul.core.api.TeamAdmin = com.kursbul.core.api.TeamAdminApi(api)
    val studentAdmin: com.kursbul.core.api.StudentAdmin = com.kursbul.core.api.StudentAdminApi(api)
    val duesOverview: com.kursbul.core.api.DuesOverview = com.kursbul.core.api.DuesOverviewApi(api)
    val excel: com.kursbul.core.api.ExcelFiles = com.kursbul.core.api.ExcelApi(api)
    val equipmentAdmin: com.kursbul.core.api.EquipmentAdmin = com.kursbul.core.api.EquipmentAdminApi(api)
    val attendance: com.kursbul.core.api.Attendance = com.kursbul.core.api.AttendanceApi(api)
    val duesStaff: com.kursbul.core.api.DuesStaff = com.kursbul.core.api.DuesStaffApi(api)
    val panel = com.kursbul.app.feature.panel.PanelStore(providers, appScope)

    /** Google Play purchases of the membership (API doc 27). It connects only when it is first used. */
    val billing: com.kursbul.app.platform.billing.Billing = com.kursbul.app.platform.billing.PlayBilling(context)
    val purchaseSync = com.kursbul.app.feature.panel.membership.PurchaseSync(billing, providers)

    /** Who is signed in and which screen comes first (see [SessionManager]). Before a sign-out the phone stops getting pushes. */
    val sessionManager = SessionManager(backend, appScope, beforeSignOut = { push.signingOut(it) })

    init {
        // Every signed-in state registers this phone for push; leaving it (also a session that ended by itself) forgets the token.
        appScope.launch {
            sessionManager.state.collect { s ->
                when (s) {
                    is com.kursbul.app.session.AppState.Ready -> {
                        push.signedIn(s.account.id)
                        if (s.account.accountType == com.kursbul.core.model.AccountType.PROVIDER_MANAGER) panel.load(s.account.id) else panel.reset()
                    }
                    is com.kursbul.app.session.AppState.SignedOut -> {
                        push.signedOut()
                        panel.reset()
                    }
                    else -> Unit
                }
            }
        }
    }

    /**
     * A push that arrived while the app is in front: no system notification (owner 2026-12-23), the bell number is read again
     * so it shows at once. Any thread or list on screen loads its new lines itself.
     */
    fun pushInFront() {
        val ready = sessionManager.state.value as? com.kursbul.app.session.AppState.Ready ?: return
        appScope.launch { unreadNotifications.refresh(ready.account.id) } // a failed read keeps the old number
    }

    /** The location permission: asked once after sign-in, its answer recorded at the API (doc 17 "App permissions"). */
    val locationPermission = LocationPermissionSync(context, accountApi, appScope)

    /** The Apple sign-in address that came back through the App Link, until the sign-in screen takes it. */
    val appleReturns = AppleReturnInbox()

    /** The social sign-up data between "Google/Apple said SIGNUP_REQUIRED" and the form. Memory only. */
    val pendingSignup = PendingSocialSignup()
}
