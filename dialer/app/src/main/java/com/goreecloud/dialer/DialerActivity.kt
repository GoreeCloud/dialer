package com.goreecloud.dialer

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.widget.PopupMenu
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.animation.ValueAnimator
import android.os.CancellationSignal
import android.provider.Settings
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.TelecomManager
import android.telecom.PhoneAccountHandle
import android.telephony.TelephonyManager
import android.telecom.VideoProfile
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.WindowCompat
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme
import com.goreecloud.ui.material3.GoreeAccent

/**
 * Native Android UI with a persistent floating bottom dock.
 * Optional Radicale reads use the HTTPS server the person enters; no contact uploads.
 */
class DialerActivity : ComponentActivity() {
    private lateinit var root: LinearLayout
    private var screen = "keypad"
    private var settingsSection = ""
    private var phoneRoleDeclined = false
    private var radicaleReturnScreen = "settings"
    private var showCallOverview = false
    private var enteredNumber = ""
    private var contactFilter = ""
    private var favoritesOnly = false
    private var contactLetter: String? = null
    private var contactLimit = ContactNavigation.PAGE
    // Remote profile navigation is intentionally memory-only; do not serialize vCards.
    private var selectedProfile: Contact? = null
    private val favorites by lazy { FavoritesStore(applicationContext) }
    private val screening by lazy { LocalScreeningStore(applicationContext) }
    private val speedDial by lazy { SpeedDialStore(applicationContext) }
    private var recentSearch = ""
    private var recentFilter = "All"
    private var openDtmfOnNextRender = false
    private val callLook by lazy { CallLook(applicationContext) }
    /** One call screen for the life of a call; new call states only change what it shows. */
    private val callUi = CallUi()
    private var callHost: ComposeView? = null
    private var callUiToken: String? = null
    private var fullBleed = false
    private val toneHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingToneStop: Runnable? = null
    private var dialedAt = 0L
    // Android providers may be slow. Never run Contacts/CallLog queries during a
    // frame. A single bounded worker serializes access and generations discard
    // callbacks from permission changes, Activity recreation, or stale reads.
    private val providerExecutor = BoundedProviderWorker()
    /** Update only current keypad matches without tearing down a focused editor. */
    private var refreshKeypadSuggestions: (() -> Unit)? = null
    private var refreshRecentIdentities: (() -> Unit)? = null
    private var contacts: List<Contact>? = null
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
        val source: EmbeddedContactPhoto? = null)
    private data class Recent(val number: String, val type: Int, val whenMs: Long,
        val seconds: Long, val presentation: Int) {
        fun visibleNumber(): String =
            if (presentation == CallLog.Calls.PRESENTATION_ALLOWED) number else ""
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
            settingsSection = savedInstanceState.getString("settings_section", "").takeIf { it in listOf("calls", "phone", "screening", "permissions", "privacy", "radicale") } ?: ""
            radicaleReturnScreen = savedInstanceState.getString("radicale_return", "settings").takeIf { it == "contacts" } ?: "settings"
            showCallOverview = savedInstanceState.getBoolean("call_overview", false)
            enteredNumber = savedInstanceState.getString(STATE_DRAFT, "")
            recentSearch = savedInstanceState.getString(STATE_RECENT_SEARCH, "")
            recentFilter = savedInstanceState.getString(STATE_RECENT_FILTER, "All")
            contactFilter = savedInstanceState.getString(STATE_CONTACT_SEARCH, "")
            favoritesOnly = savedInstanceState.getBoolean(STATE_FAVORITES_ONLY, false)
            if (screen == "call" && CallSession.foreground() == null) screen = "keypad"
            // Incoming Telecom intents still take precedence over a saved tab.
            if (intent?.getBooleanExtra(EXTRA_CALL_SCREEN, false) == true) readIntent(intent)
        } else readIntent(intent)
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
                if (fullBleed) view.setPadding(0, 0, 0, 0) else view.setPadding(0, top, 0, bottom)
                insets
            }
        }
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (screen == "call" && callUi.soundOpen) {
                    callUi.soundOpen = false
                } else if (screen == "call" && callUi.keypad) {
                    callUi.keypad = false; callUi.typed = ""
                } else if (screen == "call" && CallSession.foreground()?.state.let { it != null && it != Call.STATE_RINGING }) {
                    // The call goes on; the keypad offers the way back to it.
                    screen = "keypad"; render()
                } else if (screen == "profile") {
                    screen = "contacts"; selectedProfile = null; render()
                } else if (screen == "settings" && settingsSection == "radicale") {
                    leaveRadicaleSettings()
                } else if (screen == "settings" && settingsSection.isNotEmpty()) {
                    settingsSection = ""
                    render()
                } else {
                    isEnabled = false
                    try { onBackPressedDispatcher.onBackPressed() } finally { isEnabled = true }
                }
            }
        })
        render()
        restoreRadicale()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Android-managed Activity state only; not SharedPreferences, backup,
        // analytics or network. Restore partial keypad edits across rotation.
        outState.putString(STATE_SCREEN, if (screen == "profile") "contacts" else screen)
        outState.putString("settings_section", settingsSection)
        outState.putString("radicale_return", radicaleReturnScreen)
        outState.putBoolean("call_overview", showCallOverview)
        outState.putString(STATE_DRAFT, enteredNumber)
        outState.putString(STATE_RECENT_SEARCH, recentSearch)
        outState.putString(STATE_RECENT_FILTER, recentFilter)
        outState.putString(STATE_CONTACT_SEARCH, contactFilter)
        outState.putBoolean(STATE_FAVORITES_ONLY, favoritesOnly)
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
        } else {
            // ACTION_DIAL is exported; a caller can supply URI fragments,
            // controls, or an overlong input. Never put unvalidated external
            // data into the keypad, Activity state, or contact matching.
            val externalNumber = ExternalDialIntentPolicy.normalizedNumber(
                intent?.action, intent?.data?.scheme, intent?.data?.schemeSpecificPart,
            )
            if (externalNumber != null) {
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
        syncHandler.removeCallbacks(syncTick)
        syncHandler.postDelayed(syncTick, 5000L)
    }

    override fun onPause() {
        resumedForSync = false
        syncHandler.removeCallbacks(syncTick)
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        invalidateProviderCaches()
        render()
    }

    override fun onDestroy() {
        // Invalidate callbacks before stopping work; never post into a dead UI.
        invalidateProviderCaches()
        refreshKeypadSuggestions = null
        refreshRecentIdentities = null
        resumedForSync = false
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
        super.onDestroy()
    }

    private fun invalidateProviderCaches() {
        contactsCancellation?.cancel()
        recentsCancellation?.cancel()
        contactsCancellation = null
        recentsCancellation = null
        contactsGeneration.invalidate()
        recentsGeneration.invalidate()
        contacts = null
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
        // Do not retain closures pointing at detached views after navigation.
        refreshKeypadSuggestions = null
        refreshRecentIdentities = null
        if (screen != "profile") selectedProfile = null
        if (screen == "profile" && selectedProfile == null) screen = "contacts"
        val live = CallSession.foreground()
        if (screen == "call" && live != null && live.state != Call.STATE_SELECT_PHONE_ACCOUNT) {
            showCallScreen(live)
            return
        }
        leaveCallScreen()
        root.removeAllViews()
        val largeText = resources.configuration.fontScale >= 1.3f
        val header = column(0).apply { setPadding(dp(20), dp(8), dp(20), dp(10)) }
        val heading = when (screen) {
            "recents" -> "Recents"
            "contacts" -> "Contacts"
            "settings" -> "Settings"
            "call" -> "Phone call"
            "profile" -> "Contact profile"
            else -> "Dialer"
        }
        header.addView(label("GoreeCloud", 11f, R.color.brand, true))
        header.addView(label(heading, if (largeText) 22f else 26f, R.color.text_main, true))
        if (screen == "keypad") header.addView(label("Private by default · Android calling", 11f, R.color.text_soft))
        if (CallSession.foreground() != null && screen != "call") {
            header.addView(action("Return to active call", R.color.surface_tonal, R.color.text_main) {
                screen = "call"; render()
            }.apply { topMargin(14) })
        }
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
        when (screen) {
            "call" -> renderCall(body)
            "recents" -> renderRecents(body)
            "contacts" -> renderContacts(body)
            "profile" -> renderRemoteProfile(body)
            "settings" -> renderSettings(body)
            else -> renderKeypad(body)
        }
        if (screen == "keypad") {
            body.addView(label("Emergency routing is managed by Android.", 11f, R.color.text_soft).apply { gravity = Gravity.CENTER })
            body.gravity = Gravity.TOP
        }
        spaceChildren(body, if (screen == "keypad") 8 else 10)
        // Keep calling controls outside the weighted scroll body so large text
        // and secondary actions cannot push the primary call action off-screen.
        if (screen == "keypad") addCallBar(root)
        if (screen != "call" && screen != "profile") addDock()
        else if (screen == "call") body.addView(action("Back to keypad", R.color.surface_tonal, R.color.text_main) {
            screen = "keypad"; render()
        }.apply { topMargin(12) })
    }

    private fun renderKeypad(body: LinearLayout) {
        // All heights are logical dp, but text sizes use sp. Increase tile
        // height as Android fontScale grows so screen readers and large-font
        // users are not served a visibly clipped keypad.
        val scale = resources.configuration.fontScale.coerceIn(1f, 3f)
        val inputHeight = dp(maxOf(64, (60f * scale).toInt()))
        body.addView(label("Call a number", 13f, R.color.text_soft, true))
        val numberEdit = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            imeOptions = EditorInfo.IME_ACTION_GO
            setSingleLine(true)
            textSize = 24f
            styleEditor(this)
            setTextColor(color(R.color.text_main))
            hint = "Phone number"
            contentDescription = "Phone number"
            setText(enteredNumber)
            setSelection(text.length)
            setOnEditorActionListener { _, actionId, event ->
                // Focus navigation and incidental hardware key events must not place calls.
                if (actionId == EditorInfo.IME_ACTION_GO && event == null) {
                    placeCall(); true
                } else false
            }
        }
        val numberRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        numberRow.addView(numberEdit, LinearLayout.LayoutParams(0, inputHeight, 1f))
        val delete = action("⌫", R.color.surface_tonal, R.color.text_main) {
            val cursor = numberEdit.selectionStart
            if (cursor > 0) numberEdit.text.delete(cursor - 1, cursor)
        }.apply {
            textSize = 24f
            contentDescription = "Delete previous digit. Long press to clear number"
            setOnLongClickListener { numberEdit.text.clear(); true }
        }
        numberRow.addView(delete, LinearLayout.LayoutParams(dp(52), inputHeight).apply { marginStart = dp(6) })
        body.addView(numberRow)
        val suggestions = column(0)
        fun updateMatches() {
            suggestions.removeAllViews()
            suggestions.visibility = View.GONE
            if (enteredNumber.filter { it.isDigit() }.length < 2) return
            val saved = favorites.all()
            val found = availableContacts()
                .asSequence()
                .filter { it.number.isNotBlank() && PhoneMatcher.matches(enteredNumber, it.name, it.number) }
                .sortedByDescending { it.remote?.favorite == true || it.id.toString() in saved }
                .take(3).toList()
            suggestions.visibility = if (found.isEmpty()) View.GONE else View.VISIBLE
            found.forEach { contact ->
                suggestions.addView(action("${contact.name} · ${contact.number}", R.color.surface_tonal, R.color.text_main) {
                    enteredNumber = contact.number
                    numberEdit.setText(enteredNumber)
                    numberEdit.setSelection(numberEdit.length())
                })
            }
        }
        numberEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                enteredNumber = s?.toString().orEmpty()
                updateMatches()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        body.addView(suggestions)
        refreshKeypadSuggestions = {
            if (screen == "keypad" && suggestions.parent != null) updateMatches()
        }
        updateMatches()
        val keypad = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                GoreeCloudExpressiveTheme(
                    accent = GoreeAccent.Lagoon,
                    dynamicWallpaperColors = false,
                    reduceMotion = !ValueAnimator.areAnimatorsEnabled()
                ) {
                    DialerKeypad(
                        assignedSlots = speedDial.entries().keys,
                        onSpeedDial = { slot -> speedDial.number(slot)?.let { loadSpeedDial(slot, it) } },
                        onDigit = { digit -> numberEdit.text.insert(numberEdit.selectionStart.coerceAtLeast(0), digit) }
                    )
                }
            }
        }
        body.addView(keypad, LinearLayout.LayoutParams(-1, -2))
        val shortcuts = LinearLayout(this).apply {
            orientation = if (resources.configuration.fontScale >= 1.3f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        }
        listOf<Pair<String, () -> Unit>>("Speed dial" to { showSpeedDial() },
            "Favorites" to { favoritesOnly = true; contactFilter = ""; contactLetter = null
                contactBookFilter = null; contactLimit = ContactNavigation.PAGE; screen = "contacts"; render() },
            "Voicemail" to { showVoicemail() }).forEach { (title, callback) ->
            shortcuts.addView(compactAction(title, false, callback),
                if (shortcuts.orientation == LinearLayout.VERTICAL) LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) }
                else LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) })
        }
        body.addView(shortcuts)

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
        if (callHost?.parent === root) return
        fullBleed = true
        root.removeAllViews()
        root.requestApplyInsets()
        val host = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                GoreeCloudExpressiveTheme(accent = GoreeAccent.Lagoon, dynamicWallpaperColors = false,
                    reduceMotion = !ValueAnimator.areAnimatorsEnabled()) { CallScreen(callUi, callActions, ::systemBarIcons) }
            }
        }
        callHost = host
        root.addView(host, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun nightMode(): Boolean = resources.configuration.uiMode and
        android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun systemBarIcons(dark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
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
            person != null -> listOfNotNull(face?.label?.takeIf { it.isNotBlank() }, written.takeIf { it.isNotBlank() }).joinToString(" · ")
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
                merge, resumeOther || swapGroup)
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
            initials = person?.let(::initials), photo = face?.image, fullPhoto = callLook.fullPhoto,
            locked = !unlocked, hidden = hidden, connectedAt = call.details.connectTimeMillis, muted = muted,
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
        override fun answer() { current()?.takeIf { it.state == Call.STATE_RINGING }?.answer(VideoProfile.STATE_AUDIO_ONLY) }
        override fun decline() { current()?.takeIf { it.state == Call.STATE_RINGING }?.reject(false, null) }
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
            Triple(CallAudioState.ROUTE_SPEAKER, SoundKind.Speaker, "Speaker" to ""),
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
                android.telecom.CallEndpoint.TYPE_SPEAKER -> Triple(SoundKind.Speaker, "Speaker", "")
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

    private fun renderRecents(body: LinearLayout) {

        if (!allowed(Manifest.permission.READ_CALL_LOG)) {
            permissionCard(body, "Call history is only read with your permission.", Manifest.permission.READ_CALL_LOG, 202)
            return
        }
        val calls = queryRecentCalls()
        if (recentCalls == null) {
            body.addView(label("Loading recent calls from this device…", 15f, R.color.text_soft))
            return
        }
        if (recentsFailed) {
            body.addView(label("Android could not read call history. No call records were changed.",
                14f, R.color.text_soft))
            body.addView(action("Retry call history", R.color.surface_tonal, R.color.text_main) {
                retryRecentsRead()
            })
        }

        val recentControls = LinearLayout(this).apply {
            orientation = if (resources.configuration.fontScale >= 1.3f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        }
        if (!recentsFailed) {
            val overviewButton = action(if (showCallOverview) "Hide call overview" else "Call overview · ${calls.size} records",
                R.color.surface_tonal, R.color.text_main) {
                showCallOverview = !showCallOverview
                render()
            }
            recentControls.addView(overviewButton, controlParams(recentControls, true))
        }
        if (!recentsFailed && showCallOverview) {
            val summary = ComposeView(this).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent {
                    GoreeCloudExpressiveTheme(accent = GoreeAccent.Lagoon,
                        dynamicWallpaperColors = false, reduceMotion = !ValueAnimator.areAnimatorsEnabled()) {
                        RecentInsightsPanel(RecentInsights.from(calls.map { it.type }))
                    }
                }
            }
            body.addView(summary, LinearLayout.LayoutParams(-1, -2))
        }
        if (allowed(Manifest.permission.READ_CONTACTS)) queryContacts()
        val options = listOf("All", "Missed", "Incoming", "Outgoing", "Declined", "Blocked")
        val filter = action("Filter: $recentFilter", R.color.surface_tonal, R.color.text_main) {
            AlertDialog.Builder(this).setTitle("Filter calls")
                .setSingleChoiceItems(options.toTypedArray(), options.indexOf(recentFilter)) { dialog, index ->
                    recentFilter = options[index]; dialog.dismiss(); render()
                }.setNegativeButton("Cancel", null).show()
        }
        recentControls.addView(filter, controlParams(recentControls, false))
        body.addView(recentControls)
        val search = EditText(this).apply {
            styleEditor(this)
            hint = "Search calls"
            contentDescription = "Search recent calls"
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            setTextColor(color(R.color.text_main))
            setText(recentSearch)
            setSelection(text.length)
        }
        body.addView(search)
        val results = column(8).apply { setPadding(0, 0, 0, 0) }
        body.addView(results)
        fun filteredCalls(): List<Recent> = calls.asSequence()
            .filter { entry ->
                when (recentFilter) {
                    "Missed" -> entry.type == CallLog.Calls.MISSED_TYPE
                    "Incoming" -> entry.type == CallLog.Calls.INCOMING_TYPE
                    "Outgoing" -> entry.type == CallLog.Calls.OUTGOING_TYPE
                    "Declined" -> entry.type == CallLog.Calls.REJECTED_TYPE
                    "Blocked" -> entry.type == CallLog.Calls.BLOCKED_TYPE
                    else -> true
                }
            }
            .filter { entry ->
                val term = recentSearch.trim()
                val visible = entry.visibleNumber()
                term.isEmpty() || (visible.isNotBlank() &&
                    (visible.contains(term, ignoreCase = true) ||
                        localCallerName(visible)?.contains(term, ignoreCase = true) == true))
            }
            .take(60)
            .toList()
        fun fillResults() {
            results.removeAllViews()
            val filtered = filteredCalls()
            if (filtered.isEmpty()) {
                results.addView(emptyState(R.drawable.nav_recents,
                    if (calls.isEmpty()) "No recent calls" else "No matching recent calls",
                    if (calls.isEmpty()) "Calls recorded by Android will appear here." else "Try another search or call filter."))
            }
            val grouped = RecentGrouping.group(filtered) { entry ->
                SpeedDialPolicy.number(entry.visibleNumber())?.let { number ->
                    val day = java.time.Instant.ofEpochMilli(entry.whenMs)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
                    RecentGrouping.Key(number, entry.type, day)
                }
            }
            grouped.forEach { group ->
                val entry = group.first()
                val kind = when (entry.type) {
                    CallLog.Calls.MISSED_TYPE -> "Missed"
                    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                    CallLog.Calls.INCOMING_TYPE -> "Incoming"
                    CallLog.Calls.REJECTED_TYPE -> "Declined"
                    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
                    else -> "Call"
                }
                val visible = entry.visibleNumber()
                val number = visible.ifBlank { "Private or unknown" }
                val name = localCallerName(visible)
                val duration = if (entry.seconds > 0) DateUtils.formatElapsedTime(entry.seconds) else "Not connected"
                val count = if (group.size > 1) " · ${group.size} calls" else ""
                val subtitle = listOfNotNull(name?.let { number }, "$kind$count · ${DateUtils.getRelativeTimeSpanString(entry.whenMs)} · $duration").joinToString("\n")
                val choices = mutableListOf<Pair<String, () -> Unit>>()
                if (group.size > 1) choices.add("View ${group.size} call records" to {
                    AlertDialog.Builder(this).setTitle("Call records")
                        .setItems(group.map { record ->
                            val time = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(record.whenMs))
                            val elapsed = if (record.seconds > 0) DateUtils.formatElapsedTime(record.seconds) else "Not connected"
                            "$time · $elapsed"
                        }.toTypedArray(), null).setPositiveButton("Close", null).show()
                })
                if (visible.isNotBlank()) {
                    choices.add("Message" to { openSms(visible) })
                    choices.add("Add to contacts" to { createContact(visible) })
                }
                results.addView(personRow(name ?: number, subtitle, name?.let(::initials) ?: when (entry.type) {
                    CallLog.Calls.MISSED_TYPE -> "↙"
                    CallLog.Calls.OUTGOING_TYPE -> "↗"
                    else -> "↙"
                }, if (entry.type == CallLog.Calls.MISSED_TYPE) R.color.negative else R.color.brand,
                    if (visible.isNotBlank()) ({ enteredNumber = visible; placeCall() }) else null, choices, callerPhoto(visible)))
                results.addView(separator())
            }
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                recentSearch = s?.toString().orEmpty()
                fillResults()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        fillResults()
        refreshRecentIdentities = { if (screen == "recents" && results.parent != null) fillResults() }
    }

    private fun renderContacts(body: LinearLayout) {
        val all = availableContacts()
        val books = all.mapNotNull { it.remote }.filter { it.bookId.isNotBlank() }
            .distinctBy { it.bookId }.sortedBy { it.bookName.lowercase(java.util.Locale.ROOT) }
        if (contactBookFilter != null && contactBookFilter != "" && books.none { it.bookId == contactBookFilter }) contactBookFilter = null
        val bookTitle = when (contactBookFilter) {
            null -> "All sources"
            "" -> "Android contacts"
            else -> books.firstOrNull { it.bookId == contactBookFilter }?.bookName ?: "All sources"
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val viewTitle = if (favoritesOnly) "Favorites" else "All contacts"
        toolbar.addView(compactAction("$viewTitle ▾", false) {
            AlertDialog.Builder(this).setTitle("Contact view")
                .setSingleChoiceItems(arrayOf("All contacts", "Favorites"), if (favoritesOnly) 1 else 0) { dialog, index ->
                    favoritesOnly = index == 1
                    contactLetter = null; contactLimit = ContactNavigation.PAGE
                    dialog.dismiss(); render()
                }.setNegativeButton("Cancel", null).show()
        }.apply {
            contentDescription = "Contact view, $viewTitle selected"
            minimumWidth = 0
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        toolbar.addView(compactAction("+", true) { createContact(null) }.apply {
            contentDescription = "Create contact"
            minWidth = 0; minimumWidth = 0
            textSize = 22f
            setPadding(0, 0, 0, 0)
        }, LinearLayout.LayoutParams(dp(48), -2).apply { marginEnd = dp(6) })
        val more = compactAction("⋮", false) {}.apply {
            contentDescription = "More contact actions"
            minWidth = 0; minimumWidth = 0
            textSize = 22f
            setPadding(0, 0, 0, 0)
            setOnClickListener { anchor ->
                PopupMenu(this@DialerActivity, anchor).apply {
                    menu.add(0, 0, 0, "Open GoreeCloud Contacts")
                    if (remoteContacts.isNotEmpty()) menu.add(0, 1, 1, "Address book: $bookTitle")
                    setOnMenuItemClickListener { item ->
                        when (item.itemId) {
                            0 -> { openGoreeCloudContacts(); true }
                            1 -> {
                                val ids = listOf<String?>(null, "") + books.map { it.bookId }
                                val labels = listOf("All sources", "Android contacts") + books.map { it.bookName + " · Radicale" }
                                AlertDialog.Builder(this@DialerActivity).setTitle("Show contacts from")
                                    .setSingleChoiceItems(labels.toTypedArray(), ids.indexOf(contactBookFilter)) { dialog, index ->
                                        contactBookFilter = ids[index]; contactLetter = null; contactLimit = ContactNavigation.PAGE
                                        dialog.dismiss(); render()
                                    }.setNegativeButton("Cancel", null).show()
                                true
                            }
                            else -> false
                        }
                    }
                }.show()
            }
        }
        toolbar.addView(more, LinearLayout.LayoutParams(dp(48), -2))
        body.addView(toolbar)
        if (remoteContacts.isNotEmpty() && contactBookFilter != null) {
            body.addView(label("Source: $bookTitle", 12f, R.color.text_soft))
        }
        if (!allowed(Manifest.permission.READ_CONTACTS)) {
            permissionCard(body,
                "Contacts stay on your device. Allow access to search and call Android contacts, or connect Radicale in Settings.",
                Manifest.permission.READ_CONTACTS, 201)
        }
        if (allowed(Manifest.permission.READ_CONTACTS) && contacts == null) {
            body.addView(label("Loading Android contacts…", 15f, R.color.text_soft))
        }
        if (contactsFailed) {
            body.addView(label("Android could not read contacts. Your contacts were not changed.",
                14f, R.color.text_soft))
            body.addView(action("Retry contacts", R.color.surface_tonal, R.color.text_main) {
                retryContactsRead()
            })
        }

        val search = EditText(this).apply {
            styleEditor(this)
            hint = "Search contacts"
            contentDescription = "Search contacts"
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            setTextColor(color(R.color.text_main))
            setText(contactFilter)
            setSelection(text.length)
        }
        val alphabet = compactAction("A–Z · All", false) {}
        val searchRow = LinearLayout(this).apply {
            orientation = if (resources.configuration.fontScale >= 1.3f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        searchRow.addView(search, controlParams(searchRow, true))
        alphabet.minWidth = 0; alphabet.minimumWidth = 0
        searchRow.addView(alphabet, if (searchRow.orientation == LinearLayout.VERTICAL) controlParams(searchRow, false)
            else LinearLayout.LayoutParams(-2, -2))
        body.addView(searchRow)
        val results = column(8).apply { setPadding(0, 0, 0, 0) }
        body.addView(results)
        fun fillResults() {
            results.removeAllViews()
            val term = contactFilter.trim()
            val saved = favorites.all()
            val currentContacts = availableContacts()
            val localGroups = currentContacts.filter { it.remote == null && it.id >= 0 }.groupBy { it.id }
            val localProfiles = localGroups.mapNotNull { (id, entries) ->
                val name = entries.map { it.name }.distinct().singleOrNull()
                if (name == null) null else id to ContactReconciliation.Profile(name, entries.map { it.number })
            }.toMap()
            val remoteProfiles = currentContacts.filter { it.remote != null }
                .distinctBy { it.remote to it.photo }
            val links = if (contactBookFilter == null && contacts != null && !contactsFailed && !contactsLoading && localGroups.values.sumOf { it.size } < 1500) ContactReconciliation.links(localProfiles,
                remoteProfiles.map { ContactReconciliation.Profile(it.name, it.remote!!.phones) }) else emptyMap()
            val linked = links.map { (index, id) -> (remoteProfiles[index].remote to remoteProfiles[index].photo) to id }.toMap()
            val hiddenLocal = links.values.toSet()
            val matching = currentContacts.asSequence()
                .filter { it.remote != null || it.id !in hiddenLocal }
                .filter { RadicaleBrowser.visible(contactBookFilter, it.remote) }
                .filter { !favoritesOnly || it.remote?.favorite == true || it.id.toString() in saved ||
                    linked[it.remote to it.photo]?.toString() in saved }
                .filter { entry ->
                    term.isEmpty() || entry.name.contains(term, ignoreCase = true) ||
                        entry.number.contains(term, ignoreCase = true) ||
                        entry.remote?.let { RadicaleBrowser.matches(it, term) } == true ||
                        (term.all(Char::isDigit) && PhoneMatcher.matches(term, entry.name, entry.number))
                }.distinctBy { entry -> entry.remote?.let { it to entry.photo } ?: (entry.id to entry.number) }
                .sortedWith(compareBy<Contact> { ContactNavigation.section(it.name) == "#" }
                    .thenBy { ContactNavigation.section(it.name) }.thenBy { it.name.lowercase(java.util.Locale.ROOT) })
                .toList()
            val letters = ContactNavigation.sections(matching.map { it.name })
            if (contactLetter != null && letters.none { it == contactLetter }) contactLetter = null
            alphabet.text = "A–Z · " + (contactLetter ?: "All")
            alphabet.isEnabled = letters.isNotEmpty()
            alphabet.setOnClickListener {
                val choices = listOf<String?>(null) + letters
                AlertDialog.Builder(this).setTitle("Jump to letter")
                    .setSingleChoiceItems(choices.map { it ?: "All contacts" }.toTypedArray(), choices.indexOf(contactLetter)) { dialog, index ->
                        contactLetter = choices[index]; contactLimit = ContactNavigation.PAGE; dialog.dismiss(); fillResults()
                    }.setNegativeButton("Cancel", null).show()
            }
            val eligible = matching.filter { contactLetter == null || ContactNavigation.section(it.name) == contactLetter }
            val found = eligible.take(contactLimit)
            if (found.isEmpty()) {
                results.addView(emptyState(R.drawable.nav_contacts,
                    if (favoritesOnly) "No matching favorites" else "No matching contacts",
                    if (favoritesOnly) "Choose All contacts in the view selector." else "Search another name or connect a contact source in Settings."))
            }
            var lastSection = ""
            found.forEach { entry ->
                val section = ContactNavigation.section(entry.name)
                if (section != lastSection) {
                    results.addView(label(section, 13f, R.color.brand, true).apply { topMargin(8) })
                    lastSection = section
                }
                val linkedId = linked[entry.remote to entry.photo]
                val selected = entry.remote?.favorite == true || entry.id.toString() in saved || linkedId?.toString() in saved
                val options = mutableListOf<Pair<String, () -> Unit>>()
                if (entry.number.isNotBlank()) options.add("Message" to {
                    if (entry.remote != null) chooseProfileNumber(entry.remote, "Message", ::openSms)
                    else openSms(entry.number)
                })
                if (entry.remote != null) options.add("View Radicale profile" to { showRemoteProfile(entry.remote, entry.photo) })
                else {
                    options.add("View contact details" to { viewContact(entry.id) })
                    options.add((if (selected) "Remove favorite" else "Add favorite") to { favorites.toggle(entry.id); fillResults() })
                }
                if (linkedId != null) options.add("Open linked Android contact" to {
                    if (allowed(Manifest.permission.READ_CONTACTS) && contacts.orEmpty().any { it.id == linkedId }) viewContact(linkedId)
                })
                val numberLabel = if ((entry.remote?.phones?.size ?: 0) > 1) "${entry.remote!!.phones.size} phone numbers" else entry.number.takeIf { it.isNotBlank() }
                val subtitle = listOfNotNull(numberLabel,
                    entry.remote?.organization?.takeIf { it.isNotBlank() },
                    if (entry.remote != null && linkedId == null) "Radicale" else null,
                    if (linkedId != null) "Also on Android" else null,
                    if (selected) "Favorite" else null).joinToString(" · ")
                results.addView(personRow(entry.name, subtitle, initials(entry.name), R.color.brand,
                    if (entry.number.isNotBlank()) ({
                        if (entry.remote != null) chooseProfileNumber(entry.remote, "Call") { enteredNumber = it; placeCall() }
                        else { enteredNumber = entry.number; placeCall() }
                    }) else null, options, entry.photo, onProfile = {
                        if (entry.remote != null) showRemoteProfile(entry.remote, entry.photo) else viewContact(entry.id)
                    }))
                results.addView(separator())
            }
            if (found.isNotEmpty()) results.addView(label("Showing ${found.size} of ${eligible.size} contacts", 12f, R.color.text_soft))
            if (found.size < eligible.size) results.addView(compactAction("Show more contacts", false) {
                contactLimit = ContactNavigation.nextLimit(contactLimit, eligible.size); fillResults()
            })
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                contactFilter = s?.toString().orEmpty()
                contactLetter = null; contactLimit = ContactNavigation.PAGE
                fillResults()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        fillResults()
    }

    private fun renderSettings(body: LinearLayout) {
        if (settingsSection.isEmpty()) {
            val status = if (isDefaultPhone()) "Default Phone app active" else "Default Phone app not selected"
            val info = column(14).apply { background = rounded(R.color.surface, 18) }
            info.addView(label("Phone app", 17f, R.color.text_main, true))
            info.addView(label(status, 13f, R.color.text_soft))
            if (!isDefaultPhone() && supportsPhoneRole()) info.addView(action("Make default Phone app", R.color.brand, R.color.on_brand) { requestPhoneRole() })
            if (!isDefaultPhone()) addRoleGuidance(info)
            spaceChildren(info, 8)
            body.addView(info)
            val categories = column(8).apply { background = rounded(R.color.surface, 18) }
            categories.addView(settingsRow("Radicale contacts", remoteStatus) {
                radicaleReturnScreen = "settings"
                settingsSection = "radicale"; render()
            })
            categories.addView(separator())
            categories.addView(settingsRow("When someone calls", if (callLook.fullPhoto) "Full-screen photo on" else "Full-screen photo off") { settingsSection = "calls"; render() })
            categories.addView(separator())
            categories.addView(settingsRow("Calling", "Speed dial, SIM and voicemail") { settingsSection = "phone"; render() })
            categories.addView(separator())
            categories.addView(settingsRow("Caller ID & screening", if (screening.enabled()) "Local screening enabled" else "Local screening disabled") { settingsSection = "screening"; render() })
            categories.addView(separator())
            categories.addView(settingsRow("Permissions", "Contacts, call history, notifications") { settingsSection = "permissions"; render() })
            categories.addView(separator())
            categories.addView(settingsRow("Privacy & data", "Local data and safety controls") { settingsSection = "privacy"; render() })
            body.addView(categories)
            return
        }
        val back = action("‹  Settings",
            R.color.canvas, R.color.brand) {
            if (settingsSection == "radicale") leaveRadicaleSettings()
            else { settingsSection = ""; render() }
        }
        body.addView(back, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.START })
        when (settingsSection) {
            "calls" -> { renderCallLook(body); return }
            "screening" -> { renderScreeningSettings(body); return }
            "permissions" -> { renderPermissionSettings(body); return }
            "privacy" -> { renderPrivacySettings(body); return }
            "radicale" -> { renderRadicaleSettings(body); return }
        }
        body.addView(label("Calling", 21f, R.color.text_main, true))
        val available = supportsPhoneRole()
        val active = isDefaultPhone()
        val status = column(16).apply { background = rounded(R.color.surface, 20) }
        val title = when {
            !available -> "Phone role is not available on this device"
            active -> "Default Phone app active"
            else -> "Default Phone app not selected"
        }
        status.addView(label(title, 19f, R.color.text_main, true))
        status.addView(label(
            if (!available) "Android does not offer a default Phone app role here. " +
                "Contacts and local UI remain usable, but cellular calling is unavailable."
            else if (active) "Android Telecom can connect incoming and ongoing calls to GoreeCloud Dialer."
            else "Choose GoreeCloud Dialer as your default Phone app to enable call handling.",
            14f, R.color.text_soft
        ))
        if (available) status.addView(action(
            if (active) "Manage default apps" else "Make default Phone app",
            R.color.brand, R.color.on_brand) {
            requestPhoneRole()
        })
        if (!active && available) addRoleGuidance(status)
        spaceChildren(status, 8)
        body.addView(status)
        val callingTools = column(8).apply { background = rounded(R.color.surface, 20) }
        callingTools.addView(settingsRow("Manage speed dial", "Assign keypad shortcuts") { showSpeedDial() })
        callingTools.addView(separator())
        callingTools.addView(settingsRow("Carrier voicemail", "Open carrier voicemail") { showVoicemail() })
        body.addView(callingTools)
        permissionCard(body, "Phone state • optional SIM and carrier voicemail access", Manifest.permission.READ_PHONE_STATE, 205)
        if (SimSelectionPolicy.requiresPhoneNumbersPermission(Build.VERSION.SDK_INT)) {
            permissionCard(body, "Phone numbers • Android requires this for SIM account details; Dialer does not read your own number", Manifest.permission.READ_PHONE_NUMBERS, 206)
        }
    }

    private fun renderCallLook(body: LinearLayout) {
        body.addView(ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                GoreeCloudExpressiveTheme(accent = GoreeAccent.Lagoon, dynamicWallpaperColors = false,
                    reduceMotion = !ValueAnimator.areAnimatorsEnabled()) { CallLookPage(callLook) { if (CallSession.foreground() != null) CallSession.changed() } }
            }
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun renderPermissionSettings(body: LinearLayout) {
        body.addView(label("Optional local permissions", 20f, R.color.text_main, true))
        permissionCard(body, "Contacts • offline T9 search and contact dialing", Manifest.permission.READ_CONTACTS, 201)
        body.addView(action("Manage Android app permissions", R.color.surface_tonal, R.color.text_main) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)))
            } catch (_: Exception) {
                showError("Android app settings could not be opened.")
            }
        })
        permissionCard(body, "Call history • device recents", Manifest.permission.READ_CALL_LOG, 202)
        if (Build.VERSION.SDK_INT >= 33) {
            permissionCard(body, "Notifications • incoming and ongoing call controls", Manifest.permission.POST_NOTIFICATIONS, 203)
        }
    }

    private fun renderPrivacySettings(body: LinearLayout) {
        body.addView(label("Privacy & data", 20f, R.color.text_main, true))
        val savedFavorites = favorites.all().size
        body.addView(action("Clear local favorites ($savedFavorites)",
            R.color.surface_tonal, R.color.text_main) {
            AlertDialog.Builder(this)
                .setTitle("Clear saved favorites?")
                .setMessage("This only removes GoreeCloud Dialer's local favorite selections. Contacts stay unchanged.")
                .setPositiveButton("Clear") { _, _ ->
                    favorites.clear()
                    render()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }.apply { isEnabled = savedFavorites > 0 })
        body.addView(action("Clear Dialer local data", R.color.surface_tonal, R.color.text_main) {
            AlertDialog.Builder(this)
                .setTitle("Clear Dialer data on this device?")
                .setMessage(
                    "Clears favorite selections, speed dial, local screening rules, keypad draft, search filters, Radicale session and Dialer caches. " +
                        "Android contacts, carrier call history, SIM settings and permissions are not deleted."
                )
                .setPositiveButton("Clear local data") { _, _ ->
                    favorites.clear()
                    screening.clear()
                    speedDial.clear()
                    callLook.clear()
                    disconnectRadicale()
                    enteredNumber = ""
                    contactFilter = ""
                    recentSearch = ""
                    recentFilter = "All"
                    favoritesOnly = false
                    invalidateProviderCaches()
                    render()
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
        // First real Compose migration slice. Keep all Phone-role/permission
        // actions in their existing Android View handlers until dedicated
        // emulator and physical-device acceptance establishes parity.
        val privacyPanel = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                GoreeCloudExpressiveTheme(
                    accent = GoreeAccent.Lagoon,
                    dynamicWallpaperColors = false,
                    reduceMotion = !ValueAnimator.areAnimatorsEnabled()
                ) {
                    DialerPrivacyPanel()
                }
            }
        }
        body.addView(privacyPanel.apply { topMargin(14) })
    }

    private fun callerKey(number: String): String? = CallerNumber.key(number, country)

    private fun localCallerName(number: String): String? =
        callerKey(number)?.let { combinedNameIndex[it] }

    private fun callerPhoto(number: String): android.graphics.Bitmap? =
        callerKey(number)?.let { combinedPhotoIndex[it] }

    private fun availableContacts(): List<Contact> {
        val local = if (allowed(Manifest.permission.READ_CONTACTS)) queryContacts() else emptyList()
        return (local + remoteContacts).sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
    }

    private fun rebuildContactIndex() {
        val local = if (allowed(Manifest.permission.READ_CONTACTS)) contacts.orEmpty() else emptyList()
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
        selectedProfile = null
        if (screen == "profile") screen = "contacts"
        contactLetter = null; contactLimit = ContactNavigation.PAGE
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
                    AlertDialog.Builder(this).setTitle("Saved Radicale session")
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
        screen = "settings"
        settingsSection = ""
        render()
    }

    private fun renderRadicaleSettings(body: LinearLayout) {
        body.addView(label("Radicale contacts", 21f, R.color.text_main, true))
        val status = column(14).apply { background = rounded(R.color.surface, 20) }
        status.addView(label(remoteStatus, 16f, R.color.text_main, true))
        status.addView(label((remoteClient?.serverOrigin ?: "Offline only") + " · Read-only", 13f, R.color.text_soft))
        val stamp = if (lastRadicaleSuccess > 0L) java.text.DateFormat.getDateTimeInstance().format(java.util.Date(lastRadicaleSuccess)) else "Not yet"
        status.addView(label("Last successful refresh: $stamp", 13f, R.color.text_soft))
        val connectionAction = when {
            remoteLoading -> "Opening contacts…"
            remoteClient != null -> "Refresh contacts"
            remoteVault.exists() -> "Manage saved session"
            else -> "Connect Radicale"
        }
        status.addView(action(connectionAction, R.color.brand, R.color.on_brand) {
            if (!remoteLoading && remoteClient != null) refreshRadicale() else showRadicaleOptions()
        }.apply { isEnabled = !remoteLoading })
        spaceChildren(status, 8)
        body.addView(status)
        if (remoteClient == null) return
        val options = column(12).apply { background = rounded(R.color.surface, 20) }
        options.addView(label("Synchronization", 17f, R.color.text_main, true))
        val auto = android.widget.CheckBox(this).apply {
            text = "Automatically refresh while viewing Contacts"
            minHeight = dp(48)
            setTextColor(color(R.color.text_main))
            isEnabled = rememberedLogin != null && remoteVault.exists()
            isChecked = isEnabled && syncPrefs.getBoolean("enabled", false)
            setOnCheckedChangeListener { _, checked ->
                if (isEnabled) {
                    syncPrefs.edit().putBoolean("enabled", checked).apply()
                    if (checked) nextRadicaleRefresh = android.os.SystemClock.elapsedRealtime()
                }
            }
        }
        options.addView(auto)
        options.addView(label(if (auto.isEnabled)
            "Every 15 minutes while Contacts is open and idle. Failed reads retry after 5 minutes. No background requests."
            else "Remember sign-in and complete a successful refresh to enable automatic refresh.", 13f, R.color.text_soft))
        options.addView(separator())
        val scope = syncBooks
        options.addView(settingsRow("Choose address books to sync",
            if (scope == null) "All address books" else "${scope.size} selected books") { showSyncBookSelection() })
        spaceChildren(options, 6)
        body.addView(options)
        val data = column(12).apply { background = rounded(R.color.surface, 20) }
        data.addView(label("Account & offline data", 17f, R.color.text_main, true))
        data.addView(label("Disconnect erases saved credentials and downloaded contacts from this device. Radicale is unchanged.", 13f, R.color.text_soft))
        data.addView(action("Disconnect", R.color.surface_tonal, R.color.negative) {
            AlertDialog.Builder(this).setTitle("Disconnect Radicale?")
                .setMessage("Erase the local saved session and contacts?")
                .setPositiveButton("Disconnect") { _, _ -> disconnectRadicale(); settingsSection = ""; render() }
                .setNegativeButton("Cancel", null).show()
        })
        spaceChildren(data, 8)
        body.addView(data)
    }

    private fun showSyncBookSelection() {
        if (remoteLoading || remoteClient == null) return
        val books = discoveredBooks
        if (books.isEmpty()) {
            showError("Refresh the directory first to discover address books.")
            return
        }
        val selected = syncBooks
        val options = arrayOf("All address books (including future books)") + books.map { b -> if (books.count { it.name == b.name } > 1) b.name + " · " + b.id.trimEnd('/').substringAfterLast('/') else b.name }.toTypedArray()
        val checked = BooleanArray(options.size) { index -> if (index == 0) selected == null else selected?.contains(books[index - 1].id) ?: true }
        val dialog = AlertDialog.Builder(this).setTitle("Address books to synchronize")
            .setMultiChoiceItems(options, checked) { d, which, on ->
                checked[which] = on
                val list = (d as AlertDialog).listView
                if (which == 0 && on) {
                    for (i in 1 until checked.size) { checked[i] = true; list.setItemChecked(i, true) }
                } else if (which > 0 && !on) {
                    checked[0] = false; list.setItemChecked(0, false)
                }
            }
            .setPositiveButton("Apply and refresh") { _, _ ->
                val requested = if (checked[0]) null else books.filterIndexed { i, _ -> checked[i + 1] }.map { it.id }.toSet()
                AlertDialog.Builder(this).setTitle("Apply synchronization scope?")
                    .setMessage("Only selected books will be downloaded. The local directory and saved scope change after a successful refresh. Nothing is deleted from Radicale.")
                    .setPositiveButton("Apply and refresh") { _, _ -> refreshRadicale(requestedScope = requested) }
                    .setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Cancel", null).create()
        dialog.show()
    }

    private fun showRadicaleLogin(replaceLegacy: Boolean = false) {
        val fields = column(12)
        val server = EditText(this).apply {
            hint = "HTTPS CardDAV server"; setSingleLine(true); styleEditor(this)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val user = EditText(this).apply {
            hint = "Radicale username"; setSingleLine(true); styleEditor(this)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val password = EditText(this).apply {
            hint = "Radicale password"; setSingleLine(true); styleEditor(this)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val remember = android.widget.CheckBox(this).apply {
            text = "Remember sign-in and contacts on this device"
            isChecked = replaceLegacy
            isEnabled = !replaceLegacy
        }
        fields.addView(server); fields.addView(user); fields.addView(password); fields.addView(remember)
        AlertDialog.Builder(this).setTitle("Connect Radicale")
            .setMessage(if (replaceLegacy) "Use fresh credentials for your chosen HTTPS server. This explicitly replaces the old offline directory only after a complete new read and encrypted save succeed. Old contacts and passwords are never sent or merged. Cancel or failure keeps your old offline contacts." else "Read your address books and embedded photos from your explicitly configured HTTPS CardDAV server. No contact edits or uploads. By default, credentials and contacts stay in memory. Enable Remember to encrypt credentials and the last successful directory on this device for offline access. Disconnect clears them.")
            .setView(fields)
            .setPositiveButton(if (replaceLegacy) "Download and replace" else "Connect") { _, _ ->
                val origin = runCatching { RadicaleOrigin.parse(server.text.toString()) }.getOrNull()
                val name = user.text.toString().trim()
                val secret = password.text.toString()
                password.text.clear()
                if (origin == null || !RadicaleDirectory.validUser(name) || secret.isEmpty() || secret.length > 512) {
                    showError("Enter your HTTPS server origin and a supported username and password.")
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
                window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                setOnDismissListener { password.text.clear() }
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
                    selectedProfile = null
                    if (screen == "profile") screen = "contacts"
                    contactLetter = null
                    contactLimit = ContactNavigation.PAGE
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
                if (screen == "keypad" && currentFocus is EditText) refreshKeypadSuggestions?.invoke()
                else if (screen == "recents") refreshRecentIdentities?.invoke()
                else render()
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
                    selectedProfile = null
                    remoteStatus = "Connected · ${remoteContacts.mapNotNull { it.remote }.distinct().size} profiles" +
                        if (saveFailed) " · offline save failed" else if (login != null) " · saved offline" else ""
                } else if (result.exceptionOrNull() is RadicaleDirectory.AuthenticationFailed) {
                    disconnectRadicale()
                    remoteStatus = "Sign-in failed · check credentials"
                } else {
                    remoteStatus = if (saveFailed && requestedScope != previousScope) "Scope not changed · offline save failed" else "Read failed · " + if (remoteContacts.isEmpty()) "no directory loaded" else "showing last loaded contacts"
                }
                rebuildContactIndex()
                if (screen == "keypad" && currentFocus is EditText) refreshKeypadSuggestions?.invoke()
                else if (screen == "recents") refreshRecentIdentities?.invoke()
                else if (!automatic || (resumedForSync && hasWindowFocus() && screen == "contacts" &&
                        CallSession.foreground() == null && currentFocus !is EditText)) render()
            }
        }
        if (!accepted) {
            remoteLoading = false
            nextRadicaleRefresh = RadicaleRefreshPolicy.afterAttempt(android.os.SystemClock.elapsedRealtime(), false)
            remoteStatus = "Directory worker busy · retry"
            if (!automatic) render()
        }
    }

    private fun chooseProfileNumber(card: RadicaleCard, actionName: String, onChosen: (String) -> Unit) {
        val numbers = card.phones
        if (numbers.size == 1) onChosen(numbers.single())
        else if (numbers.isNotEmpty()) AlertDialog.Builder(this).setTitle("$actionName · ${card.name}")
            .setItems(numbers.toTypedArray()) { _, index -> onChosen(numbers[index]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showRemoteProfile(card: RadicaleCard, photo: android.graphics.Bitmap?) {
        // Use the current directory projection, not a stale popup reference.
        selectedProfile = remoteContacts.firstOrNull { it.remote === card && it.photo === photo } ?: return
        screen = "profile"
        render()
    }

    private fun renderRemoteProfile(body: LinearLayout) {
        val entry = selectedProfile
        val card = entry?.remote
        if (entry == null || card == null || remoteContacts.none { it === entry }) {
            selectedProfile = null
            body.addView(emptyState(R.drawable.nav_contacts, "Contact unavailable", "Return to Contacts to reload the current profile."))
            body.addView(compactAction("Back to Contacts", false) { screen = "contacts"; render() })
            return
        }
        body.addView(compactAction("‹  Back to Contacts", false) { selectedProfile = null; screen = "contacts"; render() })
        val hero = column(16).apply { background = rounded(R.color.surface, 24); gravity = Gravity.CENTER_HORIZONTAL }
        val avatar = entry.photo?.let(::photoView) ?: label(initials(card.name), 30f, R.color.brand, true).apply {
            gravity = Gravity.CENTER; background = rounded(R.color.surface_tonal, 56)
        }
        hero.addView(avatar, LinearLayout.LayoutParams(dp(104), dp(104)))
        hero.addView(label(card.name, 24f, R.color.text_main, true).apply { gravity = Gravity.CENTER })
        hero.addView(label("Radicale · " + card.bookName.ifBlank { "Read-only profile" }, 13f, R.color.text_soft).apply { gravity = Gravity.CENTER })
        if (card.favorite) hero.addView(label("★ Favorite", 13f, R.color.brand, true))
        if (card.phones.isNotEmpty()) hero.addView(twoActions("Call" to {
            chooseProfileNumber(card, "Call") { number ->
                if (remoteContacts.any { it === entry }) { enteredNumber = number; placeCall() }
            }
        }, "Message" to { chooseProfileNumber(card, "Message") { number ->
            if (remoteContacts.any { it === entry }) openSms(number)
        } }))
        body.addView(hero.apply { topMargin(8) })
        val fields = column(16).apply { background = rounded(R.color.surface, 24) }
        fun field(title: String, value: String) {
            if (value.isNotBlank()) {
                fields.addView(label(title, 12f, R.color.text_soft, true))
                fields.addView(label(value, 16f, R.color.text_main))
            }
        }
        field("Nickname", card.nickname)
        field("Organization", card.organization)
        field("Job title", card.title)
        card.phones.forEach { field("Phone", it) }
        card.emails.forEach { field("Email", it) }
        card.addresses.forEach { field("Address", it) }
        field("Birthday", card.birthday)
        card.websites.forEach { field("Website (text only)", it) }
        if (fields.childCount > 0) body.addView(fields.apply { topMargin(10) })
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

    private fun showSpeedDial() {
        val slots = SpeedDialPolicy.slots.toList()
        val labels = slots.map { slot -> "$slot  ·  " + (speedDial.number(slot) ?: "Not assigned") }
        AlertDialog.Builder(this).setTitle("Speed dial")
            .setItems(labels.toTypedArray()) { _, index -> showSpeedDialSlot(slots[index]) }
            .setNegativeButton("Close", null).show()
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

    private fun renderScreeningSettings(body: LinearLayout) {
        body.addView(label("Call screening", 20f, R.color.text_main, true))
        val card = column(12).apply { background = rounded(R.color.surface, 20) }
        if (Build.VERSION.SDK_INT < 29) {
            card.addView(label("Local call screening requires Android 10 or later.", 14f, R.color.text_soft))
            spaceChildren(card, 8)
        body.addView(card)
            return
        }
        val roles = getSystemService(RoleManager::class.java)
        val available = roles?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
        val held = available && roles?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        card.addView(label("Local screening rules", 17f, R.color.text_main, true))
        card.addView(label(
            "Exact numbers only. Allowlist takes priority. Unknown and emergency-flagged calls are allowed. No online lookup.", 14f, R.color.text_soft))
        card.addView(label(when {
            !available -> "Screening role unavailable"
            !held -> "Inactive · choose Android screening app"
            screening.enabled() -> "Enabled · ${screening.numbers().size} selected numbers"
            else -> "Disabled · ${screening.numbers().size} selected numbers"
        }, 14f, R.color.text_main, true))
        if (available && !held) {
            card.addView(action("Choose screening app", R.color.brand, R.color.on_brand) {
                try {
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 302)
                } catch (_: Exception) { showError("Android could not open screening settings.") }
            })
        }
        if (held) {
            card.addView(action(if (screening.enabled()) "Disable screening" else "Enable screening",
                R.color.surface_tonal, R.color.text_main) {
                if (screening.enabled()) { screening.setRejectEnabled(false); screening.setEnabled(false); render() }
                else AlertDialog.Builder(this)
                    .setTitle("Enable local call silencing?")
                    .setMessage("Selected callers may not audibly ring. Calls remain answerable. Test on a secondary phone first.")
                    .setPositiveButton("Enable") { _, _ -> screening.setEnabled(true); render() }
                    .setNegativeButton("Cancel", null).show()
            })
        }
        card.addView(action("Add number to silence list", R.color.surface_tonal, R.color.text_main) {
            val edit = EditText(this).apply {
                inputType = android.text.InputType.TYPE_CLASS_PHONE
                hint = "Phone number"
                contentDescription = "Number to silence"
                setSingleLine(true)
            }
            AlertDialog.Builder(this).setTitle("Silence a specific number")
                .setMessage("Use the full number as shown by the carrier, including country code if present.")
                .setView(edit)
                .setPositiveButton("Add") { _, _ ->
                    if (!screening.add(edit.text.toString())) showError("Enter 7–15 digits, optionally with a leading +. Up to 100 numbers.")
                    else render()
                }.setNegativeButton("Cancel", null).show()
        })
        screening.numbers().sorted().forEach { number ->
            card.addView(action("Remove $number", R.color.surface_tonal, R.color.text_main) {
                AlertDialog.Builder(this).setTitle("Remove this number?")
                    .setMessage(number).setPositiveButton("Remove") { _, _ -> screening.remove(number); render() }
                    .setNegativeButton("Cancel", null).show()
            })
        }
        card.addView(separator())
        card.addView(label("Always allow · ${screening.allowed().size}", 17f, R.color.text_main, true))
        addScreeningRuleControls(card, "allowlist", screening.allowed(), screening::addAllowed, screening::removeAllowed)
        card.addView(separator())
        card.addView(label("Hard blocking · ${screening.rejected().size}", 17f, R.color.text_main, true))
        card.addView(label("Experimental. Explicitly listed callers may be rejected without ringing. An allowlist match overrides blocking.", 14f, R.color.text_soft))
        if (held && screening.enabled()) {
            card.addView(action(if (screening.rejectEnabled()) "Disable hard blocking" else "Enable hard blocking",
                R.color.surface_tonal, R.color.text_main) {
                if (screening.rejectEnabled()) { screening.setRejectEnabled(false); render() }
                else AlertDialog.Builder(this).setTitle("Enable hard blocking?")
                    .setMessage("Listed callers may be rejected. Keep this off on a primary phone until carrier and emergency-callback testing is complete. Allowlisted callers override rejection.")
                    .setPositiveButton("Enable hard blocking") { _, _ -> screening.setRejectEnabled(true); render() }
                    .setNegativeButton("Cancel", null).show()
            })
        }
        addScreeningRuleControls(card, "blocklist", screening.rejected(), screening::addRejected, screening::removeRejected)
        if (screening.numbers().isNotEmpty() || screening.allowed().isNotEmpty() || screening.rejected().isNotEmpty()) {
            card.addView(action("Clear all screening lists", R.color.surface_tonal, R.color.text_main) {
                AlertDialog.Builder(this).setTitle("Clear all screening rules?")
                    .setPositiveButton("Clear") { _, _ -> screening.clear(); render() }
                    .setNegativeButton("Cancel", null).show()
            })
        }
        spaceChildren(card, 8)
        body.addView(card)
    }

    private fun addScreeningRuleControls(card: LinearLayout, title: String, numbers: Set<String>,
        add: (String) -> Boolean, remove: (String) -> Unit) {
        card.addView(action("Add number to $title", R.color.surface_tonal, R.color.text_main) {
            val edit = EditText(this).apply {
                inputType = android.text.InputType.TYPE_CLASS_PHONE
                setSingleLine(true)
                hint = "Full phone number"
                contentDescription = "$title number"
            }
            AlertDialog.Builder(this).setTitle("Add to $title")
                .setMessage("Use the full carrier number. Rules apply only to exact matches.")
                .setView(edit)
                .setPositiveButton("Add") { _, _ ->
                    if (!add(edit.text.toString())) showError("Enter 7–15 digits, optionally with a leading +. Limit 100 per list.")
                    else render()
                }.setNegativeButton("Cancel", null).show()
        })
        numbers.sorted().forEach { number ->
            card.addView(action("Remove $number from $title", R.color.surface_tonal, R.color.text_main) {
                AlertDialog.Builder(this).setTitle("Remove from $title?").setMessage(number)
                    .setPositiveButton("Remove") { _, _ -> remove(number); render() }
                    .setNegativeButton("Cancel", null).show()
            })
        }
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

    /** Primary action stays reachable even when the keypad body must scroll. */
    private fun addCallBar(parent: LinearLayout) {
        val scale = resources.configuration.fontScale.coerceIn(1f, 3f)
        val height = dp(maxOf(56, (52f * scale).toInt()))
        val bar = LinearLayout(this).apply {
            setPadding(dp(16), dp(2), dp(16), dp(2))
        }
        val call = action("Call", R.color.positive, R.color.on_positive) { placeCall() }
        call.contentDescription = "Place phone call"
        // A native compound drawable is pinned to the left edge rather than
        // centered with the text. Keep the primary label centered.
        call.gravity = Gravity.CENTER
        bar.addView(call, LinearLayout.LayoutParams(0, height, 1f))
        val sim = action("SIM", R.color.surface_tonal, R.color.text_main) { chooseSimForCall() }
        sim.contentDescription = "Call using SIM"
        bar.addView(sim, LinearLayout.LayoutParams(dp(if (scale >= 1.3f) 84 else 64), height).apply { marginStart = dp(8) })
        parent.addView(bar, LinearLayout.LayoutParams(-1, -2))
    }

    private fun addDock() {
        // Retain large-font native fallback until shared navigation large-text acceptance.
        if (resources.configuration.fontScale < 1.3f) {
            val dock = ComposeView(this).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent {
                    GoreeCloudExpressiveTheme(accent = GoreeAccent.Lagoon,
                        dynamicWallpaperColors = false, reduceMotion = !ValueAnimator.areAnimatorsEnabled()) {
                        DialerNavigation(screen) { destination -> settingsSection = ""; screen = destination; render() }
                    }
                }
            }
            root.addView(dock, LinearLayout.LayoutParams(-1, -2))
            return
        }
        val textScale = resources.configuration.fontScale.coerceIn(1f, 3f)
        val dockHeight = dp(maxOf(56, (56f * textScale).toInt()))
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(R.color.surface_tonal, 28)
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }
        listOf(
            "keypad" to "Keypad", "recents" to "Recents",
            "contacts" to "Contacts", "settings" to "Settings"
        ).forEach { (id, name) ->
            val selected = screen == id
            // Keep large visual labels on one line while preserving the full,
            // precise spoken tab name for TalkBack.
            val fontScale = resources.configuration.fontScale
            val visibleName = when {
                fontScale >= 2f && id == "keypad" -> "Keys"
                fontScale >= 2f && id == "settings" -> "More"
                fontScale >= 1.3f && id == "recents" -> "Calls"
                fontScale >= 1.3f && id == "contacts" -> "People"
                else -> name
            }
            val btn = action(visibleName, if (selected) R.color.brand else R.color.surface_tonal,
                if (selected) R.color.on_brand else R.color.text_main) {
                settingsSection = ""; screen = id; render()
            }
            btn.textSize = 13f
            btn.isSelected = selected
            btn.contentDescription = "$name tab" + if (selected) ", selected" else ""
            dock.addView(btn, LinearLayout.LayoutParams(0, dockHeight, 1f))
        }
        val holder = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(12))
        }
        val width = minOf(dp(560), resources.displayMetrics.widthPixels - dp(28))
        holder.addView(dock, LinearLayout.LayoutParams(width.coerceAtLeast(dp(200)), -2))
        root.addView(holder)
    }

    private fun permissionCard(body: LinearLayout, description: String, permission: String, code: Int) {
        val container = column(12).apply { background = rounded(R.color.surface, 18) }
        container.addView(label(description, 14f, R.color.text_soft))
        if (allowed(permission)) container.addView(label("Allowed", 13f, R.color.positive, true))
        else container.addView(action("Allow access", R.color.brand, R.color.on_brand) {
            if (!allowed(permission)) requestPermissions(arrayOf(permission), code)
        })
        body.addView(container)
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
                            ContactsContract.CommonDataKinds.Phone.CONTACT_ID),
                        null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC",
                        signal
                    )
                    list.addAll(SnapshotCursorReader.read(cursor, signal, 1500) { row ->
                        val number = row.getString(1).orEmpty()
                        val id = row.getLong(2)
                        if (number.isNotBlank() && id > 0L)
                            Contact(row.getString(0).orEmpty().ifBlank { number }, number, id)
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
                    // Do not tear down a focused number editor while the user
                    // is typing: the next edit refreshes the suggestion list.
                    val typingNumber = screen == "keypad" && currentFocus is EditText
                    val updateResults = if (typingNumber) refreshKeypadSuggestions else null
                    if (updateResults != null) {
                        updateResults()
                    } else if (screen == "recents") {
                        refreshRecentIdentities?.invoke()
                    } else if (screen == "contacts" || screen == "keypad" || screen == "call") {
                        render()
                    }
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
        return emptyList()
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
                    if (screen == "recents") render()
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
        return emptyList()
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

    private fun addRoleGuidance(body: LinearLayout) {
        body.addView(label(if (phoneRoleDeclined)
            "Android did not grant the Phone role. If you saw a restricted-access warning, review the Android app info and the system's instructions. Keep your current Phone app until calling is qualified."
            else "Android controls this role. APK installs may require additional user approval.",
            12f, R.color.text_soft))
        body.addView(compactAction("Open Android app info", false) {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
            catch (_: Exception) { showError("Android app info could not be opened.") }
        })
        body.addView(compactAction("Open default apps settings", false) {
            try { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
            catch (_: Exception) { showError("Android default apps settings could not be opened.") }
        })
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 301) {
            phoneRoleDeclined = !isDefaultPhone()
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
            showError("GoreeCloud Contacts is not installed. Install its native app to manage Radicale contacts.")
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

    private fun compactAction(title: String, primary: Boolean, onClick: () -> Unit) =
        action(title, if (primary) R.color.brand else R.color.surface_tonal,
            if (primary) R.color.on_brand else R.color.text_main, onClick).apply {
            textSize = 13f
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }

    private fun controlParams(row: LinearLayout, first: Boolean) =
        if (row.orientation == LinearLayout.VERTICAL) LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) }
        else LinearLayout.LayoutParams(0, -2, if (first) 1.3f else 1f).apply { if (first) marginEnd = dp(8) }

    private fun emptyState(icon: Int, title: String, description: String) =
        column(20).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            val image = android.widget.ImageView(this@DialerActivity).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(color(R.color.brand))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                background = rounded(R.color.surface_tonal, 32)
                setPadding(dp(16), dp(16), dp(16), dp(16))
            }
            addView(image, LinearLayout.LayoutParams(dp(64), dp(64)))
            addView(label(title, 18f, R.color.text_main, true).apply { gravity = Gravity.CENTER })
            addView(label(description, 14f, R.color.text_soft).apply { gravity = Gravity.CENTER })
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

    private fun separator() = View(this).apply {
        setBackgroundColor(color(R.color.outline))
        layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply { marginStart = dp(12); marginEnd = dp(12) }
    }

    private fun personRow(title: String, subtitle: String, avatar: String, accent: Int,
        onCall: (() -> Unit)?, options: List<Pair<String, () -> Unit>>, photo: android.graphics.Bitmap? = null,
        onProfile: (() -> Unit)? = null): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(10), dp(4), dp(10))
            minimumHeight = dp(72)
            val badge = label(avatar, 15f, accent, true).apply {
                background = rounded(R.color.surface_tonal, 24)
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(if (photo != null) photoView(photo) else badge, LinearLayout.LayoutParams(dp(42), dp(42)))
            val identity = column(0).apply {
                addView(label(title, 16f, R.color.text_main, true))
                addView(label(subtitle, 12f, R.color.text_soft))
                if (onProfile != null) {
                    background = RippleDrawable(ColorStateList.valueOf(0x22000000), rounded(R.color.canvas, 12), null)
                    contentDescription = "Open profile for $title, $subtitle"
                    isFocusable = true
                    minimumHeight = dp(48)
                    setOnClickListener { onProfile() }
                }
            }
            addView(identity, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(10); marginEnd = dp(4) })
            if (onCall != null) {
                val call = iconAction(R.drawable.ic_phone, "Call $title", onCall)
                addView(call, LinearLayout.LayoutParams(dp(48), dp(48)))
            }
            if (options.isNotEmpty()) {
                val more = action("⋮", R.color.surface_tonal, R.color.text_main) {}.apply {
                    background = RippleDrawable(ColorStateList.valueOf(0x22000000), rounded(R.color.surface_tonal, 24), null)
                    setPadding(0, 0, 0, 0)
                    gravity = Gravity.CENTER
                    textSize = 22f
                    contentDescription = "More actions for $title"
                    setOnClickListener { anchor ->
                        PopupMenu(this@DialerActivity, anchor).apply {
                            options.forEachIndexed { index, item -> menu.add(0, index, index, item.first) }
                            setOnMenuItemClickListener { item -> options.getOrNull(item.itemId)?.second?.invoke(); true }
                        }.show()
                    }
                }
                addView(more, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(4) })
            }
        }
    }

    private fun photoView(photo: android.graphics.Bitmap) =
        android.widget.ImageView(this).apply {
            setImageBitmap(photo)
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            background = rounded(R.color.surface_tonal, 100)
            clipToOutline = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    private fun iconAction(icon: Int, description: String, onClick: () -> Unit) =
        android.widget.ImageButton(this).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(color(R.color.brand))
            background = RippleDrawable(ColorStateList.valueOf(0x22000000), rounded(R.color.surface_tonal, 24), null)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            contentDescription = description
            setOnClickListener { onClick() }
        }

    private fun settingsRow(title: String, subtitle: String, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            background = RippleDrawable(ColorStateList.valueOf(0x22000000), rounded(R.color.surface, 12), null)
            val words = column(8).apply {
                addView(label(title, 16f, R.color.text_main, true))
                addView(label(subtitle, 12f, R.color.text_soft))
            }
            addView(words, LinearLayout.LayoutParams(0, -2, 1f))
            addView(label("›", 22f, R.color.brand).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
            contentDescription = "$title, $subtitle"
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun twoActions(left: Pair<String, () -> Unit>, right: Pair<String, () -> Unit>): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(left, right).forEach { (title, callback) ->
            val btn = action(title, R.color.surface_tonal, R.color.text_main, callback)
            val lp = LinearLayout.LayoutParams(0, -2, 1f)
            lp.setMargins(dp(3), dp(3), dp(3), dp(3))
            row.addView(btn, lp)
        }
        return row
    }

    private fun View.topMargin(dpValue: Int) {
        // LayoutParams are assigned on insertion, so the view's translation is
        // only decorative; spacing remains part of the parent layout flow.
        setPadding(paddingLeft, paddingTop + dp(dpValue), paddingRight, paddingBottom)
    }

    companion object {
        private const val STATE_SCREEN = "goreecloud.dialer.state.SCREEN"
        private const val STATE_DRAFT = "goreecloud.dialer.state.DRAFT"
        private const val STATE_RECENT_SEARCH = "goreecloud.dialer.state.RECENT_SEARCH"
        private const val STATE_RECENT_FILTER = "goreecloud.dialer.state.RECENT_FILTER"
        private const val STATE_CONTACT_SEARCH = "goreecloud.dialer.state.CONTACT_SEARCH"
        private const val STATE_FAVORITES_ONLY = "goreecloud.dialer.state.FAVORITES_ONLY"
        const val EXTRA_CALL_SCREEN = "com.goreecloud.dialer.extra.CALL_SCREEN"
        const val EXTRA_DTMF = "com.goreecloud.dialer.extra.DTMF"
    }
}
