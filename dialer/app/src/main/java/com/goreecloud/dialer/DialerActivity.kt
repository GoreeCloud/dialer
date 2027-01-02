package com.goreecloud.dialer

import android.Manifest
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.TelephonyManager
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.view.WindowCompat
import com.goreecloud.ui.material3.GoreeScreenshotMode

/**
 * Native Android UI with a persistent floating bottom dock.
 * Optional Radicale reads use the HTTPS server the person enters; no contact uploads.
 */
class DialerActivity : ComponentActivity() {
    private lateinit var root: LinearLayout
    private var screen = "keypad"
    private var settingsSection = ""
    /** Where Back leads from Settings and from a person. */
    private var settingsReturn = "keypad"
    private var personReturn = "contacts"
    private var phoneRoleDeclined = false
    private var radicaleReturnScreen = "settings"
    private val mainUi = MainUi()
    private var mainHost: ComposeView? = null
    /** The keypad's text. Kept in the screen's own state so that the cursor stays where it is. */
    private var enteredNumber: String
        get() = mainUi.draft.text
        set(value) { if (value != mainUi.draft.text) mainUi.draft = TextFieldValue(value, TextRange(value.length)) }
    private var contactFilter = ""
    /** The speed dial key somebody is being chosen for. */
    private var pickingSlot: Int? = null
    private var recentsSearching = false
    private var quietPending = false
    private var permissionAskedAt = 0L
    /** The person on the person page. Kept in memory only, never in saved state. */
    private var selectedPerson: Entry? = null
    private var personNumbers: List<String> = emptyList()
    /** The last few large photos, for the top of Calls and for a person. In memory only. */
    private val largePhotos = object : LinkedHashMap<String, LargePhoto>(4, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LargePhoto>): Boolean = size > 3
    }
    private val favorites by lazy { FavoritesStore(applicationContext) }
    private val screening by lazy { LocalScreeningStore(applicationContext) }
    private val speedDial by lazy { SpeedDialStore(applicationContext) }
    private var recentSearch = ""
    private var recentFilter = "All"
    private var openDtmfOnNextRender = false
    private val callLook by lazy { CallLook(applicationContext) }
    private val firstUse by lazy { FirstUse(applicationContext) }
    private val screenshots get() = (application as DialerApp).screenshots
    /** The open step of the setup guide, or null when it is done or was not needed. */
    private var setup: SetupStep? = null
    /** One call screen for the life of a call; new call states only change what it shows. */
    private val callUi = CallUi()
    private var callHost: ComposeView? = null
    private var callUiToken: String? = null
    private var fullBleed = false
    /** The call screen is open for a call that does not exist, so that somebody can see how it looks. */
    private var trying = false
    private var missedSeen = false
    private val toneHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingToneStop: Runnable? = null
    private var dialedAt = 0L
    // Android providers may be slow. Never run Contacts/CallLog queries during a
    // frame. A single bounded worker serializes access and generations discard
    // callbacks from permission changes, Activity recreation, or stale reads.
    private val providerExecutor = BoundedProviderWorker()
    /** Photos have their own worker, so a large one never holds up the lists. */
    private val photoWorker = BoundedProviderWorker()
    private var contacts: List<Contact>? = null
    /** Shown while a fresh read runs, so the lists do not blink. Dropped with the permission. */
    private var staleContacts: List<Contact>? = null
    private var staleRecents: List<Recent>? = null
    private var shownPeople: Map<String, Entry> = emptyMap()
    private var shownCalls: Map<String, List<Recent>> = emptyMap()
    private var entriesFrom: List<Any?> = emptyList()
    private var entriesReady: List<Entry> = emptyList()
    private val remoteWorker = BoundedProviderWorker()
    private var remoteClient: RadicaleDirectory? = null
    private val remoteVault by lazy { RadicaleVault(applicationContext) }
    private var remoteLease = 0L
    private var rememberedLogin: Pair<String, String>? = null
    private var legacyOfflineDirectory = false
    private var pendingLegacyClient: RadicaleDirectory? = null
    private var remoteGeneration = 0L
    private var remoteLoading = false
    private val syncPrefs by lazy { getSharedPreferences("radicale_sync", MODE_PRIVATE) }
    private val syncHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var resumedForSync = false
    private var nextRadicaleRefresh = 0L
    private var lastRadicaleSuccess = 0L
    private val syncTick = object : Runnable {
        override fun run() {
            if (!resumedForSync || isFinishing || isDestroyed) return
            val now = android.os.SystemClock.elapsedRealtime()
            val unlocked = getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == false
            if (RadicaleRefreshPolicy.due(syncPrefs.getBoolean("enabled", false), rememberedLogin != null,
                    hasWindowFocus(), screen == "contacts", unlocked, CallSession.foreground() != null,
                    remoteLoading, now, nextRadicaleRefresh)) {
                // Do not tear down an active search editor or popup.
                if (currentFocus !is EditText) refreshRadicale(automatic = true)
            }
            if (resumedForSync) syncHandler.postDelayed(this, RadicaleRefreshPolicy.TICK_MS)
        }
    }
    private var remoteStatus = "Not connected"
    private var contactBookFilter: String? = null
    private var syncBooks: Set<String>? = null
    private var discoveredBooks: List<RadicaleBook> = emptyList()
    private var remoteContacts: List<Contact> = emptyList()
    private var combinedNameIndex: Map<String, String> = emptyMap()
    private var combinedPhotoIndex: Map<String, android.graphics.Bitmap> = emptyMap()
    private var sharpPhotoIndex: Map<String, EmbeddedContactPhoto> = emptyMap()
    private val country by lazy { CallerFaces.country(applicationContext) }
    private var callerNameIndex: Map<String, String> = emptyMap()
    private var contactsLoading = false
    private var contactsFailed = false
    private var contactsCancellation: CancellationSignal? = null
    private val contactsGeneration = RequestGeneration()
    private var recentCalls: List<Recent>? = null
    private var recentsLoading = false
    private var recentsFailed = false
    private var recentsCancellation: CancellationSignal? = null
    private val recentsGeneration = RequestGeneration()
    private val refreshCalls: () -> Unit = {
        runOnUiThread {
            if (screen == "call" && CallSession.foreground() == null) screen = "keypad"
            render()
        }
    }

    private data class Contact(val name: String, val number: String, val id: Long,
        val remote: RadicaleCard? = null, val photo: android.graphics.Bitmap? = null,
        /** The photo as the address book stores it. Decoded only for a live call. */
        val source: EmbeddedContactPhoto? = null,
        /** Home, Mobile and so on, in the words of this phone. */
        val label: String = "")
    /** One person, from the phone, the family book or both. */
    private class Entry(val name: String, val numbers: List<String>, val localId: Long?, val remote: RadicaleCard?,
        val photo: android.graphics.Bitmap?, val favorite: Boolean) {
        val image: ImageBitmap? by lazy { photo?.asImageBitmap() }
    }
    private class LargePhoto(val image: ImageBitmap?, val ground: Long)
    private data class Recent(val number: String, val type: Int, val whenMs: Long,
        val seconds: Long, val presentation: Int) {
        fun visibleNumber(): String =
            if (presentation == CallLog.Calls.PRESENTATION_ALLOWED) number else ""
    }

    /** Always light or always dark, when that was chosen under Look. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val night = when (CallLook(base).theme) {
            AppTheme.Phone -> return
            AppTheme.Light -> android.content.res.Configuration.UI_MODE_NIGHT_NO
            AppTheme.Dark -> android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        applyOverrideConfiguration(android.content.res.Configuration().apply { uiMode = night })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            // Only Activity-owned UI state is restored. Provider contents and
            // Telecom call objects are never serialized or persisted here.
            screen = savedInstanceState.getString(STATE_SCREEN, "keypad")
                .takeIf { it in listOf("keypad", "recents", "contacts", "settings", "call") }
                ?: "keypad"
            settingsReturn = savedInstanceState.getString("settings_return", "keypad").takeIf { it in TABS } ?: "keypad"
            settingsSection = savedInstanceState.getString("settings_section", "").takeIf { it in SETTINGS_PAGES } ?: ""
            radicaleReturnScreen = savedInstanceState.getString("radicale_return", "settings").takeIf { it == "contacts" } ?: "settings"
            enteredNumber = savedInstanceState.getString(STATE_DRAFT, "")
            recentSearch = savedInstanceState.getString(STATE_RECENT_SEARCH, "")
            recentFilter = savedInstanceState.getString(STATE_RECENT_FILTER, "All")
            contactFilter = savedInstanceState.getString(STATE_CONTACT_SEARCH, "")
            recentsSearching = recentSearch.isNotEmpty()
            if (screen == "call" && CallSession.foreground() == null) screen = "keypad"
            setup = savedInstanceState.getString("setup_step")?.let { saved -> SetupStep.entries.firstOrNull { it.name == saved } }
            mainUi.tip = savedInstanceState.getInt("tip", 0)
            // Incoming Telecom intents still take precedence over a saved tab.
            if (intent?.getBooleanExtra(EXTRA_CALL_SCREEN, false) == true) readIntent(intent)
        } else {
            readIntent(intent)
            // Android starts an app with this action when its icon was tapped.
            val opened = intent?.action == Intent.ACTION_MAIN || intent?.action == null
            if (SetupPlan.wanted(firstUse.setupDone, !opened || screen == "call", isDefaultPhone(), allowed(Manifest.permission.READ_CONTACTS))) setup = SetupStep.Hello
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.canvas))
            setOnApplyWindowInsetsListener { view, insets ->
                val top: Int
                val bottom: Int
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                        WindowInsets.Type.ime())
                    top = bars.top
                    bottom = bars.bottom
                } else {
                    @Suppress("DEPRECATION")
                    top = insets.systemWindowInsetTop
                    @Suppress("DEPRECATION")
                    bottom = insets.systemWindowInsetBottom
                }
                // A call draws behind the system bars and keeps its own distance from them.
                // The main screens draw behind the navigation at the bottom, but stay above the keyboard.
                val behind = mainHost?.parent === view && bottom < dp(120)
                // Pictures at the top of the main screens go behind the clock.
                val main = mainHost?.parent === view
                mainUi.below = if (behind) bottom else 0
                mainUi.above = if (main) top else 0
                if (fullBleed) view.setPadding(0, 0, 0, 0) else view.setPadding(0, if (main) 0 else top, 0, if (behind) 0 else bottom)
                insets
            }
        }
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (trying) {
                    endTrial()
                } else if (screen == "call" && callUi.soundOpen) {
                    callUi.soundOpen = false
                } else if (screen == "call" && callUi.keypad) {
                    callUi.keypad = false; callUi.typed = ""
                } else if (screen == "call" && CallSession.foreground()?.state.let { it != null && it != Call.STATE_RINGING }) {
                    // The call goes on; the keypad offers the way back to it.
                    screen = "keypad"; render()
                } else if (setup != null && screen in MAIN_SCREENS) {
                    val before = setupSteps().let { steps -> steps.getOrNull(steps.indexOf(setup) - 1) }
                    if (before != null) { setup = before; render() } else leaveApp()
                } else if (mainUi.tip > 0 && screen == "keypad") {
                    endTips()
                } else if (screen == "person") {
                    leavePerson()
                } else if (screen == "contacts" && pickingSlot != null) {
                    leavePicking()
                } else if (screen == "recents" && recentsSearching) {
                    recentsSearching = false; recentSearch = ""; render()
                } else if (screen == "settings" && settingsSection == "radicale") {
                    leaveRadicaleSettings()
                } else if (screen == "settings" && settingsSection.isNotEmpty()) {
                    // The answers belong to Help and support, every other page to the list of settings.
                    settingsSection = if (settingsSection == "questions") "help" else ""
                    render()
                } else if (screen == "settings") {
                    screen = settingsReturn; render()
                } else leaveApp()
            }
            private fun leaveApp() {
                isEnabled = false
                try { onBackPressedDispatcher.onBackPressed() } finally { isEnabled = true }
            }
        })
        render()
        restoreRadicale()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Android-managed Activity state only; not SharedPreferences, backup,
        // analytics or network. Restore partial keypad edits across rotation.
        outState.putString(STATE_SCREEN, if (screen == "person") personReturn else screen)
        outState.putString("settings_return", settingsReturn)
        outState.putString("settings_section", settingsSection)
        outState.putString("setup_step", setup?.name)
        outState.putInt("tip", mainUi.tip)
        outState.putString("radicale_return", radicaleReturnScreen)
        outState.putString(STATE_DRAFT, enteredNumber)
        outState.putString(STATE_RECENT_SEARCH, recentSearch)
        outState.putString(STATE_RECENT_FILTER, recentFilter)
        outState.putString(STATE_CONTACT_SEARCH, contactFilter)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(newIntent: Intent) {
        super.onNewIntent(newIntent)
        setIntent(newIntent)
        readIntent(newIntent)
        render()
    }

    private fun readIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_CALL_SCREEN, false) == true && CallSession.foreground() != null) {
            screen = "call"
            openDtmfOnNextRender = intent.getBooleanExtra(EXTRA_DTMF, false)
        } else if (intent?.getStringExtra(EXTRA_TAB) in TABS) {
            // A widget opens a page. It names one of the three, and nothing else is taken from it.
            screen = intent?.getStringExtra(EXTRA_TAB) ?: "keypad"
            settingsSection = ""
        } else {
            // ACTION_DIAL is exported; a caller can supply URI fragments,
            // controls, or an overlong input. Never put unvalidated external
            // data into the keypad, Activity state, or contact matching.
            val externalNumber = ExternalDialIntentPolicy.normalizedNumber(
                intent?.action, intent?.data?.scheme, intent?.data?.schemeSpecificPart,
            )
            if (externalNumber != null) {
                // Somebody who wants to dial a number does not have to finish the guide first.
                setup = null
                mainUi.tip = 0
                enteredNumber = externalNumber
                screen = "keypad"
            }
        }
    }

    override fun onStart() {
        super.onStart()
        CallSession.observe(refreshCalls)
        // Opening Dialer while the phone rings means wanting that call, not the last page.
        if (CallSession.foreground()?.state == Call.STATE_RINGING) screen = "call"
        render()
    }

    override fun onStop() {
        CallSession.stopObserving(refreshCalls)
        stopTone()
        callUi.closeAll()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        invalidateProviderCaches()
        if (::root.isInitialized) render()
        resumedForSync = true
        CallSession.onScreen = screen == "call" && callHost?.parent === root && callUiToken != null
        syncHandler.removeCallbacks(syncTick)
        syncHandler.postDelayed(syncTick, 5000L)
        if (screen == "recents" && setup == null) { missedSeen = true; MissedNotice.seen(this) }
    }

    override fun onPause() {
        resumedForSync = false
        missedSeen = false
        CallSession.onScreen = false
        syncHandler.removeCallbacks(syncTick)
        updateWidgets()
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        // An answer faster than anyone can tap means that Android did not ask any more.
        if (results.any { it != PackageManager.PERMISSION_GRANTED } &&
            android.os.SystemClock.elapsedRealtime() - permissionAskedAt < 400L) {
            AlertDialog.Builder(this).setTitle("Android did not ask")
                .setMessage("It no longer shows this question for Dialer. You can allow it in the app info, under Permissions.")
                .setPositiveButton("Open app info") { _, _ -> openAppInfo() }.setNegativeButton("Not now", null).show()
        }
        invalidateProviderCaches()
        render()
    }

    override fun onDestroy() {
        // Invalidate callbacks before stopping work; never post into a dead UI.
        invalidateProviderCaches()
        resumedForSync = false
        mainHost = null
        syncHandler.removeCallbacks(syncTick)
        remoteGeneration++
        remoteClient?.close()
        remoteClient = null
        rememberedLogin = null
        remoteContacts = emptyList()
        combinedPhotoIndex = emptyMap()
        sharpPhotoIndex = emptyMap()
        combinedNameIndex = emptyMap()
        pendingLegacyClient?.close()
        pendingLegacyClient = null
        RadicaleVault.invalidate(remoteLease)
        stopTone()
        callHost = null
        remoteWorker.shutdownNow()
        providerExecutor.shutdownNow()
        photoWorker.shutdownNow()
        super.onDestroy()
    }

    private fun invalidateProviderCaches() {
        contactsCancellation?.cancel()
        recentsCancellation?.cancel()
        contactsCancellation = null
        recentsCancellation = null
        contactsGeneration.invalidate()
        recentsGeneration.invalidate()
        staleContacts = if (allowed(Manifest.permission.READ_CONTACTS)) contacts ?: staleContacts else null
        staleRecents = if (allowed(Manifest.permission.READ_CALL_LOG)) recentCalls ?: staleRecents else null
        contacts = null
        largePhotos.clear()
        callerNameIndex = emptyMap()
        rebuildContactIndex()
        recentCalls = null
        contactsLoading = false
        recentsLoading = false
        contactsFailed = false
        recentsFailed = false
    }

    /** Retry only the failed provider; invalidate any queued or stale result. */
    private fun retryContactsRead() {
        contactsCancellation?.cancel()
        contactsCancellation = null
        contactsGeneration.invalidate()
        contacts = null
        callerNameIndex = emptyMap()
        rebuildContactIndex()
        contactsLoading = false
        contactsFailed = false
        render()
    }

    private fun retryRecentsRead() {
        recentsCancellation?.cancel()
        recentsCancellation = null
        recentsGeneration.invalidate()
        recentCalls = null
        recentsLoading = false
        recentsFailed = false
        render()
    }

    private fun render() {
        if (!::root.isInitialized) return
        // Only ringing calls are eligible to appear above the lock screen.
        val showIncoming = screen == "call" && CallSession.foreground()?.state == Call.STATE_RINGING
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(showIncoming)
            setTurnScreenOn(showIncoming)
        } else {
            val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            if (showIncoming) window.addFlags(flags) else window.clearFlags(flags)
        }
        if (screen != "person") selectedPerson = null
        else {
            // The lists may have been read again: show the same person as they are now, or go back.
            selectedPerson = selectedPerson?.let(::current)
            if (selectedPerson == null) screen = personReturn
        }
        val live = CallSession.foreground()
        if (live != null || screen != "call") trying = false
        if (screen == "call" && live != null && live.state != Call.STATE_SELECT_PHONE_ACCOUNT) {
            showCallScreen(live)
            CallSession.onScreen = resumedForSync
            return
        }
        CallSession.onScreen = false
        if (trying) {
            callUiToken = null
            callUi.view = CallView(CallPhase.Ringing, "Test call", "Nobody is calling", PersonTint.Sea, "T", fullPhoto = callLook.fullPhoto, answerByTap = callLook.answerByTap, canMessage = true)
            hostCallScreen()
            return
        }
        leaveCallScreen()
        if (screen != "contacts") pickingSlot = null
        if (screen in MAIN_SCREENS) { showMain(); return }
        mainHost = null
        root.removeAllViews()
        root.requestApplyInsets()
        val largeText = resources.configuration.fontScale >= 1.3f
        val header = column(0).apply { setPadding(dp(20), dp(8), dp(20), dp(10)) }
        header.addView(label("Phone call", if (largeText) 26f else 30f, R.color.text_main, true))
        root.addView(header)

        val scroller = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
        }
        val body = column(20).apply {
            setPadding(dp(16), dp(2), dp(16), dp(12))
        }
        scroller.addView(body)
        root.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))
        renderCall(body)
        spaceChildren(body, 10)
        body.addView(action("Back to keypad", R.color.surface_tonal, R.color.text_main) {
            screen = "keypad"; render()
        }.apply { topMargin(12) })
    }

    /** Only for the moments without a live call on screen: just dialed, or Android asks for a SIM. */
    private fun renderCall(body: LinearLayout) {
        val call = CallSession.foreground()
        if (call != null && call.state == Call.STATE_SELECT_PHONE_ACCOUNT) {
            renderTelecomAccountSelection(call, body)
            return
        }
        val justDialed = android.os.SystemClock.elapsedRealtime() - dialedAt < 10_000L && dialedAt > 0L
        body.addView(label(if (justDialed) "Calling…" else "No call in progress", 20f, R.color.text_main, true))
        body.addView(label(if (justDialed) "Android is connecting your call." else "Return to the keypad to place a call.", 15f, R.color.text_soft))
    }

    private fun leaveCallScreen() {
        if (callHost == null && !fullBleed) return
        stopTone()
        callHost = null
        callUiToken = null
        callUi.closeAll()
        callUi.view = null
        fullBleed = false
        systemBarIcons(dark = !nightMode())
        root.requestApplyInsets()
    }

    private fun showCallScreen(call: Call) {
        val token = CallSession.token(call)
        if (callUiToken != token) {
            stopTone()
            callUi.closeAll()
            callUiToken = token
        }
        val view = callView(call, token)
        if (!view.canType && callUi.keypad) { stopTone(); callUi.keypad = false; callUi.typed = "" }
        if (openDtmfOnNextRender && call.state != Call.STATE_RINGING) {
            openDtmfOnNextRender = false
            if (view.canType) callUi.keypad = true
        }
        callUi.view = view
        hostCallScreen()
    }

    private fun endTrial() { trying = false; callUi.closeAll(); screen = "settings"; render() }

    private fun hostCallScreen() {
        if (callHost?.parent === root) return
        fullBleed = true
        mainHost = null
        root.removeAllViews()
        root.requestApplyInsets()
        val host = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                DialerTheme(!ValueAnimator.areAnimatorsEnabled()) { CallScreen(callUi, callActions) { systemBarIcons(it) } }
            }
        }
        callHost = host
        root.addView(host, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun nightMode(): Boolean = resources.configuration.uiMode and
        android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun systemBarIcons(dark: Boolean, below: Boolean = dark) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = below
        }
    }

    private fun callView(call: Call, token: String?): CallView {
        val ringing = call.state == Call.STATE_RINGING
        // Unknown keyguard state counts as locked.
        val unlocked = getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == false
        val presentation = call.details.handlePresentation
        val shared = presentation == TelecomManager.PRESENTATION_ALLOWED
        val hidden = !unlocked && !callLook.showWhenLocked
        val reveal = CallPresentation.revealIdentity(unlocked, shared, callLook.showWhenLocked)
        val number = if (reveal) call.details.handle?.schemeSpecificPart.orEmpty() else ""
        if (reveal && token != null && number.isNotBlank()) {
            CallerFaces.request(this, token, number)
            val key = callerKey(number)
            val known = key?.let { combinedNameIndex[it] }
            if (key != null && known != null) CallerFaces.offer(this, token, known, sharpPhotoIndex[key])
        }
        val face = if (reveal) CallerFaces.face(token) else null
        val person = face?.name ?: if (reveal) localCallerName(number) else null
        val written = if (number.isBlank()) "" else
            runCatching { android.telephony.PhoneNumberUtils.formatNumber(number, country?.uppercase(java.util.Locale.ROOT) ?: "") }.getOrNull() ?: number
        val network = if (reveal) CallerIdentity.presentedName(
            call.details.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED,
            call.details.callerDisplayName?.toString()) else null
        val name = when {
            hidden -> if (ringing) "Incoming call" else "Phone call"
            !shared -> when (presentation) {
                TelecomManager.PRESENTATION_RESTRICTED -> "Private caller"
                TelecomManager.PRESENTATION_PAYPHONE -> "Payphone"
                else -> "Unknown caller"
            }
            else -> person ?: network ?: written.ifBlank { "Unknown caller" }
        }
        val line = when {
            hidden -> if (ringing) "Unlock to see who it is" else ""
            person != null -> CallPresentation.from(face?.label).ifBlank { written }
            network != null -> written
            shared && number.isNotBlank() && allowed(Manifest.permission.READ_CONTACTS) -> "Not in your contacts"
            else -> ""
        }
        val service = CallSession.service
        val muted = if (Build.VERSION.SDK_INT >= 34) service?.mutedOnModernAndroid ?: false else service?.callAudioState?.isMuted ?: false
        val capabilities = call.details.callCapabilities
        val other = CallSession.all().firstOrNull { it !== call && it.state == Call.STATE_HOLDING }
        val merge = CallControlPolicy.conference(call.state, capabilities, Call.Details.CAPABILITY_MERGE_CONFERENCE)
        val swapGroup = CallControlPolicy.conference(call.state, capabilities, Call.Details.CAPABILITY_SWAP_CONFERENCE)
        val resumeOther = other != null && CallControlPolicy.resumeOther(call.state, other.state)
        val held = if (!ringing && (other != null || merge || swapGroup)) {
            val otherName = other?.let { heldName(it) }
            HeldRow(otherName ?: if (other == null) "Other call" else "Second call", PersonTint.of(otherName), otherName?.let(::initials),
                merge, resumeOther || swapGroup, other?.let(CallSession::token)?.let(CallerFaces::face)?.image)
        } else null
        return CallView(
            phase = when (call.state) {
                Call.STATE_RINGING -> CallPhase.Ringing
                Call.STATE_ACTIVE -> CallPhase.Active
                Call.STATE_HOLDING -> CallPhase.Held
                Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> CallPhase.Ending
                else -> CallPhase.Calling
            },
            name = name, line = line,
            tint = if (hidden) PersonTint.Sea else PersonTint.of(person),
            initials = person?.let(::initials), photo = face?.image, ground = face?.ground ?: 0xFF1C2628L, fullPhoto = callLook.fullPhoto,
            hidden = hidden, answerByTap = callLook.answerByTap, canMessage = shared && !call.details.handle?.schemeSpecificPart.isNullOrBlank(), connectedAt = call.details.connectTimeMillis, muted = muted,
            sound = if (service != null && currentAudioCall(service, call)) soundChoices(service) else emptyList(),
            canHold = call.state == Call.STATE_HOLDING ||
                (call.state == Call.STATE_ACTIVE && (capabilities and Call.Details.CAPABILITY_HOLD) != 0),
            canAdd = call.state == Call.STATE_ACTIVE && service?.canAddCall() == true,
            canType = CallControlPolicy.dtmf(call.state), held = held)
    }

    private fun heldName(call: Call): String? {
        if (call.details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED) return null
        val token = CallSession.token(call)
        val number = call.details.handle?.schemeSpecificPart.orEmpty()
        if (token != null && number.isNotBlank()) CallerFaces.request(this, token, number)
        return CallerFaces.face(token)?.name ?: localCallerName(number)
    }

    /** Every button checks again that it still acts on the call it was drawn for. */
    private val callActions = object : CallActions {
        private fun current(): Call? = CallSession.callForToken(callUiToken)
        override fun answer() { if (trying) return endTrial(); current()?.takeIf { it.state == Call.STATE_RINGING }?.answer(VideoProfile.STATE_AUDIO_ONLY) }
        override fun decline() { if (trying) return endTrial(); current()?.takeIf { it.state == Call.STATE_RINGING }?.reject(false, null) }
        override fun message() {
            if (trying) return endTrial()
            val call = current()?.takeIf { it.state == Call.STATE_RINGING } ?: return
            val number = call.details.takeIf { it.handlePresentation == TelecomManager.PRESENTATION_ALLOWED }?.handle?.schemeSpecificPart?.let(PhoneMatcher::cleanNumber) ?: return
            val keyguard = getSystemService(android.app.KeyguardManager::class.java)
            // The messaging app is private: on a locked phone Android asks for the lock first.
            if (keyguard?.isKeyguardLocked == true) keyguard.requestDismissKeyguard(this@DialerActivity, object : android.app.KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { openSms(number) }
            }) else openSms(number)
            call.reject(false, null)
        }
        override fun silence() {
            if (trying) return
            if (!PhoneRoleActions.silenceRinger(this@DialerActivity)) showError("Only the phone app can silence a call.")
        }
        override fun end() { current()?.takeIf { it.state != Call.STATE_DISCONNECTED }?.disconnect() }
        override fun mute() {
            val service = CallSession.service
            val call = current()
            if (service == null || call == null || !currentAudioCall(service, call)) { showError("The call changed. Try again."); return }
            try {
                val muted = if (Build.VERSION.SDK_INT >= 34) service.mutedOnModernAndroid else service.callAudioState?.isMuted
                if (muted == null) showError("Android has not said yet whether the microphone is on.")
                else { service.setMuted(!muted); CallSession.changed() }
            } catch (_: RuntimeException) { showError("Android could not change the microphone.") }
        }
        override fun hold() {
            val call = current() ?: return
            val wasHeld = callUi.view?.phase == CallPhase.Held
            runCallControl(call, callUiToken, {
                CallControlPolicy.holdOrResume(if (wasHeld) Call.STATE_HOLDING else Call.STATE_ACTIVE, call.state, call.details.callCapabilities)
            }) { if (wasHeld) call.unhold() else call.hold() }
        }
        override fun addCall() {
            if (current()?.state != Call.STATE_ACTIVE || CallSession.service?.canAddCall() != true) return
            enteredNumber = ""
            screen = "keypad"
            render()
        }
        override fun merge() {
            val call = current() ?: return
            runCallControl(call, callUiToken, {
                CallControlPolicy.conference(call.state, call.details.callCapabilities, Call.Details.CAPABILITY_MERGE_CONFERENCE)
            }) { call.mergeConference() }
        }
        override fun swap() {
            val call = current() ?: return
            val other = CallSession.all().firstOrNull { it !== call && it.state == Call.STATE_HOLDING }
            if (other != null) runCallControl(call, callUiToken, { CallControlPolicy.resumeOther(call.state, other.state) }) { other.unhold() }
            else runCallControl(call, callUiToken, {
                CallControlPolicy.conference(call.state, call.details.callCapabilities, Call.Details.CAPABILITY_SWAP_CONFERENCE)
            }) { call.swapConference() }
        }
        override fun sound(id: String) { chooseSound(id) }
        override fun tone(digit: Char) { sendTone(digit) }
    }

    private fun currentCallControl(call: Call, token: String?): Boolean =
        CallSession.callForToken(token) === call && CallSession.foreground() === call

    private fun runCallControl(call: Call, token: String?, allowed: () -> Boolean, operation: () -> Unit) {
        if (!currentCallControl(call, token) || !allowed()) {
            showError("The call or available controls changed. Try again.")
            return
        }
        try { operation() }
        catch (_: RuntimeException) { showError("Android could not complete this call action.") }
    }

    private fun currentAudioCall(service: PhoneInCallService, call: Call): Boolean =
        CallSession.service === service && CallSession.foreground() === call &&
            call.state in setOf(Call.STATE_ACTIVE, Call.STATE_HOLDING, Call.STATE_DIALING, Call.STATE_CONNECTING)

    private fun soundChoices(service: PhoneInCallService): List<SoundChoice> {
        if (Build.VERSION.SDK_INT >= 34) return modernSoundChoices(service)
        val audio = service.callAudioState ?: return emptyList()
        return listOf(
            Triple(CallAudioState.ROUTE_EARPIECE, SoundKind.Phone, "Phone" to "Held to your ear"),
            Triple(CallAudioState.ROUTE_SPEAKER, SoundKind.Speaker, "Speaker" to "Everyone near you hears it"),
            Triple(CallAudioState.ROUTE_WIRED_HEADSET, SoundKind.Wired, "Headphones" to "Wired"),
            Triple(CallAudioState.ROUTE_BLUETOOTH, SoundKind.Bluetooth, "Bluetooth" to "")
        ).filter { (route, _, _) -> (audio.supportedRouteMask and route) != 0 }
            .map { (route, kind, words) -> SoundChoice(route.toString(), words.first, words.second, kind, audio.route == route) }
    }

    @android.annotation.TargetApi(34)
    private fun modernSoundChoices(service: PhoneInCallService): List<SoundChoice> {
        val active = service.selectedEndpoint?.identifier
        return service.availableEndpoints.map { endpoint ->
            val given = endpoint.endpointName.toString().ifBlank { "Other device" }
            val (kind, title, detail) = when (endpoint.endpointType) {
                android.telecom.CallEndpoint.TYPE_EARPIECE -> Triple(SoundKind.Phone, "Phone", "Held to your ear")
                android.telecom.CallEndpoint.TYPE_SPEAKER -> Triple(SoundKind.Speaker, "Speaker", "Everyone near you hears it")
                android.telecom.CallEndpoint.TYPE_WIRED_HEADSET -> Triple(SoundKind.Wired, "Headphones", "Wired")
                android.telecom.CallEndpoint.TYPE_BLUETOOTH -> Triple(SoundKind.Bluetooth, given, "Bluetooth")
                else -> Triple(SoundKind.Other, given, "")
            }
            SoundChoice(endpoint.identifier.toString(), title, detail, kind, endpoint.identifier == active)
        }
    }

    private fun chooseSound(id: String) {
        val service = CallSession.service
        val call = CallSession.callForToken(callUiToken)
        if (service == null || call == null || !currentAudioCall(service, call)) { showError("The call changed. Try again."); return }
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val endpoint = service.availableEndpoints.firstOrNull { it.identifier.toString() == id }
                if (endpoint == null) { showError("That device is no longer available."); return }
                service.selectEndpoint(endpoint) {
                    if (!isFinishing && !isDestroyed && currentAudioCall(service, call)) showError("Android could not switch the sound.")
                }
            } else {
                val route = id.toIntOrNull() ?: return
                if (((service.callAudioState?.supportedRouteMask ?: 0) and route) == 0) { showError("That device is no longer available."); return }
                service.setAudioRoute(route)
                CallSession.changed()
            }
        } catch (_: RuntimeException) { showError("Android could not switch the sound.") }
    }

    private fun stopTone() {
        val pending = pendingToneStop ?: return
        toneHandler.removeCallbacks(pending)
        pendingToneStop = null
        CallSession.callForToken(callUiToken)?.let { call -> runCatching { call.stopDtmfTone() } }
    }

    private fun sendTone(digit: Char) {
        val call = CallSession.callForToken(callUiToken)
        if (call == null || digit !in "0123456789*#" || !currentCallControl(call, callUiToken) || !CallControlPolicy.dtmf(call.state)) {
            callUi.keypad = false
            callUi.typed = ""
            return
        }
        stopTone()
        try {
            call.playDtmfTone(digit)
            val stop = Runnable { stopTone() }
            pendingToneStop = stop
            toneHandler.postDelayed(stop, 180L)
        } catch (_: RuntimeException) {
            runCatching { call.stopDtmfTone() }
            showError("Android could not send the keypad tone.")
        }
    }

    // The four main screens. The activity decides what they show; MainScreens.kt only draws it.

    private fun showMain() {
        // Looking at Calls is looking at the missed ones.
        if (screen != "recents") missedSeen = false
        else if (!missedSeen && resumedForSync && setup == null) { missedSeen = true; MissedNotice.seen(this) }
        if (setup == null && mainUi.tip == 0 && screen == "keypad" && !firstUse.tipsDone && enteredNumber.isEmpty() && CallSession.foreground() == null) mainUi.tip = 1
        mainUi.view = mainView()
        if (mainHost?.parent === root) return
        root.removeAllViews()
        val host = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                DialerTheme(!ValueAnimator.areAnimatorsEnabled()) { MainScreen(mainUi, mainActions) { light -> systemBarIcons(light, !nightMode() && setup == null) } }
            }
        }
        mainHost = host
        root.setPadding(0, 0, 0, 0)
        root.addView(host, LinearLayout.LayoutParams(-1, 0, 1f))
        root.requestApplyInsets()
    }

    private fun mainView(): MainView {
        val ongoing = CallSession.foreground() != null
        setup?.let { step ->
            if (ongoing) return@let
            return MainView("setup", setup = SetupView(step, setupSteps(), isDefaultPhone(), accessView().lines.filter { it.id != "sim" }))
        }
        return when (screen) {
            "recents" -> MainView(screen, callGoingOn = ongoing, recents = recentsView())
            "contacts" -> MainView(screen, callGoingOn = ongoing, people = peopleView())
            "person" -> MainView(screen, callGoingOn = ongoing, person = selectedPerson?.let(::personView))
            "settings" -> when (settingsSection) {
                "look" -> MainView(screen, settingsSection, ongoing, look = LookView(callLook.theme, callLook.fullPhoto, callLook.widgetNames))
                "calls" -> MainView(screen, settingsSection, ongoing, options = OptionsView(callLook.fullWhenInUse, callLook.answerByTap, callLook.showWhenLocked, callLook.extraButton,
                    callLook.callButtons, callLook.missedNotice, callLook.remindMinutes, entries().firstOrNull { it.favorite && it.photo != null }?.image))
                "screenshots" -> MainView(screen, settingsSection, ongoing, screenshots = screenshots.choices.let {
                    ScreenshotsView(it.app, it.secrets != GoreeScreenshotMode.Block, !it.hideFromRecents, screenshots.canHideFromRecents) })
                "help" -> MainView(screen, settingsSection, ongoing, help = HelpView(version()))
                "questions" -> MainView(screen, settingsSection, ongoing)
                "speed" -> MainView(screen, settingsSection, ongoing, speed = SpeedDialPolicy.slots.map { SpeedLine(it, speedPerson(it)) })
                "screening" -> MainView(screen, settingsSection, ongoing, quiet = quietView())
                "privacy" -> MainView(screen, settingsSection, ongoing, access = accessView())
                "radicale" -> MainView(screen, settingsSection, ongoing, source = sourceView())
                else -> MainView(screen, "", ongoing, settings = settingsView())
            }
            else -> MainView("keypad", callGoingOn = ongoing, keypad = keypadView())
        }
    }

    /** A number as people write it here. */
    private fun written(number: String): String = if (number.isBlank()) "" else
        runCatching { android.telephony.PhoneNumberUtils.formatNumber(number, country?.uppercase(java.util.Locale.ROOT) ?: "") }.getOrNull() ?: number

    /** Everyone once. A person found both on the phone and in the family book is one entry. */
    private fun entries(): List<Entry> {
        val saved = favorites.all()
        val all = availableContacts()
        val from = listOf(contacts ?: staleContacts, remoteContacts, saved, contactBookFilter, contactsFailed, allowed(Manifest.permission.READ_CONTACTS))
        if (entriesFrom.size == from.size && from[0] === entriesFrom[0] && from[1] === entriesFrom[1] && from.drop(2) == entriesFrom.drop(2)) return entriesReady
        val local = all.filter { it.remote == null && it.id >= 0 }.groupBy { it.id }
        val remotes = all.filter { it.remote != null }.distinctBy { it.remote to it.photo }
        val links = if (contactBookFilter == null && !contactsFailed && local.values.sumOf { it.size } < 1500) ContactReconciliation.links(
            local.mapNotNull { (id, rows) ->
                rows.map { it.name }.distinct().singleOrNull()?.let { name -> id to ContactReconciliation.Profile(name, rows.map { it.number }) }
            }.toMap(), remotes.map { ContactReconciliation.Profile(it.name, it.remote!!.phones) }) else emptyMap()
        val twice = links.values.toSet()
        val people = remotes.mapIndexedNotNull { index, row ->
            val card = row.remote!!
            if (!RadicaleBrowser.visible(contactBookFilter, card)) null
            else Entry(row.name, card.phones.filter { it.isNotBlank() }, links[index], card, row.photo,
                card.favorite || links[index]?.toString() in saved)
        } + if (!RadicaleBrowser.visible(contactBookFilter, null)) emptyList() else local.filterKeys { it !in twice }.map { (id, rows) ->
            Entry(rows.first().name, rows.map { it.number }.filter { it.isNotBlank() }.distinctBy { callerKey(it) ?: it }, id, null, null, id.toString() in saved)
        }
        entriesReady = people.sortedWith(compareBy<Entry> { ContactNavigation.section(it.name) == "#" }
            .thenBy { ContactNavigation.section(it.name) }.thenBy { it.name.lowercase(java.util.Locale.ROOT) })
        entriesFrom = from
        return entriesReady
    }

    private fun line(id: String, entry: Entry) = PersonLine(id, entry.name, when (entry.numbers.size) {
        0 -> entry.remote?.organization?.takeIf { it.isNotBlank() } ?: "No number"
        1 -> written(entry.numbers.single())
        else -> numbers(entry.numbers.size)
    }, PersonTint.of(entry.name), initials(entry.name), entry.image, entry.numbers.isNotEmpty())

    private fun keypadView(): KeypadView {
        val people = entries()
        val shown = mutableMapOf<String, Entry>()
        val typed = enteredNumber
        val matches = if (typed.count(Char::isDigit) < 2) emptyList() else people.asSequence()
            .flatMap { person -> person.numbers.asSequence().map { person to it } }
            .filter { (person, number) -> PhoneMatcher.matches(typed, person.name, number) }
            .sortedByDescending { it.first.favorite }.take(3).toList().mapIndexed { index, (person, number) ->
                val id = "m$index"
                shown[id] = Entry(person.name, listOf(number), person.localId, person.remote, person.photo, person.favorite)
                val name = MatchMark.name(typed, person.name)
                val detail = written(number)
                line(id, person).copy(detail = detail, nameMark = name, detailMark = if (name == null) MatchMark.number(typed, detail) else null)
            }
        val stars = people.filter { it.favorite && it.numbers.isNotEmpty() }.take(12).mapIndexed { index, person ->
            shown["f$index"] = person; line("f$index", person)
        }
        shownPeople = shown
        val number = PhoneMatcher.cleanNumber(typed).orEmpty()
        val direct = matches.singleOrNull()?.takeIf { DialTarget.means(typed, shown.getValue("m0").numbers.single(), number.isNotEmpty() && emergencyStatus(number) == true) }
        return KeypadView(matches, stars, speedDial.entries().mapNotNull { (slot, _) -> speedPerson(slot)?.let { slot to it } }.toMap(), direct)
    }

    private fun speedPerson(slot: Int): PersonLine? {
        val number = speedDial.number(slot) ?: return null
        val name = localCallerName(number)
        return PersonLine("s$slot", name ?: written(number), if (name == null) "" else written(number), PersonTint.of(name), name?.let(::initials),
            callerKey(number)?.let { combinedPhotoIndex[it] }?.asImageBitmap())
    }

    private fun recentsView(): RecentsView {
        val permitted = allowed(Manifest.permission.READ_CALL_LOG)
        if (permitted) { queryRecentCalls(); if (allowed(Manifest.permission.READ_CONTACTS)) queryContacts() }
        val calls = if (permitted) (recentCalls ?: staleRecents).orEmpty() else emptyList()
        val term = recentSearch.trim()
        val wanted = calls.filter { recentFilter == "All" || kind(it.type).label == recentFilter }.filter { call ->
            val number = call.visibleNumber()
            term.isEmpty() || (number.isNotBlank() && (number.contains(term, true) || written(number).contains(term, true) ||
                localCallerName(number)?.contains(term, true) == true))
        }
        val zone = java.time.ZoneId.systemDefault()
        fun day(call: Recent) = java.time.Instant.ofEpochMilli(call.whenMs).atZone(zone).toLocalDate()
        val clock = android.text.format.DateFormat.getTimeFormat(this)
        val shown = mutableMapOf<String, List<Recent>>()
        val days = RecentGrouping.group(wanted) { call -> callerKey(call.visibleNumber())?.let { RecentGrouping.Key(it, call.type, day(call).toString()) } }
            .groupBy { day(it.first()) }.map { (date, groups) ->
                CallDay(RecentText.day(date, java.time.LocalDate.now(zone)), groups.map { group ->
                    val call = group.first()
                    val number = call.visibleNumber()
                    val name = localCallerName(number)
                    val id = "${call.whenMs}/${call.type}/${shown.size}"
                    shown[id] = group
                    CallLine(id, name ?: written(number).ifBlank { "Private number" }, name != null, group.size, kind(call.type), RecentText.length(call.seconds),
                        clock.format(java.util.Date(call.whenMs)), number.isNotBlank(), PersonTint.of(name), name?.let(::initials),
                        callerKey(number)?.let { combinedPhotoIndex[it] }?.asImageBitmap(), call.seconds)
                })
            }
        val missed = if (recentFilter == "All" && !recentsSearching && term.isEmpty()) missedView(calls, shown) else null
        shownCalls = shown
        return RecentsView(permitted, recentsLoading, recentsFailed, calls.isNotEmpty(), recentFilter, recentsSearching, recentSearch, days, missed)
    }

    /** Somebody who was missed and not called back yet. People kept quiet do not push themselves to the top. */
    private fun missedView(calls: List<Recent>, shown: MutableMap<String, List<Recent>>): MissedLine? {
        val now = System.currentTimeMillis()
        val quiet = (screening.numbers() + screening.rejected()).mapNotNull(::callerKey).toSet()
        val rows = calls.filter { kind(it.type) != CallKind.Blocked && it.whenMs <= now }
        val found = MissedFirst.find(rows.map { MissedFirst.Item(callerKey(it.visibleNumber()), kind(it.type) == CallKind.Missed, it.whenMs) }, now, quiet)
            ?: return null
        val call = rows[found.index]
        val number = call.visibleNumber()
        val key = callerKey(number) ?: return null
        val name = localCallerName(number)
        val id = "missed/${call.whenMs}"
        shown[id] = listOf(call)
        val zone = java.time.ZoneId.systemDefault()
        val day = java.time.Instant.ofEpochMilli(call.whenMs).atZone(zone).toLocalDate()
        val time = android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(call.whenMs))
        val thumb = combinedPhotoIndex[key]
        val large = largePhoto(key, number, sharpPhotoIndex[key], thumb)
        return MissedLine(CallLine(id, name ?: written(number), name != null, found.count, CallKind.Missed, null, time, true, PersonTint.of(name),
            name?.let(::initials), thumb?.asImageBitmap()), MissedFirst.title(name?.substringBefore(' ') ?: written(number), found.count),
            when (day) {
                java.time.LocalDate.now(zone) -> "Missed at $time"
                java.time.LocalDate.now(zone).minusDays(1) -> "Missed yesterday at $time"
                else -> "Missed ${RecentText.day(day, java.time.LocalDate.now(zone))} at $time"
            }, large?.image, large?.ground ?: 0xFF1C2628L)
    }

    /**
     * The sharpest photo of one person, read away from the screen's own thread. Until it is there the small one stands in,
     * and nothing is asked twice.
     */
    private fun largePhoto(key: String, number: String, source: EmbeddedContactPhoto?, thumb: android.graphics.Bitmap?): LargePhoto? {
        largePhotos[key]?.let { return it.takeIf { photo -> photo.image != null } }
        val small = LargePhoto(thumb?.asImageBitmap(), thumb?.let(::ground) ?: 0L)
        val contactsAllowed = allowed(Manifest.permission.READ_CONTACTS)
        if (source == null && !contactsAllowed) return small.takeIf { it.image != null }
        largePhotos[key] = small
        val app = applicationContext
        val accepted = photoWorker.post {
            val best = listOfNotNull(source?.let { CallerPhotos.decode(app, it.bytes, it.mime) },
                if (contactsAllowed) runCatching { CallerFaces.find(app, number)?.photo }.getOrNull() else null).maxByOrNull { it.width.toLong() * it.height }
            if (best != null) {
                val ready = LargePhoto(best.asImageBitmap(), ground(best))
                runOnUiThread {
                    if (isFinishing || isDestroyed || largePhotos[key] !== small) return@runOnUiThread
                    largePhotos[key] = ready
                    if (screen == "recents" || screen == "person") render()
                }
            }
        }
        if (!accepted) largePhotos.remove(key)
        return small.takeIf { it.image != null }
    }

    private fun ground(photo: android.graphics.Bitmap): Long = WidgetArt.beside(photo).toLong() and 0xFFFFFFFFL

    private fun kind(type: Int): CallKind = when (type) {
        CallLog.Calls.MISSED_TYPE -> CallKind.Missed
        CallLog.Calls.INCOMING_TYPE -> CallKind.Incoming
        CallLog.Calls.OUTGOING_TYPE -> CallKind.Outgoing
        CallLog.Calls.REJECTED_TYPE -> CallKind.Declined
        CallLog.Calls.BLOCKED_TYPE -> CallKind.Blocked
        else -> CallKind.Other
    }

    private fun peopleView(): PeopleView {
        val books = remoteContacts.mapNotNull { it.remote }.filter { it.bookId.isNotBlank() }.distinctBy { it.bookId }
        if (contactBookFilter != null && contactBookFilter != "" && books.none { it.bookId == contactBookFilter }) contactBookFilter = null
        val people = entries()
        val term = contactFilter.trim()
        val digits = term.filter(Char::isDigit)
        val shown = mutableMapOf<String, Entry>()
        // "Home and mobile" says more about a person than a number does.
        val labels = (if (allowed(Manifest.permission.READ_CONTACTS)) contacts ?: staleContacts else null).orEmpty().filter { it.label.isNotBlank() }.groupBy({ it.id }, { it.label }).mapValues { it.value.distinct() }
        fun lines(prefix: String, list: List<Entry>) = list.mapIndexed { index, person -> "$prefix$index".let { id ->
            shown[id] = person
            val kinds = person.localId?.let(labels::get).orEmpty()
            line(id, person).let { if (person.numbers.isEmpty() || kinds.size !in 1..2) it else it.copy(detail = kinds.joinToString(" and ").lowercase().replaceFirstChar(Char::uppercase)) }
        } }
        val found = people.filter { pickingSlot == null || it.numbers.isNotEmpty() }.filter { person ->
            term.isEmpty() || person.name.contains(term, true) || person.remote?.let { RadicaleBrowser.matches(it, term) } == true ||
                (digits.length >= 2 && digits.length >= term.length / 2 && person.numbers.any { it.filter(Char::isDigit).contains(digits) }) ||
                (term.all(Char::isDigit) && PhoneMatcher.matches(term, person.name, ""))
        }
        val result = PeopleView(allowed(Manifest.permission.READ_CONTACTS), remoteContacts.isNotEmpty(), contactsLoading || remoteLoading, contactsFailed,
            when (contactBookFilter) {
                null -> if (remoteContacts.isEmpty()) "On this phone" else "Everyone"
                "" -> "On this phone"
                else -> books.firstOrNull { it.bookId == contactBookFilter }?.bookName?.ifBlank { null } ?: "Family book"
            }, if (remoteContacts.isNotEmpty() && lastRadicaleSuccess > 0L) "Updated " + moment(lastRadicaleSuccess) else null, contactFilter,
            lines("f", people.filter { it.favorite && it.numbers.isNotEmpty() }.take(12)), lines("p", found), pickingSlot)
        shownPeople = shown
        return result
    }

    private fun moment(at: Long): String {
        val date = java.util.Date(at)
        return if (android.text.format.DateUtils.isToday(at)) android.text.format.DateFormat.getTimeFormat(this).format(date)
            else android.text.format.DateFormat.getMediumDateFormat(this).format(date)
    }

    private fun settingsView(): SettingsView {
        val slots = speedDial.entries().size
        val held = screeningHeld() && screening.enabled()
        val phone = allowed(Manifest.permission.READ_CONTACTS)
        return SettingsView(isDefaultPhone(), supportsPhoneRole(), phoneRoleDeclined,
            (if (callLook.fullWhenInUse) "Full screen" else "Small banner") + if (callLook.extraButton == ExtraButton.None) "" else ", with ${callLook.extraButton.title}",
            speedDialNames(slots), if (held) numbers(screening.numbers().size) + " do not ring" else "Off",
            when { remoteContacts.isNotEmpty() && phone -> "Family book and this phone"; remoteContacts.isNotEmpty() -> "Family book"
                phone -> "This phone"; else -> "Nothing connected" },
            callLook.theme.spoken, when (screenshots.choices.app) { GoreeScreenshotMode.Always -> "Allowed"; GoreeScreenshotMode.UntilLeaving -> "Allowed until you leave"; GoreeScreenshotMode.Block -> "Blocked" })
    }

    private fun version(): String = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()

    /** "June on 2, Theo on 5" while that fits, a count otherwise. */
    private fun speedDialNames(slots: Int): String = when (slots) {
        0 -> "Nobody yet"
        1, 2 -> SpeedDialPolicy.slots.mapNotNull { slot -> speedPerson(slot)?.let { it.name.substringBefore(' ').take(14) + " on $slot" } }.joinToString(", ")
        else -> people(slots)
    }

    /** Two choices and a guide that is shown once. Calls never wait for either. */
    private fun setupSteps() = SetupPlan.steps(supportsPhoneRole())

    private fun endTips() { mainUi.tip = 0; firstUse.tipsDone = true; render() }

    /** The widgets show what the pages here show. Written only while one is on the home screen. */
    private fun updateWidgets() {
        Widgets.refreshMissed(this)
        if (!Widgets.showsPeople(this) || contactsLoading || remoteLoading || contactBookFilter != null) return
        val stars = entries().filter { it.favorite && it.numbers.isNotEmpty() }.take(WidgetPeople.MOST)
        // Nothing was read yet, or it failed: keep what the widget has.
        if (stars.isEmpty() && (contactsFailed || (contacts == null && allowed(Manifest.permission.READ_CONTACTS)))) return
        val app = applicationContext
        Widgets.refreshPeople(this, stars.map { entry ->
            val key = callerKey(entry.numbers.first())
            val small = entry.photo ?: key?.let { combinedPhotoIndex[it] }
            val book = key?.let { sharpPhotoIndex[it] }
            // Reading the sharp photo takes a moment, so it happens away from the screen.
            ({ WidgetPerson(entry.name, entry.numbers.first(), entry.numbers.size > 1, listOfNotNull(book?.let { CallerPhotos.decode(app, it.bytes, it.mime) },
                if (entry.localId == null) null else runCatching { CallerFaces.find(app, entry.numbers.first()) }.getOrNull()?.photo, small).maxByOrNull { it.width.toLong() * it.height }) })
        })
    }

    private fun accessView() = AccessView(buildList {
        add(AccessLine("contacts", R.drawable.ui_contacts, "Contacts", "To show who is calling", allowed(Manifest.permission.READ_CONTACTS)))
        add(AccessLine("calls", R.drawable.ui_clock, "Call history", "To fill Calls", allowed(Manifest.permission.READ_CALL_LOG)))
        if (Build.VERSION.SDK_INT >= 33) add(AccessLine("notifications", R.drawable.call_phone_fill, "Notifications", "To answer from anywhere",
            allowed(Manifest.permission.POST_NOTIFICATIONS)))
        add(AccessLine("sim", R.drawable.ui_card_sim, "SIM details", "Only to pick a SIM or voicemail", missingSimPermissions().isEmpty()))
    }, favorites.all().size)

    private fun screeningHeld(): Boolean = Build.VERSION.SDK_INT >= 29 &&
        getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true

    private fun quietView(): QuietView {
        val possible = Build.VERSION.SDK_INT >= 29 && getSystemService(RoleManager::class.java)?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
        return QuietView(possible, screeningHeld() && screening.enabled(), screening.numbers().sorted().map { QuietLine(it, written(it), localCallerName(it).orEmpty(), lately(it)) },
            screening.allowed().size, screeningHeld() && screening.enabled() && screening.rejectEnabled(), screening.rejected().size)
    }

    /** When a quiet number called last. Empty while Dialer may not read the call history. */
    private fun lately(number: String): String {
        if (!allowed(Manifest.permission.READ_CALL_LOG)) return ""
        val key = callerKey(number) ?: return ""
        val calls = queryRecentCalls().filter { callerKey(it.visibleNumber()) == key && it.whenMs <= System.currentTimeMillis() }
        val last = calls.firstOrNull() ?: return if (recentsLoading) "" else "No recent calls"
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val week = calls.count { java.time.Instant.ofEpochMilli(it.whenMs).atZone(zone).toLocalDate() > today.minusDays(7) }
        val day = RecentText.day(java.time.Instant.ofEpochMilli(last.whenMs).atZone(zone).toLocalDate(), today)
        return if (week > 1) "$week calls this week" else kind(last.type).label + " " + (if (day == "Today" || day == "Yesterday") day.lowercase(java.util.Locale.ROOT) else "on $day")
    }

    private fun sourceView(): SourceView {
        val phone = if (allowed(Manifest.permission.READ_CONTACTS)) queryContacts() else emptyList()
        val twins = discoveredBooks.groupingBy { it.name }.eachCount()
        return SourceView(remoteClient != null, remoteVault.exists(), remoteLoading,
            remoteClient?.serverOrigin?.removePrefix("https://").orEmpty(), remoteContacts.mapNotNull { it.remote }.distinct().size, remoteStatus.takeUnless { it == "Connected" }.orEmpty(),
            if (lastRadicaleSuccess > 0L) "Updated " + moment(lastRadicaleSuccess) else "Not read yet", syncPrefs.getBoolean("enabled", false),
            rememberedLogin != null && remoteVault.exists(), allowed(Manifest.permission.READ_CONTACTS), phone.distinctBy { it.id }.size,
            discoveredBooks.map { book -> BookLine(book.id, if ((twins[book.name] ?: 0) > 1) book.name + " · " + book.id.trimEnd('/').substringAfterLast('/') else book.name,
                syncBooks?.contains(book.id) ?: true, remoteContacts.mapNotNull { it.remote }.distinct().count { it.bookId == book.id }) })
    }

    private fun chooseNumber(entry: Entry, what: String, use: (String) -> Unit) {
        if (entry.numbers.size == 1) use(entry.numbers.single())
        else if (entry.numbers.isNotEmpty()) AlertDialog.Builder(this).setTitle("$what ${entry.name}")
            .setItems(entry.numbers.map(::written).toTypedArray()) { _, index -> use(entry.numbers[index]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun openEntry(entry: Entry) {
        personReturn = if (screen in TABS) screen else "contacts"
        selectedPerson = entry
        screen = "person"
        render()
    }

    /** Only the phone's own contacts say what kind of number it is. */
    private fun numberLabel(key: String?, id: Long? = null): String = if (key == null || !allowed(Manifest.permission.READ_CONTACTS)) "" else
        (contacts ?: staleContacts).orEmpty().filter { (id == null || it.id == id) && it.label.isNotBlank() && callerKey(it.number) == key }
            .map { it.label }.distinct().singleOrNull().orEmpty()

    private fun leavePerson() {
        selectedPerson = null
        screen = personReturn
        render()
    }

    /** The same person in the lists as they are now. */
    private fun current(entry: Entry): Entry? {
        val now = entries()
        return now.firstOrNull { it === entry }
            ?: now.firstOrNull { entry.localId != null && it.localId == entry.localId }
            ?: now.firstOrNull { it.name == entry.name && it.numbers == entry.numbers }
            // A list that is being read again is empty for a moment. That is no reason to leave the page.
            ?: entry.takeIf { (contactsLoading && it.localId != null) || remoteLoading }
    }

    private fun personView(entry: Entry): PersonView {
        personNumbers = entry.numbers
        val keys = entry.numbers.mapNotNull(::callerKey).toSet()
        val key = keys.firstOrNull()
        val thumb = entry.photo ?: key?.let { combinedPhotoIndex[it] }
        val source = remoteContacts.firstOrNull { it.remote === entry.remote && entry.remote != null }?.source ?: key?.let { sharpPhotoIndex[it] }
        val loaded = if (key == null) thumb?.let { LargePhoto(it.asImageBitmap(), ground(it)) } else largePhoto(key, entry.numbers.first(), source, thumb)
        val photo = loaded?.image
        val history = if (allowed(Manifest.permission.READ_CALL_LOG)) queryRecentCalls().ifEmpty { staleRecents.orEmpty() } else null
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val clock = android.text.format.DateFormat.getTimeFormat(this)
        val calls = history?.asSequence()?.filter { call -> callerKey(call.visibleNumber())?.let { it in keys } == true }?.take(12)?.map { call ->
            val day = java.time.Instant.ofEpochMilli(call.whenMs).atZone(zone).toLocalDate()
            CallBrief(kind(call.type), RecentText.day(day, today) + ", " + clock.format(java.util.Date(call.whenMs)), RecentText.length(call.seconds), call.seconds)
        }?.toList()
        val card = entry.remote
        val facts = if (card == null) emptyList() else buildList {
            fun add(what: String, value: String) { if (value.isNotBlank()) add(what to value) }
            add("Nickname", card.nickname)
            add("Organization", card.organization)
            add("Job title", card.title)
            card.emails.forEach { add("Email", it) }
            card.addresses.forEach { add("Address", it) }
            add("Birthday", card.birthday)
            card.websites.forEach { add("Website", it) }
            add("Address book", card.bookName.ifBlank { "Family book" })
        }
        // A star from the family book is changed there, not here.
        return PersonView(entry.name, PersonTint.of(entry.name), initials(entry.name), photo, entry.favorite, entry.localId != null && card?.favorite != true,
            entry.numbers.mapIndexed { index, number -> NumberLine(index.toString(), written(number), numberLabel(callerKey(number), entry.localId)) }, calls, facts, entry.localId != null, loaded?.ground ?: 0xFF1C2628L)
    }

    private fun leavePicking() {
        pickingSlot = null
        contactFilter = ""
        screen = "settings"
        settingsSection = "speed"
        render()
    }

    private fun openAppInfo() {
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
        catch (_: Exception) { showError("Android could not open the app info.") }
    }

    private fun confirm(title: String, message: String, yes: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton(yes) { _, _ -> action(); render() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun askNumber(title: String, message: String, add: (String) -> Boolean) {
        val edit = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setSingleLine(true)
            hint = "Phone number"
            contentDescription = title
        }
        AlertDialog.Builder(this).setTitle(title).setMessage(message).setView(edit).setPositiveButton("Add") { _, _ ->
            if (add(edit.text.toString())) render() else showError("Enter 7 to 15 digits, with a plus in front if you like. Each list holds 100 numbers.")
        }.setNegativeButton("Cancel", null).show()
    }

    /** A short list with one way to add and, on tap, one way to remove. */
    private fun manageNumbers(title: String, message: String, list: () -> Set<String>, add: (String) -> Boolean, remove: (String) -> Unit) {
        val rows = list().sorted()
        AlertDialog.Builder(this).setTitle(title)
            .setItems((listOf("Add a number") + rows.map { localCallerName(it)?.let { name -> "$name, ${written(it)}" } ?: written(it) }).toTypedArray()) { _, index ->
                if (index == 0) askNumber(title, message, add)
                else confirm("Remove this number?", written(rows[index - 1]), "Remove") { remove(rows[index - 1]) }
            }.setNegativeButton("Close", null).show()
    }

    private fun ask(code: Int, vararg permissions: String) {
        permissionAskedAt = android.os.SystemClock.elapsedRealtime()
        if (permissions.isNotEmpty()) requestPermissions(arrayOf(*permissions), code)
    }

    private val mainActions = object : MainActions {
        private fun person(id: String) = shownPeople[id]
        private fun number(id: String) = shownCalls[id]?.first()?.visibleNumber()?.takeIf { it.isNotBlank() }
        override fun tab(id: String) { settingsSection = ""; pickingSlot = null; screen = id; render() }
        private fun withNumber(id: String, what: String, use: (String) -> Unit) {
            val chosen = id.toIntOrNull()?.let(personNumbers::getOrNull)
            if (chosen != null) use(chosen) else selectedPerson?.let { chooseNumber(it, what, use) }
        }
        override fun callNumber(id: String) = withNumber(id, "Call") { enteredNumber = it; placeCall() }
        override fun messageNumber(id: String) = withNumber(id, "Message", ::openSms)
        override fun star() { selectedPerson?.localId?.let { favorites.toggle(it); render() } }
        override fun personMenu() {
            val local = selectedPerson?.localId ?: return
            AlertDialog.Builder(this@DialerActivity).setTitle(selectedPerson?.name).setItems(arrayOf(
                if (selectedPerson?.remote != null) "Open the copy on this phone" else "Open in Contacts")) { _, _ -> viewContact(local) }
                .setNegativeButton("Cancel", null).show()
        }
        override fun fullPhoto(on: Boolean) { callLook.fullPhoto = on; redrawCall(); render() }
        private fun redrawCall() { if (CallSession.foreground() != null) CallSession.changed() }
        override fun allCallsOfPerson() {
            val name = selectedPerson?.name ?: return
            recentFilter = "All"; recentSearch = name; recentsSearching = true; screen = "recents"; render()
        }
        override fun fullWhenInUse(on: Boolean) { callLook.fullWhenInUse = on; render() }
        override fun answerByTap(on: Boolean) { callLook.answerByTap = on; redrawCall(); render() }
        override fun extraButton() = choose("Extra button", ExtraButton.entries.map { it.title }, callLook.extraButton.ordinal) { callLook.extraButton = ExtraButton.entries[it]; redrawCall() }
        override fun callButtons(on: Boolean) { callLook.callButtons = on; redrawCall(); render() }
        override fun missedNotice(on: Boolean) { callLook.missedNotice = on; if (!on) MissedNotice.clear(this@DialerActivity); render() }
        override fun reminder() = choose("Remind me of a missed call", CallLook.REMIND.map { if (it == 0) "Never" else "After ${remindText(it)}" }, CallLook.REMIND.indexOf(callLook.remindMinutes)) { callLook.remindMinutes = CallLook.REMIND[it] }
        override fun sounds() { try { startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) } catch (_: RuntimeException) { showError("Android could not open its sound settings.") } }
        override fun tryCall() {
            if (CallSession.foreground() != null) { showError("Try it after this call."); return }
            if (callLook.fullWhenInUse) { trying = true; screen = "call"; render(); return }
            if (Build.VERSION.SDK_INT >= 33 && !allowed(Manifest.permission.POST_NOTIFICATIONS)) { ask(203, Manifest.permission.POST_NOTIFICATIONS); return }
            try { startService(Intent(this@DialerActivity, TryCallService::class.java)) } catch (_: RuntimeException) { showError("Android could not show the test call.") }
        }
        private fun choose(title: String, names: List<String>, now: Int, use: (Int) -> Unit) {
            AlertDialog.Builder(this@DialerActivity).setTitle(title).setSingleChoiceItems(names.toTypedArray(), now) { dialog, index -> use(index); dialog.dismiss(); render() }
                .setNegativeButton("Cancel", null).show()
        }
        override fun showWhenLocked(on: Boolean) { callLook.showWhenLocked = on; redrawCall(); render() }
        override fun widgetNames(on: Boolean) {
            callLook.widgetNames = on
            Widgets.refreshPeople(this@DialerActivity, null); Widgets.refreshMissed(this@DialerActivity)
            render()
        }
        override fun theme(theme: AppTheme) { if (callLook.theme != theme) { callLook.theme = theme; recreate() } }
        override fun screenshots(mode: GoreeScreenshotMode) {
            val signIn = screenshots.choices.secrets != GoreeScreenshotMode.Block
            screenshots.choose(mode)
            // The sign-in window follows what was chosen for the rest, or stays blocked.
            screenshots.chooseForSecrets(if (signIn) mode else GoreeScreenshotMode.Block)
            render()
        }
        override fun signInScreenshots(on: Boolean) { screenshots.chooseForSecrets(if (on) screenshots.choices.app else GoreeScreenshotMode.Block); render() }
        override fun pictureInRecents(on: Boolean) { screenshots.hideFromRecents(!on); render() }
        override fun showTips() { settingsSection = ""; screen = "keypad"; enteredNumber = ""; mainUi.tip = 1; render() }
        override fun nextTip() { if (mainUi.tip == 1) { mainUi.tip = 2; render() } else endTips() }
        override fun setupNext() {
            val steps = setupSteps()
            setup = steps.getOrNull(steps.indexOf(setup) + 1)
            if (setup == null) { firstUse.setupDone = true; screen = "keypad" }
            render()
        }
        override fun open(what: String) {
            val page = when (what) { "guide" -> GUIDE; "security" -> SECURITY; else -> return }
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)).addCategory(Intent.CATEGORY_BROWSABLE)) }
            catch (_: android.content.ActivityNotFoundException) { showError("No browser is installed. The page is $page") }
        }
        override fun saveTyped() { createContact(enteredNumber.takeIf { typed -> typed.any(Char::isDigit) }) }
        override fun page(id: String) {
            if (screen in TABS) settingsReturn = screen
            settingsSection = id
            screen = "settings"
            if (id == "radicale") radicaleReturnScreen = "settings"
            render()
        }
        override fun back() { onBackPressedDispatcher.onBackPressed() }
        override fun returnToCall() { screen = "call"; render() }
        override fun typed() { render() }
        override fun call() { placeCall() }
        override fun chooseSim() { chooseSimForCall() }
        override fun voicemail() { showVoicemail() }
        override fun speedKey(slot: Int) { speedDial.number(slot)?.let { loadSpeedDial(slot, it) } }
        override fun callPerson(id: String) { person(id)?.let { entry -> chooseNumber(entry, "Call") { enteredNumber = it; placeCall() } } }
        override fun useMatch(id: String) { person(id)?.numbers?.firstOrNull()?.let { enteredNumber = it; render() } }
        override fun filter(name: String) { recentFilter = name; render() }
        override fun callCounts() = RecentInsights.from((recentCalls ?: staleRecents).orEmpty().map { it.type }).let {
            AlertDialog.Builder(this@DialerActivity).setTitle("The last ${it.total} calls")
                .setMessage("${it.missed} missed\n${it.incoming} incoming\n${it.outgoing} outgoing").setPositiveButton("Close", null).show()
            Unit
        }
        override fun searchCalls(open: Boolean) { recentsSearching = open; if (!open) { recentSearch = ""; recentFilter = "All" }; render() }
        override fun callTerm(text: String) { recentSearch = text; render() }
        override fun callBack(id: String) { number(id)?.let { enteredNumber = it; placeCall() } }
        override fun message(id: String) { number(id)?.let(::openSms) }
        override fun allCalls(id: String) { number(id)?.let { recentFilter = "All"; recentSearch = it; recentsSearching = true; render() } }
        override fun caller(id: String) {
            val number = number(id) ?: return
            val key = callerKey(number)
            val entry = entries().firstOrNull { person -> key != null && person.numbers.any { callerKey(it) == key } }
            if (localCallerName(number) != null && entry != null) openEntry(entry) else createContact(number)
        }
        override fun allow(what: String) = when (what) {
            "contacts" -> ask(201, Manifest.permission.READ_CONTACTS)
            "calls" -> ask(202, Manifest.permission.READ_CALL_LOG)
            "notifications" -> if (Build.VERSION.SDK_INT >= 33) ask(203, Manifest.permission.POST_NOTIFICATIONS) else Unit
            else -> ask(205, *missingSimPermissions().toTypedArray())
        }
        override fun retry() { if (screen == "recents") retryRecentsRead() else retryContactsRead() }
        override fun chooseSource() {
            val books = remoteContacts.mapNotNull { it.remote }.filter { it.bookId.isNotBlank() }.distinctBy { it.bookId }.sortedBy { it.bookName.lowercase(java.util.Locale.ROOT) }
            if (books.isEmpty()) { radicaleReturnScreen = "contacts"; settingsReturn = "contacts"; screen = "settings"; settingsSection = "radicale"; render(); return }
            val ids = listOf<String?>(null, "") + books.map { it.bookId }
            AlertDialog.Builder(this@DialerActivity).setTitle("Show").setSingleChoiceItems(
                (listOf("Everyone", "On this phone") + books.map { it.bookName.ifBlank { "Family book" } }).toTypedArray(), ids.indexOf(contactBookFilter)) { dialog, index ->
                contactBookFilter = ids[index]; dialog.dismiss(); render()
            }.setNegativeButton("Cancel", null).show()
        }
        override fun openContacts() { openGoreeCloudContacts() }
        override fun newPerson() { createContact(null) }
        override fun peopleTerm(text: String) { contactFilter = text; render() }
        override fun openPerson(id: String) {
            val entry = person(id) ?: return
            val slot = pickingSlot ?: return openEntry(entry)
            chooseNumber(entry, "Speed dial $slot:") { number ->
                if (speedDial.assign(slot, number)) leavePicking() else showError("Speed dial needs a full number with 7 to 15 digits.")
            }
        }
        override fun morePerson(id: String) {
            val entry = person(id) ?: return
            val choices = buildList<Pair<String, () -> Unit>> {
                add("Open" to { openEntry(entry) })
                if (entry.numbers.isNotEmpty()) add("Message" to { chooseNumber(entry, "Message", ::openSms) })
                val local = entry.localId
                // A star from the family book is changed there, not here.
                if (local != null && entry.remote?.favorite != true) add((if (entry.favorite) "Remove from favorites" else "Add to favorites") to { favorites.toggle(local); render() })
                if (local != null && entry.remote != null) add("Open the copy on this phone" to { viewContact(local) })
            }
            AlertDialog.Builder(this@DialerActivity).setTitle(entry.name).setItems(choices.map { it.first }.toTypedArray()) { _, index -> choices[index].second() }
                .setNegativeButton("Cancel", null).show()
        }
        override fun typeNumberForSpeedDial() { val slot = pickingSlot ?: return; leavePicking(); showSpeedDialEditor(slot) }
        override fun phoneApp() { requestPhoneRole() }
        override fun appInfo() { openAppInfo() }
        override fun clearFavorites() = confirm("Clear favorites?", "Only Dialer forgets them. Your contacts stay as they are.", "Clear") { favorites.clear() }
        override fun clearEverything() = confirm("Clear everything Dialer saved?",
            "Favorites, speed dial, quiet callers, the family book on this phone and these settings. Your contacts, call history and SIM stay as they are.", "Clear") {
            favorites.clear()
            screening.clear()
            speedDial.clear()
            val dressed = callLook.theme != AppTheme.Phone
            callLook.clear()
            Widgets.refreshPeople(this@DialerActivity, emptyList())
            if (dressed) recreate()
            disconnectRadicale()
            enteredNumber = ""
            contactFilter = ""
            recentSearch = ""
            recentsSearching = false
            recentFilter = "All"
            invalidateProviderCaches()
            staleContacts = null
            staleRecents = null
        }
        override fun speedSlot(slot: Int) {
            if (speedDial.number(slot) != null) showSpeedDialSlot(slot)
            else { pickingSlot = slot; contactFilter = ""; screen = "contacts"; render() }
        }
        override fun quiet(on: Boolean) {
            if (!on) { screening.setRejectEnabled(false); screening.setEnabled(false); render(); return }
            confirm("Keep these callers quiet?", "The phone does not ring for the numbers in this list. You can still answer. " +
                "Emergency calls and private numbers always ring.", "Turn on") {
                if (screeningHeld()) screening.setEnabled(true)
                else if (Build.VERSION.SDK_INT >= 29) try {
                    quietPending = true
                    getSystemService(RoleManager::class.java)?.let { startActivityForResult(it.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 302) }
                } catch (_: Exception) { quietPending = false; showError("Android could not open its call screening setting.") }
            }
        }
        override fun addQuiet() = askNumber("Add a quiet caller", "Use the full number as it shows when they call.", screening::add)
        override fun removeQuiet(number: String) = confirm("Let this number ring again?", written(number), "Remove") { screening.remove(number) }
        override fun alwaysRing() = manageNumbers("Always let ring", "This number rings even if it is in another list.", screening::allowed, screening::addAllowed, screening::removeAllowed)
        override fun refuse() {
            val on = screening.rejectEnabled()
            AlertDialog.Builder(this@DialerActivity).setTitle("Refuse calls completely")
                .setItems(arrayOf(if (on) "Turn off" else "Turn on", "Numbers to refuse")) { _, index ->
                    if (index == 1) manageNumbers("Numbers to refuse", "Dialer turns this caller away without ringing.", screening::rejected, screening::addRejected, screening::removeRejected)
                    else if (on) { screening.setRejectEnabled(false); render() }
                    else if (!screeningHeld() || !screening.enabled()) showError("Turn on Keep these callers quiet first.")
                    else confirm("Refuse these calls?", "The numbers in this list are turned away without ringing. A wrong number here can make you miss an important call back.",
                        "Turn on") { screening.setRejectEnabled(true) }
                }.setNegativeButton("Close", null).show()
        }
        override fun connectSource() { showRadicaleOptions() }
        override fun autoRefresh(on: Boolean) {
            syncPrefs.edit().putBoolean("enabled", on).apply()
            if (on) nextRadicaleRefresh = android.os.SystemClock.elapsedRealtime()
            render()
        }
        override fun refreshSource() { refreshRadicale() }
        override fun disconnectSource() = confirm("Disconnect the family book?", "Its people and your saved sign-in leave this phone. The server stays as it is.", "Disconnect") { disconnectRadicale() }
        override fun book(id: String, on: Boolean) {
            val all = discoveredBooks.map { it.id }.toSet()
            val next = (syncBooks ?: all).let { if (on) it + id else it - id }
            if (next.isEmpty()) showError("Keep at least one address book, or disconnect the family book.")
            else refreshRadicale(requestedScope = if (next == all) null else next)
        }
    }

    private fun callerKey(number: String): String? = CallerNumber.key(number, country)

    private fun localCallerName(number: String): String? =
        callerKey(number)?.let { combinedNameIndex[it] }

    private fun availableContacts(): List<Contact> {
        val local = if (allowed(Manifest.permission.READ_CONTACTS)) queryContacts() else emptyList()
        return (local + remoteContacts).sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
    }

    private fun rebuildContactIndex() {
        val local = if (allowed(Manifest.permission.READ_CONTACTS)) (contacts ?: staleContacts).orEmpty() else emptyList()
        val all = local + remoteContacts
        val keyed = all.map { it to callerKey(it.number) }
        combinedNameIndex = CallerIdentity.index(keyed.map { (contact, key) -> contact.name to key.orEmpty() })
        fun <T : Any> photos(pick: (Contact) -> T?): Map<String, T> = keyed.mapNotNull { (contact, key) ->
            val photo = pick(contact)
            if (key != null && photo != null && combinedNameIndex[key] == contact.name) key to photo else null
        }.groupBy({ it.first }, { it.second }).mapNotNull { (key, found) -> found.distinct().singleOrNull()?.let { key to it } }.toMap()
        combinedPhotoIndex = photos { it.photo }
        sharpPhotoIndex = photos { it.source }
    }

    private fun disconnectRadicale() {
        syncPrefs.edit().remove("enabled").commit()
        nextRadicaleRefresh = 0L
        lastRadicaleSuccess = 0L
        remoteGeneration++
        remoteClient?.close()
        remoteClient = null
        rememberedLogin = null
        remoteLoading = false
        legacyOfflineDirectory = false
        pendingLegacyClient?.close()
        pendingLegacyClient = null
        val cleared = runCatching { remoteVault.clear() }.isSuccess
        remoteLease = RadicaleVault.lease()
        remoteContacts = emptyList()
        contactBookFilter = null
        syncBooks = null
        discoveredBooks = emptyList()
        if (screen == "person" && selectedPerson?.remote != null) { selectedPerson = null; screen = "contacts" }
        remoteStatus = if (cleared) "Not connected" else "Could not erase saved session · retry disconnect"
        rebuildContactIndex()
    }

    private fun showRadicaleOptions() {
        if (remoteLoading) {
            showError("Directory operation in progress.")
            return
        }
        if (remoteClient == null) {
            if (remoteVault.exists()) {
                if (legacyOfflineDirectory) {
                    AlertDialog.Builder(this).setTitle("Saved offline directory")
                        .setMessage("Keep your offline contacts, or connect with fresh credentials. The old encrypted directory is retained until a fresh download and encrypted save succeed. Old records are never uploaded or merged into another server.")
                        .setPositiveButton("Connect safely") { _, _ -> showRadicaleLogin(replaceLegacy = true) }
                        .setNeutralButton("Erase saved session") { _, _ ->
                            AlertDialog.Builder(this).setTitle("Erase offline contacts?")
                                .setMessage("This erases the saved local directory. The server is unchanged.")
                                .setPositiveButton("Erase") { _, _ -> disconnectRadicale(); render() }
                                .setNegativeButton("Cancel", null).show()
                        }
                        .setNegativeButton("Keep offline", null).show()
                } else {
                    AlertDialog.Builder(this).setTitle("Saved family book")
                        .setMessage("The saved session is unavailable. Erase it before connecting again.")
                        .setPositiveButton("Erase saved session") { _, _ -> disconnectRadicale(); render() }
                        .setNegativeButton("Cancel", null).show()
                }
            } else showRadicaleLogin()
            return
        }
        if (screen != "settings" || settingsSection != "radicale") {
            radicaleReturnScreen = if (screen == "contacts") "contacts" else "settings"
        }
        screen = "settings"
        settingsSection = "radicale"
        render()
    }

    private fun leaveRadicaleSettings() {
        screen = radicaleReturnScreen
        radicaleReturnScreen = "settings"
        settingsSection = ""
        render()
    }

    private fun showRadicaleLogin(replaceLegacy: Boolean = false) {
        val fields = column(12)
        val server = EditText(this).apply {
            hint = "Server address, https://"; setSingleLine(true); styleEditor(this)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val user = EditText(this).apply {
            hint = "User name"; setSingleLine(true); styleEditor(this)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val password = EditText(this).apply {
            hint = "Password"; setSingleLine(true); styleEditor(this)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val remember = android.widget.CheckBox(this).apply {
            text = "Keep me signed in and save the people on this phone"
            isChecked = replaceLegacy
            isEnabled = !replaceLegacy
        }
        fields.addView(server); fields.addView(user); fields.addView(password); fields.addView(remember)
        AlertDialog.Builder(this).setTitle("Connect your family book")
            .setMessage(if (replaceLegacy) "Sign in to your server again. The old people stay on this phone until the new ones are read and saved completely. Nothing is sent or merged." else "Dialer reads the people from your own server and never changes them. Unless you choose to stay signed in, everything is forgotten when Dialer closes. What it saves is encrypted.")
            .setView(fields)
            .setPositiveButton(if (replaceLegacy) "Download and replace" else "Connect") { _, _ ->
                val origin = runCatching { RadicaleOrigin.parse(server.text.toString()) }.getOrNull()
                val name = user.text.toString().trim()
                val secret = password.text.toString()
                password.text.clear()
                if (origin == null || !RadicaleDirectory.validUser(name) || secret.isEmpty() || secret.length > 512) {
                    showError("Enter a server address that starts with https://, your user name and your password.")
                } else if (replaceLegacy) {
                    reconnectLegacyDirectory(origin, name, secret)
                } else {
                    disconnectRadicale()
                    if (remoteVault.exists()) {
                        showError("Could not erase previous saved session. Retry disconnect.")
                        return@setPositiveButton
                    }
                    rememberedLogin = if (remember.isChecked) name to secret else null
                    remoteClient = RadicaleDirectory(origin, name, secret)
                    refreshRadicale()
                }
            }.setNegativeButton("Cancel", null).create().apply {
                val guard = screenshots.protectSecret(window)
                setOnDismissListener { password.text.clear(); guard.close() }
            }.show()
    }

    private fun reconnectLegacyDirectory(origin: String, user: String, password: String) {
        if (!legacyOfflineDirectory || remoteLoading || remoteClient != null) return
        // Persist the opt-out before any replacement can commit. An Activity/process
        // death after the encrypted write must not revive the legacy auto-refresh flag.
        if (!syncPrefs.edit().remove("enabled").commit()) {
            showError("Could not disable previous automatic refresh. Offline contacts retained.")
            return
        }
        val freshClient = RadicaleDirectory(origin, user, password)
        pendingLegacyClient = freshClient
        val generation = ++remoteGeneration
        val lease = remoteLease
        remoteLoading = true
        remoteStatus = "Reading replacement directory · old contacts retained"
        render()
        val accepted = remoteWorker.post {
            val result = runCatching {
                // A fresh, independent read: never reuse the old book scope or records.
                val directory = freshClient.read(null)
                val rows = projectRadicale(directory.cards)
                val stamp = System.currentTimeMillis()
                check(remoteVault.replaceLegacy(lease, RadicaleVault.Session(user, password,
                    directory.cards, stamp, null, directory.books, freshClient.serverOrigin)))
                Triple(directory.books, rows, stamp)
            }
            runOnUiThread {
                if (generation != remoteGeneration || isFinishing || isDestroyed) {
                    freshClient.close()
                    return@runOnUiThread
                }
                pendingLegacyClient = null
                remoteLoading = false
                if (result.isSuccess) {
                    val (books, rows, stamp) = result.getOrThrow()
                    remoteClient = freshClient
                    rememberedLogin = user to password
                    legacyOfflineDirectory = false
                    nextRadicaleRefresh = 0L
                    lastRadicaleSuccess = stamp
                    syncBooks = null
                    discoveredBooks = books
                    remoteContacts = rows
                    contactBookFilter = null
                    if (screen == "person" && selectedPerson?.remote != null) { selectedPerson = null; screen = "contacts" }
                    remoteStatus = "Connected · replacement saved offline"
                } else {
                    freshClient.close()
                    remoteStatus = "Replacement failed · previous offline contacts retained"
                }
                rebuildContactIndex()
                render()
            }
        }
        if (!accepted) {
            freshClient.close()
            pendingLegacyClient = null
            remoteLoading = false
            remoteStatus = "Directory worker busy · previous offline contacts retained"
            render()
        }
    }

    private fun projectRadicale(cards: List<RadicaleCard>): List<Contact> {
        var photoBudget = 8L * 1024 * 1024
        var sourceBudget = 16L * 1024 * 1024
        val rows = mutableListOf<Contact>()
        for (card in RadicaleBrowser.unique(cards)) {
            val bitmap = if (photoBudget > 0) RadicalePhoto.decode(card.photo) else null
            val photo = bitmap?.takeIf { it.byteCount <= photoBudget }
            if (bitmap != null && photo == null) bitmap.recycle()
            if (photo != null) photoBudget -= photo.byteCount
            val profile = card.copy(photo = null)
            val numbers = card.phones.ifEmpty { listOf("") }
            require(rows.size + numbers.size <= 3000)
            val source = card.photo?.takeIf { it.bytes.size <= sourceBudget }
            if (source != null) sourceBudget -= source.bytes.size
            numbers.forEach { number -> rows.add(Contact(profile.name, number, -1, profile, photo, source)) }
        }
        return rows
    }

    private fun restoreRadicale() {
        remoteLease = RadicaleVault.lease()
        if (!remoteVault.exists()) return
        remoteLoading = true
        remoteStatus = "Opening saved contacts…"
        val lease = remoteLease
        val generation = ++remoteGeneration
        val accepted = remoteWorker.post {
            val result = runCatching {
                remoteVault.read(lease)?.let { session -> session to projectRadicale(session.cards) }
            }
            runOnUiThread {
                if (generation != remoteGeneration || isFinishing || isDestroyed) return@runOnUiThread
                remoteLoading = false
                val restored = result.getOrNull()
                if (restored != null) {
                    val (session, rows) = restored
                    val origin = session.origin
                    legacyOfflineDirectory = origin == null
                    rememberedLogin = if (origin != null) session.user to session.password else null
                    syncBooks = session.selectedBooks
                    discoveredBooks = session.books
                    lastRadicaleSuccess = session.savedAt
                    nextRadicaleRefresh = RadicaleRefreshPolicy.afterRestore(android.os.SystemClock.elapsedRealtime(),
                        System.currentTimeMillis(), session.savedAt)
                    remoteClient = if (origin != null) RadicaleDirectory(origin, session.user, session.password) else null
                    remoteContacts = rows
                    val stamp = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                        .format(java.util.Date(session.savedAt))
                    remoteStatus = if (legacyOfflineDirectory) "Legacy offline contacts · reconnect requires new sign-in" else "Offline contacts · saved $stamp"
                } else remoteStatus = "Saved session unavailable · erase or reconnect"
                rebuildContactIndex()
                render()
            }
        }
        if (!accepted) { remoteLoading = false; remoteStatus = "Saved session unavailable · retry" }
    }

    private fun refreshRadicale(automatic: Boolean = false, requestedScope: Set<String>? = syncBooks) {
        val client = remoteClient ?: return
        if (remoteLoading) return
        val generation = ++remoteGeneration
        remoteLoading = true
        remoteStatus = if (automatic) "Refreshing contacts…" else "Reading address books…"
        if (!automatic) render()
        val login = rememberedLogin
        val previousScope = syncBooks
        val lease = remoteLease
        val accepted = remoteWorker.post {
            var saveFailed = false
            val result = runCatching {
                val directory = client.read(requestedScope)
                val cards = directory.cards
                val rows = projectRadicale(cards)
                if (login != null) {
                    saveFailed = runCatching {
                        check(remoteVault.write(lease, RadicaleVault.Session(login.first, login.second, cards, System.currentTimeMillis(),
                            requestedScope, directory.books, client.serverOrigin)))
                    }.isFailure
                }
                if (saveFailed && requestedScope != previousScope) error("Scope cache update failed")
                directory.books to rows
            }
            runOnUiThread {
                if (generation != remoteGeneration || isFinishing || isDestroyed) return@runOnUiThread
                remoteLoading = false
                nextRadicaleRefresh = RadicaleRefreshPolicy.afterAttempt(android.os.SystemClock.elapsedRealtime(), result.isSuccess)
                if (result.isSuccess) {
                    lastRadicaleSuccess = System.currentTimeMillis()
                    val (books, rows) = result.getOrThrow()
                    discoveredBooks = books
                    syncBooks = requestedScope
                    remoteContacts = rows
                    remoteStatus = "Connected · ${remoteContacts.mapNotNull { it.remote }.distinct().size} profiles" +
                        if (saveFailed) " · offline save failed" else if (login != null) " · saved offline" else ""
                } else if (result.exceptionOrNull() is RadicaleDirectory.AuthenticationFailed) {
                    disconnectRadicale()
                    remoteStatus = "Sign-in failed · check credentials"
                } else {
                    remoteStatus = if (saveFailed && requestedScope != previousScope) "Scope not changed · offline save failed" else "Read failed · " + if (remoteContacts.isEmpty()) "no directory loaded" else "showing last loaded contacts"
                }
                rebuildContactIndex()
                render()
            }
        }
        if (!accepted) {
            remoteLoading = false
            nextRadicaleRefresh = RadicaleRefreshPolicy.afterAttempt(android.os.SystemClock.elapsedRealtime(), false)
            remoteStatus = "Directory worker busy · retry"
            if (!automatic) render()
        }
    }

    private fun loadSpeedDial(slot: Int, expected: String) {
        // Do not call from a shortcut. Require explicit confirmation when replacing a draft.
        if (speedDial.number(slot) != expected) return
        fun load() {
            if (speedDial.number(slot) != expected) return
            enteredNumber = expected
            screen = "keypad"
            render()
        }
        if (enteredNumber.isNotBlank() && enteredNumber != expected) {
            AlertDialog.Builder(this).setTitle("Replace current number?")
                .setMessage("Load speed dial $slot: $expected. No call will be placed.")
                .setPositiveButton("Load") { _, _ -> load() }
                .setNegativeButton("Cancel", null).show()
        } else load()
    }

    private fun showSpeedDialSlot(slot: Int) {
        val existing = speedDial.number(slot)
        val builder = AlertDialog.Builder(this).setTitle("Speed dial $slot")
        if (existing == null) {
            showSpeedDialEditor(slot)
            return
        }
        builder.setMessage("$existing\nLoad into keypad without placing a call, edit, or remove.")
            .setPositiveButton("Load number") { _, _ -> loadSpeedDial(slot, existing) }
            .setNeutralButton("Edit") { _, _ -> showSpeedDialEditor(slot) }
            .setNegativeButton("Remove") { _, _ ->
                AlertDialog.Builder(this).setTitle("Remove shortcut $slot?")
                    .setPositiveButton("Remove") { _, _ -> speedDial.remove(slot); render() }
                    .setNegativeButton("Cancel", null).show()
            }.show()
    }

    private fun showSpeedDialEditor(slot: Int) {
        val edit = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setSingleLine(true)
            hint = "Full phone number"
            contentDescription = "Speed dial number"
            setText(speedDial.number(slot) ?: "")
        }
        AlertDialog.Builder(this).setTitle("Assign speed dial $slot")
            .setMessage("Saved only on this device. Use 7–15 digits, optionally with a leading +. Loading a shortcut never places a call.")
            .setView(edit)
            .setPositiveButton("Save") { _, _ ->
                if (speedDial.assign(slot, edit.text.toString())) render()
                else showError("Enter a valid full phone number.")
            }.setNegativeButton("Cancel", null).show()
    }

    @Suppress("DEPRECATION")
    private fun offeredAccounts(call: Call): List<PhoneAccountHandle> = runCatching {
        call.details.extras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS)
            ?.distinct().orEmpty()
    }.getOrDefault(emptyList())

    private fun renderTelecomAccountSelection(call: Call, body: LinearLayout) {
        body.addView(label("Choose a calling account", 20f, R.color.text_main, true))
        body.addView(label("Android requested account selection for this call. The choice is not saved as your default.", 14f, R.color.text_soft))
        val accounts = offeredAccounts(call)
        val labels = simChoices().associate { it.handle to it.label }
        if (accounts.isEmpty()) body.addView(label("Android has not supplied available accounts. Cancel and retry.", 14f, R.color.text_soft))
        accounts.forEachIndexed { index, account ->
            body.addView(action(labels[account] ?: "Android account ${index + 1}", R.color.surface_tonal, R.color.text_main) {
                if (CallSession.foreground() === call && call.state == Call.STATE_SELECT_PHONE_ACCOUNT &&
                    account in offeredAccounts(call)) {
                    runCatching { call.phoneAccountSelected(account, false) }
                        .onFailure { showError("Android could not select this account.") }
                } else showError("The call or selected account is no longer available.")
            })
        }
        body.addView(action("Cancel call", R.color.negative, R.color.on_negative) {
            if (CallSession.foreground() === call && call.state == Call.STATE_SELECT_PHONE_ACCOUNT) call.disconnect()
        })
    }

    private fun emergencyStatus(number: String): Boolean? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching { getSystemService(TelephonyManager::class.java)?.isEmergencyNumber(number) }.getOrNull()
    }

    private fun missingSimPermissions(): List<String> = buildList {
        if (!allowed(Manifest.permission.READ_PHONE_STATE)) add(Manifest.permission.READ_PHONE_STATE)
        if (SimSelectionPolicy.requiresPhoneNumbersPermission(Build.VERSION.SDK_INT) &&
            !allowed(Manifest.permission.READ_PHONE_NUMBERS)) add(Manifest.permission.READ_PHONE_NUMBERS)
    }

    private fun simChoices(): List<SimChoice> {
        if (missingSimPermissions().isNotEmpty()) return emptyList()
        val telecom = getSystemService(TelecomManager::class.java) ?: return emptyList()
        return (SimAccounts.lookup(telecom) as? SimLookup.Available)?.choices.orEmpty()
    }

    private fun requireSimAccess(): Boolean {
        val missing = missingSimPermissions()
        if (missing.isEmpty()) return true
        AlertDialog.Builder(this).setTitle("Optional SIM account access")
            .setMessage("Android requires phone state access and, on Android 12+, phone-number permission to inspect SIM account details. Dialer does not read your own telephone number. Normal Call does not require these optional features.")
            .setPositiveButton("Continue") { _, _ -> requestPermissions(missing.toTypedArray(), 205) }
            .setNegativeButton("Cancel", null).show()
        return false
    }

    private fun simChoicesForUser(): List<SimChoice>? {
        val telecom = getSystemService(TelecomManager::class.java)
        if (telecom == null) { showError("Android Telecom is unavailable on this device."); return null }
        return when (val result = SimAccounts.lookup(telecom)) {
            is SimLookup.Available -> result.choices
            SimLookup.Denied -> { showError("Android denied SIM account access. Check optional permissions in Calling settings. Regular Call uses Android routing."); null }
            SimLookup.Unavailable -> { showError("Android could not read SIM accounts. Try again or use your current Phone app."); null }
        }
    }

    private fun chooseSimForCall() {
        val number = PhoneMatcher.cleanNumber(enteredNumber)
        if (number == null) { showError("Enter a telephone number before choosing a SIM."); return }
        if (!SimSelectionPolicy.mayChoose(number, emergencyStatus(number))) {
            showError("SIM selection is available only for confirmed non-emergency full telephone numbers on Android 10+. Use the regular Call button for Android-managed routing.")
            return
        }
        if (!requireSimAccess()) return
        val choices = simChoicesForUser() ?: return
        if (choices.isEmpty()) { showError("Android returned no enabled cellular accounts. Check SIM settings or use regular Call for Android routing."); return }
        AlertDialog.Builder(this).setTitle("Call $number using")
            .setItems(choices.map { it.label }.toTypedArray()) { _, index ->
                if (PhoneMatcher.cleanNumber(enteredNumber) != number || !SimSelectionPolicy.mayChoose(number, emergencyStatus(number))) {
                    showError("Call target changed or is not eligible. No call placed.")
                } else if (simChoices().none { it.handle == choices[index].handle }) {
                    showError("The selected cellular account is no longer available. No call placed.")
                } else placeCall(choices[index].handle)
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showVoicemail() {
        if (!requireSimAccess()) return
        val choices = simChoicesForUser() ?: return
        if (choices.isEmpty()) { showError("Android returned no enabled cellular accounts for voicemail. Use your current Phone app to check carrier voicemail."); return }
        val telecom = getSystemService(TelecomManager::class.java) ?: return
        AlertDialog.Builder(this).setTitle("Carrier voicemail")
            .setItems(choices.map { it.label }.toTypedArray()) { _, index ->
                val choice = choices[index]
                val number = if (simChoices().any { it.handle == choice.handle }) SimAccounts.voicemail(telecom, choice.handle) else null
                if (number == null) showError("Android did not provide a usable voicemail number for this account.")
                else AlertDialog.Builder(this).setTitle("Load carrier voicemail?")
                    .setMessage("$number · ${choice.label}\nThis replaces the keypad draft, but does not call. Use Call using SIM if eligible, or regular Call for Android-managed routing.")
                    .setPositiveButton("Load number") { _, _ ->
                        enteredNumber = number
                        screen = "keypad"
                        render()
                    }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun queryContacts(): List<Contact> {
        if (!allowed(Manifest.permission.READ_CONTACTS)) return emptyList()
        contacts?.let { return it }
        if (!contactsLoading) {
            contactsLoading = true
            val generation = contactsGeneration.next()
            val signal = CancellationSignal()
            contactsCancellation = signal
            val accepted = providerExecutor.post {
                val list = mutableListOf<Contact>()
                var failed = false
                try {
                    val cursor = contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                            ContactsContract.CommonDataKinds.Phone.TYPE,
                            ContactsContract.CommonDataKinds.Phone.LABEL),
                        null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC",
                        signal
                    )
                    list.addAll(SnapshotCursorReader.read(cursor, signal, 1500) { row ->
                        val number = row.getString(1).orEmpty()
                        val id = row.getLong(2)
                        if (number.isNotBlank() && id > 0L)
                            Contact(row.getString(0).orEmpty().ifBlank { number }, number, id,
                                label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(resources, row.getInt(3), row.getString(4))?.toString().orEmpty().take(40))
                        else null
                    })
                } catch (_: RuntimeException) {
                    // Do not present a partly populated result as complete if
                    // an OEM provider fails during cursor iteration.
                    list.clear()
                    failed = true
                }
                val nameIndex = if (failed) emptyMap()
                    else CallerIdentity.index(list.map { it.name to it.number })
                runOnUiThread {
                    if (!contactsGeneration.isCurrent(generation) || isFinishing || isDestroyed) return@runOnUiThread
                    // Permissions can be revoked while the provider query runs.
                    if (!allowed(Manifest.permission.READ_CONTACTS)) {
                        contacts = emptyList()
                        callerNameIndex = emptyMap()
                        contactsFailed = false
                    } else {
                        contacts = list
                        callerNameIndex = nameIndex
                        contactsFailed = failed
                    }
                    rebuildContactIndex()
                    contactsCancellation = null
                    contactsLoading = false
                    render()
                }
            }
            if (!accepted) {
                // Never run provider reads on the UI thread when an OEM provider
                // hangs. Let the user retry after the bounded queue drains.
                contactsCancellation?.cancel()
                contactsCancellation = null
                contacts = emptyList()
                callerNameIndex = emptyMap()
                rebuildContactIndex()
                contactsLoading = false
                contactsFailed = true
            }
        }
        return staleContacts.orEmpty()
    }

    private fun queryRecentCalls(): List<Recent> {
        if (!allowed(Manifest.permission.READ_CALL_LOG)) return emptyList()
        recentCalls?.let { return it }
        if (!recentsLoading) {
            recentsLoading = true
            val generation = recentsGeneration.next()
            val signal = CancellationSignal()
            recentsCancellation = signal
            val accepted = providerExecutor.post {
                val list = mutableListOf<Recent>()
                var failed = false
                try {
                    val cursor = contentResolver.query(
                        CallLog.Calls.CONTENT_URI,
                        arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE,
                            CallLog.Calls.DATE, CallLog.Calls.DURATION,
                            CallLog.Calls.NUMBER_PRESENTATION),
                        null, null, "${CallLog.Calls.DATE} DESC", signal
                    )
                    list.addAll(SnapshotCursorReader.read(cursor, signal, 150) { row ->
                        Recent(row.getString(0).orEmpty(), row.getInt(1),
                            row.getLong(2), row.getLong(3), row.getInt(4))
                    })
                } catch (_: RuntimeException) {
                    list.clear()
                    failed = true
                }
                runOnUiThread {
                    if (!recentsGeneration.isCurrent(generation) || isFinishing || isDestroyed) return@runOnUiThread
                    if (!allowed(Manifest.permission.READ_CALL_LOG)) {
                        recentCalls = emptyList()
                        recentsFailed = false
                    } else {
                        recentCalls = list
                        recentsFailed = failed
                    }
                    recentsCancellation = null
                    recentsLoading = false
                    render()
                }
            }
            if (!accepted) {
                recentsCancellation?.cancel()
                recentsCancellation = null
                recentCalls = emptyList()
                recentsLoading = false
                recentsFailed = true
            }
        }
        return staleRecents.orEmpty()
    }

    private fun placeCall(account: PhoneAccountHandle? = null) {
        val number = PhoneMatcher.cleanNumber(enteredNumber)
        if (number == null || number == "+") {
            AlertDialog.Builder(this).setMessage("Enter a valid telephone number.").setPositiveButton("OK", null).show()
            return
        }
        val uri = Uri.fromParts("tel", number, null)
        val telecom: TelecomManager? = getSystemService(TelecomManager::class.java)
        if (telecom == null) {
            showError("Android Telecom is unavailable on this device.")
            return
        }
        if (!isDefaultPhone() || !supportsPhoneRole()) {
            offerCurrentPhoneApp(telecom, number, account != null)
            return
        }
        if (!allowed(Manifest.permission.CALL_PHONE)) {
            // Keep the target visible for an explicit retry after permission approval.
            screen = "keypad"
            render()
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 204)
            return
        }
        try {
            // Official Android Telecom path includes platform emergency routing to the
            // preloaded system dialer when appropriate, without app-side guessing.
            val extras = Bundle()
            if (account != null) {
                if (!SimSelectionPolicy.mayChoose(number, emergencyStatus(number)) ||
                    simChoices().none { it.handle == account }) {
                    showError("Selected cellular account or call target is no longer eligible. No call placed.")
                    return
                }
                extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
            }
            telecom.placeCall(uri, extras)
            dialedAt = android.os.SystemClock.elapsedRealtime()
            enteredNumber = "" // Avoid accidental re-dial after returning to keypad.
            screen = "call"
            render()
        } catch (_: SecurityException) {
            screen = "keypad"; render()
            showError("Calling permission was denied by Android. No automatic retry will occur.")
        } catch (_: IllegalArgumentException) {
            screen = "keypad"; render()
            showError("Android could not dial this number.")
        }
    }

    private fun offerCurrentPhoneApp(telecom: TelecomManager, number: String, selectedSim: Boolean) {
        // Never place a call or grant a role on behalf of the user. ACTION_DIAL
        // hands off only a reviewed number to Android's current default package.
        screen = "keypad"
        render()
        val target = CallHandoffPolicy.destination(packageName, telecom.defaultDialerPackage, number)
        val message = if (target == null) "GoreeCloud Dialer cannot handle this call directly. Open your current Phone app manually to dial. No call has been placed."
            else "Open your current Phone app with this number? You must confirm the call there. No call has been placed." +
                if (selectedSim) " Your selected SIM will not be transferred; choose it in that app." else ""
        val dialog = AlertDialog.Builder(this).setTitle("Phone app required")
            .setMessage(message)
            .setNegativeButton("Cancel", null)
        if (supportsPhoneRole()) dialog.setNeutralButton("Choose Phone app") { _, _ -> requestPhoneRole() }
        if (target != null) dialog.setPositiveButton("Open current Phone app") { _, _ ->
            val current = CallHandoffPolicy.destination(packageName, telecom.defaultDialerPackage, number)
            if (current != target || PhoneMatcher.cleanNumber(enteredNumber) != number) {
                showError("The Phone app or number changed. Review the number and try again.")
            } else {
                try {
                    startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).setPackage(target))
                } catch (_: android.content.ActivityNotFoundException) {
                    showError("Your current Phone app could not be opened. Open it directly to dial.")
                } catch (_: SecurityException) {
                    showError("Android blocked the Phone app handoff. Open it directly to dial.")
                }
            }
        }
        dialog.show()
    }

    private fun isDefaultPhone(): Boolean {
        val telecom: TelecomManager? = getSystemService(TelecomManager::class.java)
        return telecom?.defaultDialerPackage == packageName
    }

    private fun supportsPhoneRole(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            return getSystemService(RoleManager::class.java)
                ?.isRoleAvailable(RoleManager.ROLE_DIALER) == true
        }
        return getSystemService(TelecomManager::class.java) != null
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 301) {
            phoneRoleDeclined = !isDefaultPhone()
            if (setup == SetupStep.PhoneApp && isDefaultPhone()) mainActions.setupNext()
            if (::root.isInitialized) render()
        } else if (requestCode == 302) {
            if (quietPending && screeningHeld()) screening.setEnabled(true)
            quietPending = false
            if (::root.isInitialized) render()
        }
    }

    private fun requestPhoneRole() {
        if (!supportsPhoneRole()) {
            showError("Android does not offer a default Phone app role on this device.")
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val roles = getSystemService(RoleManager::class.java)
                    ?: run { showError("Android Phone role service is unavailable."); return }
                if (!roles.isRoleHeld(RoleManager.ROLE_DIALER)) {
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_DIALER), 301)
                } else {
                    startActivity(Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"))
                }
            } else {
                startActivity(Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                    .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName))
            }
        } catch (_: android.content.ActivityNotFoundException) {
            showError("Android Phone app settings could not be opened.")
        } catch (_: SecurityException) {
            showError("Android blocked the Phone app settings request.")
        }
    }

    /** Read-only details are displayed by the user's chosen contact provider. */
    private fun openGoreeCloudContacts() {
        // Launcher handoff only: no account, phone number, URI, credential or extra is sent.
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName("com.goreecloud.contacts.dav", "com.goreecloud.contacts.dav.MainActivity")
        try { startActivity(intent) }
        catch (_: android.content.ActivityNotFoundException) {
            showError("GoreeCloud Contacts is not installed. Install it to change the people in your family book.")
        } catch (_: SecurityException) {
            showError("Android could not open GoreeCloud Contacts.")
        }
    }

    private fun viewContact(id: Long) {
        if (id <= 0L || !allowed(Manifest.permission.READ_CONTACTS)) {
            showError("Contact access is not available.")
            return
        }
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
        try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        catch (_: Exception) { showError("No contacts viewer is available.") }
    }

    /** Contacts edits belong to the user's chosen contact provider, not this app. */
    private fun createContact(number: String?) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            type = ContactsContract.Contacts.CONTENT_TYPE
            if (!number.isNullOrBlank())
                putExtra(ContactsContract.Intents.Insert.PHONE, number)
        }
        try { startActivity(intent) }
        catch (_: Exception) { showError("No compatible contacts editor is available.") }
    }

    private fun openSms(number: String) {
        try { startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))) }
        catch (_: Exception) { showError("No messaging app is available.") }
    }

    private fun showError(message: String) {
        AlertDialog.Builder(this).setMessage(message).setPositiveButton("OK", null).show()
    }

    private fun allowed(permission: String): Boolean =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun color(id: Int): Int = getColor(id)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
    private fun rounded(colorId: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color(colorId))
            cornerRadius = dp(radius).toFloat()
        }

    private fun spaceChildren(parent: LinearLayout, gap: Int) {
        if (parent.orientation != LinearLayout.VERTICAL) return
        var previous = false
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child.visibility == View.GONE) continue
            val lp = child.layoutParams as? LinearLayout.LayoutParams ?: continue
            if (previous) {
                lp.topMargin = maxOf(lp.topMargin, dp(gap))
                child.layoutParams = lp
            }
            previous = true
        }
    }

    private fun column(gap: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val pad = dp(gap)
        setPadding(pad, pad, pad, pad)
    }

    private fun label(value: String, size: Float, colorId: Int, strong: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color(colorId))
            if (strong) setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(3))
        }

    private fun action(value: String, backgroundColor: Int, foregroundColor: Int, onClick: () -> Unit) =
        Button(this).apply {
            text = value
            isAllCaps = false
            textSize = 14f
            setTextColor(color(foregroundColor))
            stateListAnimator = null
            elevation = 0f
            background = RippleDrawable(ColorStateList.valueOf(color(foregroundColor) and 0x00FFFFFF or 0x22000000), rounded(backgroundColor, 14), null)
            minHeight = dp(48)
            minimumHeight = dp(48)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { onClick() }
        }


    private fun styleEditor(edit: EditText) {
        edit.background = android.graphics.drawable.StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), rounded(R.color.surface_tonal, 16).apply {
                setStroke(dp(2), color(R.color.brand))
            })
            addState(intArrayOf(), rounded(R.color.surface_tonal, 16))
        }
        edit.setPadding(dp(14), dp(10), dp(14), dp(10))
        edit.minHeight = dp(48)
        edit.setHintTextColor(color(R.color.text_soft))
    }

    private fun initials(name: String): String =
        name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
            .mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() }.joinToString("").ifBlank { "?" }



    private fun View.topMargin(dpValue: Int) {
        // LayoutParams are assigned on insertion, so the view's translation is
        // only decorative; spacing remains part of the parent layout flow.
        setPadding(paddingLeft, paddingTop + dp(dpValue), paddingRight, paddingBottom)
    }

    companion object {
        private val TABS = setOf("keypad", "recents", "contacts")
        private val MAIN_SCREENS = TABS + setOf("person", "settings")
        private val SETTINGS_PAGES = setOf("calls", "speed", "screening", "privacy", "radicale", "look", "screenshots", "help", "questions")
        private const val GUIDE = "https://github.com/GoreeCloud/dialer#readme"
        /** The private form of GoreeCloud Support. */
        private const val SECURITY = "https://github.com/GoreeCloud/support/security/advisories/new"
        /** Which of the three pages a widget opens. */
        const val EXTRA_TAB = "com.goreecloud.dialer.extra.TAB"
        private const val STATE_SCREEN = "goreecloud.dialer.state.SCREEN"
        private const val STATE_DRAFT = "goreecloud.dialer.state.DRAFT"
        private const val STATE_RECENT_SEARCH = "goreecloud.dialer.state.RECENT_SEARCH"
        private const val STATE_RECENT_FILTER = "goreecloud.dialer.state.RECENT_FILTER"
        private const val STATE_CONTACT_SEARCH = "goreecloud.dialer.state.CONTACT_SEARCH"
        const val EXTRA_CALL_SCREEN = "com.goreecloud.dialer.extra.CALL_SCREEN"
        const val EXTRA_DTMF = "com.goreecloud.dialer.extra.DTMF"
    }
}
