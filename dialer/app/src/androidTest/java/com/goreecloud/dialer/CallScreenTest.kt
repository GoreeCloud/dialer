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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
        override fun message() { pressed.add("message") }
        override fun silence() { pressed.add("silence") }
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

    private val dusk = 0xFF3A1A22L
    private fun ringing(photo: ImageBitmap? = null) = CallView(CallPhase.Ringing, "Nora Field", "Calling from a mobile",
        PersonTint.Coral, "NF", photo, dusk, canMessage = true)
    private fun talking(photo: ImageBitmap? = null) = CallView(CallPhase.Active, "Nora Field", "",
        PersonTint.Coral, "NF", photo, dusk, connectedAt = System.currentTimeMillis() - 252_000, sound = twoSounds,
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
                            DialerTheme(reduceMotion = true) {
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
        rule.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertEquals(listOf(expected), pressed.toList())
        pressed.clear()
    }
    private fun said(label: String, expected: String) {
        rule.onNodeWithContentDescription(label).assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertEquals(listOf(expected), pressed.toList())
        pressed.clear()
    }
    private fun slide(to: Float) {
        rule.onNodeWithTag("slide-to-answer").performTouchInput { swipe(Offset(60.dp.toPx(), centerY), Offset(60.dp.toPx() + (width - 118.dp.toPx()) * to, centerY), 400) }
        rule.waitForIdle()
    }

    @Test fun slidingAnswersAndNothingLessDoes() = show("ringing-photo", ringing(nora)) {
        rule.onNodeWithContentDescription("Nora Field").assertIsDisplayed()
        rule.onNodeWithText("Calling from a mobile").assertIsDisplayed()
        // A touch, and a slide that stops early, must not answer.
        rule.onNodeWithTag("slide-to-answer").performTouchInput { click(Offset(60.dp.toPx(), centerY)) }
        slide(.35f)
        assertTrue("Answered too early: $pressed", pressed.isEmpty())
        slide(1f)
        assertEquals(listOf("answer"), pressed.toList()); pressed.clear()
        said("Decline", "decline")
        said("Decline and write a message", "message")
        said("Silence", "silence")
        rule.onNodeWithContentDescription("Silenced").assertIsNotEnabled()
    }
    @Test fun aHastyPullOnABusyPhoneStillAnswers() = show("ringing-hasty", ringing(nora)) {
        // The whole pull arrives at once, as it does when the phone could not draw in between.
        rule.onNodeWithTag("slide-to-answer").performTouchInput {
            down(Offset(60.dp.toPx(), centerY))
            val end = width - 20.dp.toPx()
            for (step in 1..6) moveTo(Offset(60.dp.toPx() + (end - 60.dp.toPx()) * step / 6, centerY), delayMillis = 1)
            advanceEventTime(300); up()
        }
        rule.waitForIdle()
        assertEquals(listOf("answer"), pressed.toList())
    }
    @Test fun aScreenReaderGetsAPlainButton() = show("ringing-for-a-reader", ringing(nora)) {
        rule.onNodeWithContentDescription("Answer").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("answer"), pressed.toList())
    }
    @Test fun twoLargeButtonsInPlaceOfTheSlider() = show("ringing-buttons", ringing(nora).copy(answerByTap = true)) {
        rule.onNodeWithTag("slide-to-answer").assertDoesNotExist()
        press("Answer", "answer")
        press("Decline", "decline")
        said("Decline and write a message", "message")
    }
    @Test fun ringingWithASquarePhoto() = show("ringing-square-photo", ringing(square)) { said("Decline", "decline") }
    @Test fun ringingFromHome() = show("ringing-june", ringing(june).copy(name = "Grandma June", line = "Calling from home", ground = 0xFF24382BL)) { said("Decline", "decline") }
    @Test fun ringingOnALockedPhoneThatHidesTheCaller() = show("ringing-hidden", CallView(CallPhase.Ringing, "Incoming call",
        "Unlock to see who it is", PersonTint.Sea, hidden = true, canMessage = true)) {
        rule.onNodeWithText("Unlock to see who it is").assertIsDisplayed()
        slide(1f)
        assertEquals(listOf("answer"), pressed.toList())
    }
    @Test fun ringingWithoutAPhotoUsesTheColor() = show("ringing-color", ringing().copy(name = "Harbor Clinic", line = "Calling from work", tint = PersonTint.Plum, initials = "HC")) { said("Decline", "decline") }
    @Test fun ringingWithoutAPhotoInDark() = show("ringing-color-dark", ringing(), dark = true) { said("Decline", "decline") }
    @Test fun aVeryWideLetterStaysInside() = show("ringing-wide-letter", ringing().copy(name = "Mateo Ruiz", tint = PersonTint.Amber, initials = "MR")) { said("Decline", "decline") }
    @Test fun unknownCallerIsGray() = show("ringing-unknown", CallView(CallPhase.Ringing, "(312) 555-0188", "Not in your contacts", canMessage = true)) {
        rule.onNodeWithContentDescription("(312) 555-0188").assertIsDisplayed()
        said("Decline", "decline")
    }
    @Test fun aWithheldNumberCannotBeWrittenTo() = show("ringing-private", CallView(CallPhase.Ringing, "Private caller")) {
        rule.onNodeWithContentDescription("Decline and write a message").assertDoesNotExist()
        said("Silence", "silence")
    }
    @Test fun smallPhotoWhenFullScreenIsOff() = show("ringing-photo-in-circle", ringing(square).copy(fullPhoto = false)) { said("Decline", "decline") }

    @Test fun onACallEveryButtonWorks() = show("active-photo", talking(nora)) { ui ->
        rule.onNodeWithText("04:", substring = true).assertIsDisplayed()
        press("Mute", "mute")
        press("Hold", "hold")
        press("Add", "add")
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
        said("Decline", "decline")
    }
    @Test fun twoCallsMergeAndSwap() = show("two-calls", talking(nora).copy(held = HeldRow("Theo Brandt", PersonTint.Leaf, "TB", true, true))) {
        rule.onNodeWithText("Theo Brandt").assertIsDisplayed()
        press("Merge", "merge")
        press("Swap", "swap")
    }
    @Test fun whileCallingControlsThatCannotWorkAreOff() = show("calling", talking().copy(phase = CallPhase.Calling, connectedAt = 0,
        canHold = false, canAdd = false, canType = false)) {
        rule.onNodeWithText("Calling…").assertIsDisplayed()
        for (label in listOf("Hold", "Add", "Keypad")) rule.onNodeWithText(label).assertIsNotEnabled()
        press("End call", "end")
    }
    @Test fun callingSomebodyWithAPhoto() = show("calling-photo", talking(nora).copy(phase = CallPhase.Calling, connectedAt = 0, canHold = false, canAdd = false, canType = false)) { press("End call", "end") }
    @Test fun aCallOnHoldSaysSo() = show("held", talking(nora).copy(phase = CallPhase.Held)) { rule.onNodeWithText("On hold").assertIsDisplayed(); press("Resume", "hold") }
    @Test fun twoCallsWithoutPhotosInDark() = show("two-calls-color-dark", talking().copy(held = HeldRow("Theo Brandt", PersonTint.Leaf, "TB", false, true)), dark = true) {
        press("Swap", "swap")
        rule.onNodeWithText("Merge").assertDoesNotExist()
    }
    @Test fun twoCallsWithLargeText() = show("two-calls-large-text", talking(nora).copy(held = HeldRow("Theo Brandt", PersonTint.Leaf, "TB", true, true)), scale = 2f) { press("Swap", "swap"); press("End call", "end") }
    @Test fun aLongRowOfTonesStaysInSight() = show("keypad-long", talking().copy(tint = PersonTint.Plum), setup = { it.keypad = true; it.typed = "4015550142#77" }) { rule.onNodeWithText("4015550142#77").assertIsDisplayed() }
    @Test fun whereToHearInDark() = show("sound-dark", talking(nora).copy(sound = threeSounds), dark = true, setup = { it.soundOpen = true })
    @Test fun keypadSendsTonesAndShowsThem() = show("keypad", talking(nora), setup = { it.keypad = true }) { ui ->
        // The last row of keys must stay clear of Hide keypad and End call.
        val keys = rule.onNodeWithTag("tone-keys", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val hide = rule.onNodeWithText("Hide keypad").fetchSemanticsNode().boundsInRoot
        assertTrue("The keys cover Hide keypad: keys=$keys hide=$hide", keys.bottom <= hide.top)
        rule.onNodeWithContentDescription("Tone 2").performClick()
        rule.onNodeWithContentDescription("Tone #").performClick()
        assertEquals(listOf("tone:2", "tone:#"), pressed.toList())
        assertEquals("2#", ui.typed)
        rule.onNodeWithText("End call").assertIsDisplayed()
        rule.onNodeWithText("Hide keypad").performClick()
        rule.waitForIdle()
        assertFalse(ui.keypad)
        assertEquals("", ui.typed)
    }
    @Test fun whereToHearWithoutAPhoto() = show("sound-color", talking().copy(sound = threeSounds, tint = PersonTint.Plum), setup = { it.soundOpen = true })
    @Test fun moreThanTwoSoundsOpenTheList() = show("sound", talking(nora).copy(sound = threeSounds), setup = { it.soundOpen = true }) { ui ->
        rule.onNodeWithText("Where to hear the call").assertIsDisplayed()
        // Nothing behind the list can be read out or pressed.
        rule.onNodeWithText("End call").assertDoesNotExist()
        rule.onNodeWithText("Your earbuds").performClick()
        assertEquals(listOf("sound:b"), pressed.toList())
        assertFalse(ui.soundOpen)
    }
}
