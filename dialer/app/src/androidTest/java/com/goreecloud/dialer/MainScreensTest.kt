package com.goreecloud.dialer

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.ui.material3.GoreeScreenshotMode
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.lang.reflect.Proxy

/** The main screens with invented people. Nothing is read from the device and nothing is called. */
@RunWith(AndroidJUnit4::class)
class MainScreensTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val pressed = mutableListOf<String>()
    /** Somebody who has used Dialer before: no guide and no tips in the way. */
    @Before fun notTheFirstTime() { FirstUse(InstrumentationRegistry.getInstrumentation().targetContext).apply { setupDone = true; tipsDone = true } }
    private val actions = Proxy.newProxyInstance(MainActions::class.java.classLoader, arrayOf(MainActions::class.java)) { self, method, values ->
        // Compose also compares the object with itself.
        when (method.name) {
            "equals" -> self === values?.firstOrNull()
            "hashCode" -> System.identityHashCode(self)
            "toString" -> "actions"
            else -> { pressed.add((listOf(method.name) + values.orEmpty().map { it.toString() }).joinToString(":")); null }
        }
    } as MainActions
    private val face by lazy {
        val whole = instrumentation.context.assets.open("nora.jpg").use { requireNotNull(BitmapFactory.decodeStream(it)) }
        Bitmap.createScaledBitmap(Bitmap.createBitmap(whole, 0, 180, 1080, 1080), 160, 160, true).asImageBitmap()
    }

    private fun person(id: String, name: String, detail: String = "(312) 555-0142", tint: PersonTint = PersonTint.of(name)) =
        PersonLine(id, name, detail, tint, name.split(' ').take(2).joinToString("") { it.take(1) }, if (name == "Nora Field") face else null)
    private val june = person("f0", "Grandma June", "(312) 555-0110")
    private val nora = person("f1", "Nora Field")
    private val theo = person("f2", "Theo Brandt", "(312) 555-0127")
    private val mateo = person("f3", "Mateo Ruiz", "2 numbers")
    private val keypad = KeypadView(emptyList(), listOf(june, nora, theo, mateo), mapOf(2 to june, 5 to theo))
    private val typed = keypad.copy(matches = listOf(nora.copy(id = "m0", nameMark = 0..2), person("m1", "Moss Hardware", "(312) 555-0119").copy(nameMark = 0..2),
        person("m2", "Harbor Clinic", "(667) 555-0175").copy(detailMark = 1..3)))

    private fun call(id: String, who: PersonLine?, kind: CallKind, time: String, length: String? = null, count: Int = 1) = CallLine(id, who?.name ?: "(312) 555-0188",
        who != null, count, kind, length, time, true, who?.tint ?: PersonTint.Unknown, who?.initials, who?.photo, length?.substringBefore(' ')?.toLongOrNull()?.times(60) ?: 0)
    private val recents = RecentsView(true, false, false, true, "All", false, "", listOf(
        CallDay("Today", listOf(call("a", nora, CallKind.Missed, "4:12 PM", count = 2), call("b", june, CallKind.Incoming, "1:30 PM", "18 min"), call("c", null, CallKind.Declined, "11:05 AM"))),
        CallDay("Yesterday", listOf(call("d", theo, CallKind.Outgoing, "8:47 PM", "4 min"), call("e", mateo, CallKind.Incoming, "6:20 PM", "52 min")))))
    private val large by lazy { instrumentation.context.assets.open("nora.jpg").use { requireNotNull(BitmapFactory.decodeStream(it)) }.asImageBitmap() }
    private val missed by lazy { MissedLine(call("m", nora, CallKind.Missed, "4:12 PM", count = 2), "Nora called twice", "Missed at 4:12 PM · Mobile", large, 0xFF3A1A22L) }
    private val one by lazy { PersonView("Nora Field", nora.tint, "NF", large, true, true, listOf(NumberLine("0", "(312) 555-0142", "Mobile"), NumberLine("1", "(312) 555-0197", "Home")),
        listOf(CallBrief(CallKind.Incoming, "Today, 1:30 PM", "18 min", 1080), CallBrief(CallKind.Outgoing, "Friday, 5:02 PM", "41 min", 2460), CallBrief(CallKind.Missed, "Wednesday, 9:15 AM", null, 0)),
        listOf("Organization" to "Harbor Clinic"), true, 0xFF3A1A22L) }
    private val names = listOf("Amara Cole", "Ben Okafor", "Dana Whit", "Elise Hart", "Finn Archer", "Grandma June", "Hugo Bell", "Ines Park", "Leo Marsh", "Mateo Ruiz", "Nora Field", "Owen Lake", "Priya Shah", "Theo Brandt")
    private val people = PeopleView(true, true, false, false, "Everyone", "Updated 10:06 AM", "", listOf(june, nora, theo, mateo), names.mapIndexed { i, name -> person("p$i", name) })
    private val settings = SettingsView(true, true, false, "Small banner, with Message", "2 people", "4 numbers do not ring", "Family book and this phone", "Same as phone", "Allowed")

    private fun show(name: String, view: MainView, dark: Boolean = false, scale: Float = 1f, draft: String = "", tip: Int = 0, check: (MainUi) -> Unit = {}) {
        pressed.clear()
        val ui = MainUi().apply { this.view = view; this.draft = TextFieldValue(draft, TextRange(draft.length)); this.tip = tip }
        ActivityScenario.launch(DialerActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val shown = Configuration(activity.resources.configuration).apply {
                    uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                }
                val space = activity.resources.displayMetrics.density.let { (28 * it).toInt() }
                activity.setContentView(ComposeView(activity).apply {
                    // The app itself keeps clear of the system bars; here a fixed distance is enough.
                    setPadding(0, space, 0, space)
                    setContent {
                        CompositionLocalProvider(LocalConfiguration provides shown, LocalDensity provides Density(LocalDensity.current.density, scale)) {
                            DialerTheme(reduceMotion = true) { MainScreen(ui, actions) }
                        }
                    }
                })
            }
            rule.waitForIdle()
            instrumentation.waitForIdleSync()
            Thread.sleep(600)
            capture(name)
            check(ui)
        }
    }

    private fun capture(name: String) {
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val folder = instrumentation.targetContext.getExternalFilesDir("screenshots") ?: return
        folder.mkdirs()
        FileOutputStream(File(folder, "main-$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
    private fun did(expected: String) { rule.waitForIdle(); assertEquals(listOf(expected), pressed.toList()); pressed.clear() }

    @Test fun keypadWithFavoritesAndSpeedDial() = show("keypad", MainView("keypad", keypad = keypad)) { ui ->
        rule.onNodeWithContentDescription("Call Nora Field").performClick(); did("callPerson:f1")
        rule.onNodeWithContentDescription("2, ABC. Hold for Grandma June").performSemanticsAction(SemanticsActions.OnLongClick); did("speedKey:2")
        rule.onNodeWithContentDescription("6, MNO").performClick(); did("typed")
        assertEquals("6", ui.draft.text)
        rule.onNodeWithContentDescription("Place phone call").assertIsDisplayed().performClick(); did("call")
        rule.onNodeWithTag("tab-recents").performClick(); did("tab:recents")
    }
    @Test fun keypadInDarkOpensVoicemailAndSettings() = show("keypad-dark", MainView("keypad", keypad = keypad), dark = true) {
        rule.onNodeWithContentDescription("Voicemail").performClick(); did("voicemail")
        rule.onNodeWithContentDescription("1. Hold for voicemail").performSemanticsAction(SemanticsActions.OnLongClick); did("voicemail")
        rule.onNodeWithContentDescription("Settings").performClick(); did("page:")
    }
    @Test fun keypadWithoutFavoritesSaysHowToGetThem() = show("keypad-no-favorites", MainView("keypad", keypad = keypad.copy(favorites = emptyList(), speed = emptyMap()))) {
        rule.onNodeWithText("People you mark as a favorite", substring = true).assertIsDisplayed()
    }
    @Test fun findingSomeoneWhileTyping() = show("typing", MainView("keypad", keypad = typed), draft = "667") {
        rule.onNodeWithText("Moss Hardware").performClick(); did("useMatch:m1")
        rule.onNodeWithContentDescription("Place phone call").performClick(); did("call")
        rule.onNodeWithContentDescription("Delete last digit").performClick(); did("typed")
    }
    @Test fun theCallButtonNamesTheOnlyPersonWhoFits() = show("typing-one", MainView("keypad", keypad = one()), draft = "312 555 01") {
        rule.onNodeWithContentDescription("Place phone call").assertDoesNotExist()
        rule.onNodeWithContentDescription("Call Nora Field").assertIsDisplayed().performClick(); did("callPerson:m0")
        rule.onNodeWithContentDescription("Call Nora Field").performSemanticsAction(SemanticsActions.OnLongClick); did("chooseSim")
    }
    @Test fun theCallButtonNamesSomebodyInDark() = show("typing-one-dark", MainView("keypad", keypad = one()), dark = true, draft = "312 555 01")
    private fun one() = nora.copy(id = "m0", detail = "(312) 555-0142", detailMark = 0..11).let { keypad.copy(matches = listOf(it), direct = it) }
    @Test fun aNumberNobodyHasCanBeSaved() = show("typing-nobody", MainView("keypad", keypad = keypad), draft = "4155550123") {
        rule.onNodeWithText("Save as a new contact").assertIsDisplayed().performClick(); did("saveTyped")
        rule.onNodeWithContentDescription("Place phone call").performClick(); did("call")
    }
    @Test fun keypadWithLargeTextKeepsEveryKey() = show("keypad-large-text", MainView("keypad", keypad = typed), scale = 2f, draft = "+13125550142") {
        for (key in listOf("1. Hold for voicemail", "5, JKL. Hold for Theo Brandt", "9, WXYZ", "Star", "Zero. Hold for plus", "Pound", "Place phone call", "Voicemail", "Delete last digit"))
            rule.onNodeWithContentDescription(key).assertIsDisplayed()
    }
    @Test fun returningToACall() = show("keypad-in-call", MainView("keypad", callGoingOn = true, keypad = keypad)) { rule.onNodeWithText("Return to call").performClick(); did("returnToCall") }

    @Test fun recentsOpenAndActOnACall() = show("recents", MainView("recents", recents = recents)) {
        rule.onNodeWithText("Message").assertDoesNotExist()
        rule.onNodeWithText("Nora Field").performClick()
        rule.waitForIdle(); capture("recents-open")
        rule.onNodeWithText("Message").assertIsDisplayed().performClick(); did("message:a")
        rule.onNodeWithText("All calls").performClick(); did("allCalls:a")
        rule.onNodeWithText("Person").performClick(); did("caller:a")
        rule.onNodeWithContentDescription("Call (312) 555-0188").performClick(); did("callBack:c")
        rule.onNodeWithContentDescription("Search calls").performClick(); did("searchCalls:true")
    }
    @Test fun callsPutTheMissedCallerOnTop() = show("recents-missed", MainView("recents", recents = recents.copy(missed = missed))) {
        rule.onNodeWithContentDescription("Nora called twice").assertIsDisplayed()
        rule.onNodeWithContentDescription("Call Nora Field back").assertIsDisplayed().performClick(); did("callBack:m")
        rule.onNodeWithText("Message").performClick(); did("message:m")
        rule.onNodeWithContentDescription("Settings").performClick(); did("page:")
    }
    @Test fun aMissedCallerWithoutAPhotoGetsTheirColor() = show("recents-missed-color", MainView("recents", recents = recents.copy(
        missed = missed.copy(call = call("m", theo, CallKind.Missed, "4:12 PM"), title = "Theo called", photo = null)))) { rule.onNodeWithContentDescription("Theo called").assertIsDisplayed() }
    @Test fun aMissedNumberNobodyKnows() = show("recents-missed-unknown", MainView("recents", recents = recents.copy(
        missed = missed.copy(call = call("m", null, CallKind.Missed, "4:12 PM"), title = "(312) 555-0188 called", photo = null))), dark = true) { rule.onNodeWithContentDescription("(312) 555-0188 called").assertIsDisplayed() }
    @Test fun theMissedCallerWithLargeText() = show("recents-missed-large-text", MainView("recents", recents = recents.copy(missed = missed)), scale = 2f) {
        rule.onNodeWithContentDescription("Nora called twice").assertIsDisplayed()
        rule.onNodeWithContentDescription("Call Nora Field back").assertIsDisplayed()
    }
    @Test fun howManyCalls() = show("recents-counts", MainView("recents", recents = recents.copy(days = recents.days.take(1)))) { rule.onNodeWithText("How many calls").performClick(); did("callCounts") }

    @Test fun aPersonCanBeCalledWrittenToAndStarred() = show("person", MainView("person", person = one)) {
        rule.onNodeWithText("Call mobile").assertIsDisplayed()
        rule.onNodeWithText("Called you, 18 min").assertIsDisplayed()
        rule.onNodeWithContentDescription("Call Nora Field").performClick(); did("callNumber:0")
        rule.onNodeWithContentDescription("Remove from favorites").performClick(); did("star")
        rule.onNodeWithContentDescription("More").performClick(); did("personMenu")
        rule.onNodeWithText("All calls with Nora").performScrollTo().performClick(); did("allCallsOfPerson")
        rule.onNodeWithContentDescription("Message (312) 555-0197").performScrollTo().performClick(); did("messageNumber:1")
        rule.onNodeWithText("Harbor Clinic").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick(); did("back")
        rule.onNodeWithTag("tab-keypad").assertDoesNotExist()
    }
    @Test fun aPersonWithoutAPhotoOrAnyCalls() = show("person-color", MainView("person", person = one.copy(name = "Theo Brandt", tint = theo.tint, initials = "TB", photo = null, favorite = false,
        numbers = listOf(NumberLine("0", "(312) 555-0127", ""), NumberLine("1", "(312) 555-0128", "")), calls = null, facts = emptyList())), dark = true) {
        // Two numbers without a label: ask which one.
        rule.onNodeWithContentDescription("Call Theo Brandt").performClick(); did("callNumber:")
        rule.onNodeWithContentDescription("Add to favorites").performClick(); did("star")
    }
    @Test fun aNumberNobodyKnowsIsGrayByDayToo() = show("recents-missed-unknown-light", MainView("recents", recents = recents.copy(
        missed = missed.copy(call = call("m", null, CallKind.Missed, "4:12 PM"), title = "(312) 555-0188 called", photo = null)))) { rule.onNodeWithContentDescription("(312) 555-0188 called").assertIsDisplayed() }
    @Test fun aPersonWithLargeText() = show("person-large-text", MainView("person", person = one), scale = 2f) { rule.onNodeWithContentDescription("Call Nora Field").performScrollTo().assertIsDisplayed() }

    @Test fun recentsInDark() = show("recents-dark", MainView("recents", recents = recents), dark = true)
    @Test fun recentsWithLargeText() = show("recents-large-text", MainView("recents", recents = recents), scale = 2f) {
        rule.onNodeWithTag("tab-recents").assertIsDisplayed()
        rule.onNodeWithText("Nora Field").assertIsDisplayed()
    }
    @Test fun recentsNeedPermission() = show("recents-permission", MainView("recents", recents = recents.copy(allowed = false, any = false, days = emptyList()))) {
        rule.onNodeWithText("Allow call history").performClick(); did("allow:calls")
    }
    @Test fun recentsWithoutCalls() = show("recents-none", MainView("recents", recents = recents.copy(any = false, days = emptyList()))) {
        rule.onNodeWithText("Quiet in here").assertIsDisplayed()
        rule.onNodeWithText("Open keypad").performClick(); did("tab:keypad")
    }
    @Test fun recentsFailedCanBeRetried() = show("recents-failed", MainView("recents", recents = recents.copy(failed = true, any = false, days = emptyList()))) {
        rule.onNodeWithText("Try again").performClick(); did("retry")
    }
    @Test fun recentsSearchFindsNothing() = show("recents-search", MainView("recents", recents = recents.copy(searching = true, term = "zz", days = emptyList()))) {
        rule.onNodeWithText("Nothing here").assertIsDisplayed()
        rule.onNodeWithContentDescription("Clear search").performClick(); did("callTerm:")
    }

    @Test fun peopleOpenCallAndSearch() = show("people", MainView("contacts", people = people)) {
        rule.onNodeWithText("Amara Cole").performClick(); did("openPerson:p0")
        rule.onNodeWithText("Amara Cole").performSemanticsAction(SemanticsActions.OnLongClick); did("morePerson:p0")
        rule.onNodeWithContentDescription("New contact").performClick(); did("newPerson")
        rule.onNodeWithContentDescription("Search names and numbers").performTextInput("n"); did("peopleTerm:n")
    }
    @Test fun peopleSayWhoIsLeftOut() = show("people-one-book", MainView("contacts", people = people.copy(source = "Family book", people = people.people.take(3), favorites = emptyList()))) {
        rule.onNodeWithText("Family book").assertIsDisplayed().performClick(); did("chooseSource")
        rule.onNodeWithContentDescription("Open Contacts").performClick(); did("openContacts")
    }
    @Test fun theLetterIndexStaysBesideTheNames() = show("people-index", MainView("contacts", people = people)) {
        val index = rule.onNodeWithTag("letters").fetchSemanticsNode().boundsInRoot
        val above = rule.onNodeWithContentDescription("Call Grandma June").fetchSemanticsNode().boundsInRoot
        assertTrue("The index covers what is above the names", index.top >= above.bottom - 1f)
        // Half way down the index is half way through the letters.
        rule.onNodeWithTag("letters").performTouchInput { click(center) }
        rule.waitForIdle()
        rule.onNodeWithText("Ines Park").assertIsDisplayed()
        rule.onNodeWithText("Amara Cole").assertDoesNotExist()
        capture("people-index-used")
    }
    @Test fun peopleInDark() = show("people-dark", MainView("contacts", people = people), dark = true)
    @Test fun peopleWithLargeText() = show("people-large-text", MainView("contacts", people = people), scale = 2f)
    @Test fun peopleNeedPermission() = show("people-permission", MainView("contacts", people = people.copy(allowed = false, connected = false, favorites = emptyList(), people = emptyList()))) {
        rule.onNodeWithText("Connect your family book").performClick(); did("connectSource")
        rule.onNodeWithText("Allow contacts").performClick(); did("allow:contacts")
    }
    @Test fun choosingSomeoneForAKey() = show("people-choosing", MainView("contacts", people = people.copy(pickingFor = 3))) {
        rule.onNodeWithText("Choose someone for 3").assertIsDisplayed()
        rule.onNodeWithText("Ben Okafor").performClick(); did("openPerson:p1")
        rule.onNodeWithText("Type a number").performClick(); did("typeNumberForSpeedDial")
        rule.onNodeWithTag("tab-keypad").assertDoesNotExist()
    }

    @Test fun settingsList() = show("settings", MainView("settings", settings = settings)) {
        rule.onNodeWithText("Change").performClick(); did("phoneApp")
        rule.onNodeWithText("Quiet callers").performScrollTo().performClick(); did("page:screening")
        rule.onNodeWithText("When someone calls").performScrollTo().performClick(); did("page:calls")
        rule.onNodeWithTag("tab-keypad").assertDoesNotExist()
    }
    @Test fun settingsInDarkBeforeTheFirstSetup() = show("settings-dark", MainView("settings", settings = settings.copy(phoneApp = false, declined = true)), dark = true) {
        rule.onNodeWithText("Set up").performClick(); did("phoneApp")
        rule.onNodeWithText("Open app info").performClick(); did("appInfo")
    }
    @Test fun whatDialerCanSee() = show("settings-access", MainView("settings", "privacy", access = AccessView(listOf(
        AccessLine("contacts", R.drawable.ui_contacts, "Contacts", "To show who is calling", true),
        AccessLine("sim", R.drawable.ui_card_sim, "SIM details", "Only to pick a SIM or voicemail", false)), 4))) {
        rule.onNodeWithText("SIM details").performClick(); did("allow:sim")
        rule.onNodeWithText("Clear everything Dialer saved").performScrollTo().performClick(); did("clearEverything")
    }
    @Test fun speedDialPage() = show("settings-speed", MainView("settings", "speed", speed = (2..9).map { SpeedLine(it, when (it) { 2 -> june; 5 -> theo; else -> null }) })) {
        rule.onNodeWithContentDescription("2, Grandma June. Change").performClick(); did("speedSlot:2")
        rule.onNodeWithContentDescription("3, choose someone").performClick(); did("speedSlot:3")
        rule.onNodeWithContentDescription("1, voicemail").performClick(); did("voicemail")
    }
    @Test fun speedDialPageInDark() = show("settings-speed-dark", MainView("settings", "speed", speed = (2..9).map { SpeedLine(it, when (it) { 2 -> june; 5 -> theo; 7 -> nora; else -> null }) }), dark = true)
    @Test fun lookPage() = show("settings-look", MainView("settings", "look", look = LookView(AppTheme.Phone, true, true))) {
        rule.onNodeWithText("Dark").performClick(); did("theme:Dark")
        rule.onNodeWithText("Full-screen photos").performScrollTo().performClick(); did("fullPhoto:false")
        rule.onNodeWithText("Names in widgets").performScrollTo().performClick(); did("widgetNames:false")
    }
    private fun options(full: Boolean = false) = MainView("settings", "calls", options = OptionsView(full, full, true, ExtraButton.Message, true, true, 10, face))
    @Test fun whenSomeoneCalls() = show("settings-calls", options()) {
        rule.onNodeWithText("Full screen").performClick(); did("fullWhenInUse:true")
        rule.onNodeWithText("Answer by").performClick(); did("answerByTap:true")
        rule.onNodeWithText("Show who it is when locked").performScrollTo().performClick(); did("showWhenLocked:false")
        rule.onNodeWithText("Extra button").performScrollTo().performClick(); did("extraButton")
        rule.onNodeWithText("Mute and Speaker").performScrollTo().performClick(); did("callButtons:false")
        rule.onNodeWithText("Missed calls").performScrollTo().performClick(); did("missedNotice:false")
        rule.onNodeWithText("10 minutes").performScrollTo().performClick(); did("reminder")
        rule.onNodeWithText("Ringtone and vibration").performScrollTo().performClick(); did("sounds")
        rule.onNodeWithText("Try it with a test call").performScrollTo().performClick(); did("tryCall")
    }
    @Test fun whenSomeoneCallsInDark() = show("settings-calls-dark", options(true).let { it.copy(options = it.options!!.copy(face = null)) }, dark = true) { rule.onNodeWithText("Buttons").assertIsDisplayed() }
    @Test fun whenSomeoneCallsWithLargeText() = show("settings-calls-large-text", options(), scale = 2f) { rule.onNodeWithText("Try it with a test call").performScrollTo().assertIsDisplayed() }
    @Test fun lookPageInDark() = show("settings-look-dark", MainView("settings", "look", look = LookView(AppTheme.Dark, true, true)), dark = true)
    @Test fun lookPageWithLargeText() = show("settings-look-large-text", MainView("settings", "look", look = LookView(AppTheme.Light, true, true)), scale = 2f) { rule.onNodeWithText("Dark").assertIsDisplayed() }
    @Test fun screenshotsPage() = show("settings-screenshots", MainView("settings", "screenshots", screenshots = ScreenshotsView(GoreeScreenshotMode.Always, false, true, true))) {
        rule.onNodeWithText("Block").performClick(); did("screenshots:Block")
        rule.onNodeWithText("Allow there too").performScrollTo().performClick(); did("signInScreenshots:true")
        rule.onNodeWithText("Show Dialer’s picture").performScrollTo().performClick(); did("pictureInRecents:false")
    }
    @Test fun screenshotsBlocked() = show("settings-screenshots-blocked", MainView("settings", "screenshots", screenshots = ScreenshotsView(GoreeScreenshotMode.Block, false, true, true)), dark = true) {
        rule.onNodeWithText("Allow there too").assertDoesNotExist()
    }
    @Test fun helpPage() = show("settings-help", MainView("settings", "help", help = HelpView("0.0.0"))) {
        rule.onNodeWithText("Show the tips again").performClick(); did("showTips")
        rule.onNodeWithText("Questions and answers").performClick(); did("page:questions")
        rule.onNodeWithText("How Dialer works").performClick(); did("open:guide")
        rule.onNodeWithText("Report a security problem").performScrollTo().performClick(); did("open:security")
    }

    private val answers = MainView("settings", "questions")
    @Test fun questionsPage() = show("settings-questions", answers) {
        rule.onNodeWithText("Check my settings").performClick(); did("page:")
        // One answer is open at a time, and each can be closed again.
        rule.onNodeWithText("Names are missing").performClick()
        rule.onNodeWithText("Check my settings").assertDoesNotExist()
        rule.onNodeWithText("What Dialer can see").performClick(); did("page:privacy")
        rule.onNodeWithText("Names are missing").performClick()
        rule.onNodeWithText("What Dialer can see").assertDoesNotExist()
        for (question in Questions) rule.onNodeWithText(question.title).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("How do I use another phone app?").performClick()
        rule.onNodeWithText("Open Settings").performScrollTo().performClick(); did("page:")
    }
    @Test fun questionsPageInDark() = show("settings-questions-dark", answers, dark = true)
    @Test fun questionsPageWithLargeText() = show("settings-questions-large-text", answers, scale = 2f) { rule.onNodeWithText("Check my settings").performScrollTo().assertIsDisplayed() }

    private val may = listOf(AccessLine("contacts", R.drawable.ui_contacts, "Contacts", "To show who is calling", true),
        AccessLine("calls", R.drawable.ui_clock, "Call history", "To fill Calls", false), AccessLine("notifications", R.drawable.call_phone_fill, "Notifications", "To answer from anywhere", false))
    private fun setup(step: SetupStep, phoneApp: Boolean = false) = MainView("setup", setup = SetupView(step, SetupStep.entries, phoneApp, may))
    @Test fun setupSaysHello() = show("setup-1", setup(SetupStep.Hello)) { rule.onNodeWithText("Start").performClick(); did("setupNext") }
    @Test fun setupOffersThePhoneApp() = show("setup-2", setup(SetupStep.PhoneApp)) {
        rule.onNodeWithText("Make Dialer my phone app").performClick(); did("phoneApp")
        rule.onNodeWithText("Not now").performClick(); did("setupNext")
    }
    @Test fun setupAsksForEachPermission() = show("setup-3", setup(SetupStep.Access)) {
        rule.onNodeWithText("Allowed").assertIsDisplayed()
        rule.onNodeWithContentDescription("Allow Call history").performClick(); did("allow:calls")
        rule.onNodeWithText("Continue").performClick(); did("setupNext")
    }
    @Test fun setupIsReady() = show("setup-4", setup(SetupStep.Ready)) { rule.onNodeWithText("Open Dialer").performClick(); did("setupNext") }
    @Test fun setupWithLargeText() = show("setup-large-text", setup(SetupStep.Access), scale = 2f) { rule.onNodeWithText("Continue").performScrollTo().assertIsDisplayed() }

    @Test fun theFirstTipPointsAtTheKey() = show("tip-1", MainView("keypad", keypad = keypad), tip = 1) {
        rule.onNodeWithText("Hold 2 for Grandma").assertIsDisplayed()
        val key = rule.onNodeWithContentDescription("2, ABC. Hold for Grandma June").fetchSemanticsNode().boundsInRoot
        // The approved drawing has the tip above the key. It may only stand below when it does not fit there.
        // Check the whole bubble and pointer, not the position of its Next label on only one side.
        val bubble = rule.onNodeWithTag("tip-bubble", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val pointer = rule.onNodeWithTag("tip-pointer", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("The tip covers its key: bubble=$bubble key=$key", bubble.bottom <= key.top || bubble.top >= key.bottom)
        assertTrue("The pointer covers its key: pointer=$pointer key=$key", pointer.bottom <= key.top || pointer.top >= key.bottom)
        val available = rule.onNodeWithTag("tip").fetchSemanticsNode().boundsInRoot
        val room = key.top - available.top
        val above = bubble.height + with(rule.density) { 32.dp.toPx() } <= room || room > available.bottom - key.bottom
        assertTrue("The tip must stand above its key when it fits, or else where there is more room", if (above) bubble.bottom <= key.top && pointer.bottom <= key.top else bubble.top >= key.bottom && pointer.top >= key.bottom)
        assertTrue("The pointer does not point toward its key", pointer.center.x in key.left..key.right)
        rule.onNodeWithText("Next").assertIsDisplayed()
        // Nothing behind a tip can be pressed by accident.
        rule.onNodeWithTag("tip").performTouchInput { click(bottomCenter) }
        assertTrue(pressed.isEmpty())
        rule.onNodeWithText("Next").performClick(); did("nextTip")
    }
    @Test fun theSecondTipPointsAtTheField() = show("tip-2", typing(), draft = "667", tip = 2) { rule.onNodeWithText("Got it").assertIsDisplayed().performClick(); did("nextTip") }
    @Test fun aTipInDark() = show("tip-1-dark", MainView("keypad", keypad = keypad.copy(speed = emptyMap())), dark = true, tip = 1) { rule.onNodeWithText("Hold 2 for someone").assertIsDisplayed() }
    @Test fun aTipWithLargeText() = show("tip-1-large-text", MainView("keypad", keypad = keypad), scale = 2f, tip = 1) { rule.onNodeWithText("Next").performScrollTo().assertIsDisplayed() }
    private fun typing() = MainView("keypad", keypad = typed)
    @Test fun quietCallersPage() = show("settings-quiet", MainView("settings", "screening", quiet = QuietView(true, true,
        listOf(QuietLine("+13125550188", "(312) 555-0188", "", "Declined today"), QuietLine("+13125550173", "(312) 555-0173", "Moss Hardware", "")), 2, false, 0))) {
        rule.onNodeWithContentDescription("Remove Moss Hardware").performClick(); did("removeQuiet:+13125550173")
        rule.onNodeWithText("Keep these callers quiet").performClick(); did("quiet:false")
    }
    @Test fun contactsSourcePage() = show("settings-contacts", MainView("settings", "radicale", source = SourceView(true, true, false, "dav.example.com", 214, "Connected", "Updated 10:06 AM",
        true, true, true, 38, listOf(BookLine("a", "Family", true, 214), BookLine("b", "Work", false))))) {
        rule.onNodeWithText("Refresh now").performClick(); did("refreshSource")
        rule.onNodeWithText("Work").performScrollTo().performClick(); did("book:b:true")
    }
    @Test fun contactsSourceBeforeConnecting() = show("settings-contacts-none", MainView("settings", "radicale", source = SourceView(false, false, false, "", 0, "Not connected", "", false, false,
        false, 0, emptyList()))) { rule.onNodeWithText("Connect").performClick(); did("connectSource") }
}
