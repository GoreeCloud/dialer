package com.goreecloud.dialer

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.ui.material3.GoreeAccent
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/** Every state of the call screen with invented people and drawn faces. No call is placed. */
@RunWith(AndroidJUnit4::class)
class CallScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val pressed = mutableListOf<String>()
    /** Somebody who has used Dialer before: no guide and no tips in the way. */
    @Before fun notTheFirstTime() { FirstUse(InstrumentationRegistry.getInstrumentation().targetContext).apply { setupDone = true; tipsDone = true } }
    private val actions = object : CallActions {
        override fun answer() { pressed.add("answer") }
        override fun decline() { pressed.add("decline") }
        override fun end() { pressed.add("end") }
        override fun mute() { pressed.add("mute") }
        override fun hold() { pressed.add("hold") }
        override fun addCall() { pressed.add("add") }
        override fun merge() { pressed.add("merge") }
        override fun swap() { pressed.add("swap") }
        override fun sound(id: String) { pressed.add("sound:$id") }
        override fun tone(digit: Char) { pressed.add("tone:$digit") }
    }
    private val nora: ImageBitmap by lazy {
        instrumentation.context.assets.open("nora.jpg").use { requireNotNull(BitmapFactory.decodeStream(it)).asImageBitmap() }
    }
    private val square: ImageBitmap by lazy {
        val whole = instrumentation.context.assets.open("nora.jpg").use { requireNotNull(BitmapFactory.decodeStream(it)) }
        Bitmap.createBitmap(whole, 0, 180, 1080, 1080).asImageBitmap()
    }
    private val june: ImageBitmap by lazy {
        instrumentation.context.assets.open("june.webp").use { requireNotNull(BitmapFactory.decodeStream(it)).asImageBitmap() }
    }
    private val twoSounds = listOf(SoundChoice("e", "Phone", "Held to your ear", SoundKind.Phone, true),
        SoundChoice("s", "Speaker", "Everyone near you hears it", SoundKind.Speaker, false))
    private val threeSounds = twoSounds + SoundChoice("b", "Your earbuds", "Bluetooth", SoundKind.Bluetooth, false)

    private fun ringing(photo: ImageBitmap? = null) = CallView(CallPhase.Ringing, "Nora Field", "Mobile · (312) 555-0142",
        PersonTint.Coral, "NF", photo)
    private fun talking(photo: ImageBitmap? = null) = CallView(CallPhase.Active, "Nora Field", "Mobile · (312) 555-0142",
        PersonTint.Coral, "NF", photo, connectedAt = System.currentTimeMillis() - 252_000, sound = twoSounds,
        canHold = true, canAdd = true, canType = true)

    private fun show(name: String, view: CallView, dark: Boolean = false, scale: Float = 1f, setup: (CallUi) -> Unit = {}, check: (CallUi) -> Unit = {}) {
        pressed.clear()
        val ui = CallUi().apply { this.view = view; setup(this) }
        ActivityScenario.launch(DialerActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val shown = Configuration(activity.resources.configuration).apply {
                    uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or
                        if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                }
                activity.setContentView(ComposeView(activity).apply {
                    setContent {
                        CompositionLocalProvider(LocalConfiguration provides shown,
                            LocalDensity provides Density(LocalDensity.current.density, scale)) {
                            GoreeCloudExpressiveTheme(accent = GoreeAccent.Lagoon, dynamicWallpaperColors = false, reduceMotion = true) {
                                CallScreen(ui, actions)
                            }
                        }
                    }
                })
            }
            rule.waitForIdle()
            instrumentation.waitForIdleSync()
            // The picture is taken from the screen, one or two frames after the tree is ready.
            Thread.sleep(600)
            capture(name)
            check(ui)
        }
    }

    private fun capture(name: String) {
        // A blank picture on an accelerated emulator is missing evidence, not a failed call screen.
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val folder = instrumentation.targetContext.getExternalFilesDir("screenshots") ?: return
        folder.mkdirs()
        FileOutputStream(File(folder, "call-$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun press(label: String, expected: String) {
        rule.onNodeWithText(label).assertIsDisplayed().performClick()
        assertEquals(listOf(expected), pressed.toList())
        pressed.clear()
    }

    @Test fun ringingOverAPhotoAnswersAndDeclines() = show("ringing-photo", ringing(nora)) {
        rule.onNodeWithContentDescription("Nora Field").assertIsDisplayed()
        rule.onNodeWithText("Incoming call").assertIsDisplayed()
        press("Answer", "answer")
        press("Decline", "decline")
    }
    @Test fun ringingWithASquarePhoto() = show("ringing-square-photo", ringing(square)) { press("Answer", "answer") }
    @Test fun ringingOnALockedPhoneWithItsPhoto() = show("ringing-locked", ringing(june).copy(name = "Grandma June",
        line = "Mobile · (312) 555-0110", locked = true)) {
        rule.onNodeWithText("Incoming call, phone locked").assertIsDisplayed()
        press("Decline", "decline")
    }
    @Test fun ringingOnALockedPhoneThatHidesTheCaller() = show("ringing-hidden", CallView(CallPhase.Ringing, "Incoming call",
        "Unlock to see who it is", PersonTint.Sea, locked = true, hidden = true)) {
        rule.onNodeWithText("Phone locked").assertIsDisplayed()
        press("Answer", "answer")
    }
    @Test fun ringingWithoutAPhotoUsesTheColor() = show("ringing-color", ringing()) { press("Answer", "answer") }
    @Test fun ringingWithoutAPhotoInDark() = show("ringing-color-dark", ringing(), dark = true) { press("Decline", "decline") }
    @Test fun unknownCallerIsGray() = show("ringing-unknown", CallView(CallPhase.Ringing, "(312) 555-0188", "Not in your contacts")) {
        rule.onNodeWithContentDescription("(312) 555-0188").assertIsDisplayed()
        press("Decline", "decline")
    }
    @Test fun smallPhotoWhenFullScreenIsOff() = show("ringing-photo-in-circle", ringing(square).copy(fullPhoto = false)) { press("Answer", "answer") }

    @Test fun onACallEveryButtonWorks() = show("active-photo", talking(nora)) { ui ->
        rule.onNodeWithText("04:", substring = true).assertIsDisplayed()
        press("Mute", "mute")
        press("Hold", "hold")
        press("Add call", "add")
        press("Speaker", "sound:s")
        press("End call", "end")
        rule.onNodeWithText("Keypad").performClick()
        rule.waitForIdle()
        assertTrue(ui.keypad)
    }
    @Test fun onACallWithoutAPhoto() = show("active-color", talking()) { press("End call", "end") }
    @Test fun onACallInDarkWithTheMicrophoneOff() = show("active-color-dark", talking().copy(muted = true), dark = true) { press("Muted", "mute") }
    @Test fun largeTextKeepsEveryButton() = show("active-large-text", talking(nora), scale = 2f) {
        press("Mute", "mute")
        press("End call", "end")
    }
    @Test fun largeTextWhileRinging() = show("ringing-large-text", ringing(nora).copy(name = "Alexandria Featherstonehaugh"), scale = 2f) {
        press("Answer", "answer")
    }
    @Test fun twoCallsMergeAndSwap() = show("two-calls", talking(nora).copy(held = HeldRow("Theo Brandt", PersonTint.Leaf, "TB", true, true))) {
        rule.onNodeWithText("Theo Brandt").assertIsDisplayed()
        press("Merge", "merge")
        press("Swap", "swap")
    }
    @Test fun whileCallingControlsThatCannotWorkAreOff() = show("calling", talking().copy(phase = CallPhase.Calling, connectedAt = 0,
        canHold = false, canAdd = false, canType = false)) {
        rule.onNodeWithText("Calling…").assertIsDisplayed()
        for (label in listOf("Hold", "Add call", "Keypad")) rule.onNodeWithText(label).assertIsNotEnabled()
        press("End call", "end")
    }
    @Test fun twoCallsWithoutPhotosInDark() = show("two-calls-color-dark", talking().copy(held = HeldRow("Theo Brandt", PersonTint.Leaf, "TB", false, true)), dark = true) {
        press("Swap", "swap")
        rule.onNodeWithText("Merge").assertDoesNotExist()
    }
    @Test fun twoCallsWithLargeText() = show("two-calls-large-text", talking(nora).copy(held = HeldRow("Theo Brandt", PersonTint.Leaf, "TB", true, true)), scale = 2f) { press("Swap", "swap"); press("End call", "end") }
    @Test fun aLongRowOfTonesStaysInSight() = show("keypad-long", talking().copy(tint = PersonTint.Plum), setup = { it.keypad = true; it.typed = "4015550142#77" }) { rule.onNodeWithText("4015550142#77").assertIsDisplayed() }
    @Test fun whereToHearInDark() = show("sound-dark", talking(nora).copy(sound = threeSounds), dark = true, setup = { it.soundOpen = true })
    @Test fun keypadSendsTonesAndShowsThem() = show("keypad", talking(nora), setup = { it.keypad = true }) { ui ->
        // As drawn, the keys stand at the bottom: below them only Hide keypad and the edge of the screen.
        val screen = rule.onNodeWithTag("call-screen").fetchSemanticsNode().boundsInRoot
        val keys = rule.onNodeWithTag("tone-keys", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("The keys do not reach the bottom: keys=$keys screen=$screen", screen.bottom - keys.bottom < with(rule.density) { 170.dp.toPx() })
        rule.onNodeWithContentDescription("Tone 2").performClick()
        rule.onNodeWithContentDescription("Tone #").performClick()
        assertEquals(listOf("tone:2", "tone:#"), pressed.toList())
        assertEquals("2#", ui.typed)
        rule.onNodeWithContentDescription("End call").assertIsDisplayed()
        rule.onNodeWithText("Hide keypad").performClick()
        rule.waitForIdle()
        assertFalse(ui.keypad)
        assertEquals("", ui.typed)
    }
    @Test fun moreThanTwoSoundsOpenTheList() = show("sound", talking(nora).copy(sound = threeSounds), setup = { it.soundOpen = true }) { ui ->
        rule.onNodeWithText("Where to hear\nthe call").assertIsDisplayed()
        // Nothing behind the list can be read out or pressed.
        rule.onNodeWithText("End call").assertDoesNotExist()
        rule.onNodeWithText("Your earbuds").performClick()
        assertEquals(listOf("sound:b"), pressed.toList())
        assertFalse(ui.soundOpen)
    }
}
