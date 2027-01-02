package com.goreecloud.dialer

import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.goreecloud.ui.material3.GoreeScreenshotMode

/** What the main screens show. No Android provider, Telecom or network object, so a test can draw every state. */
internal data class PersonLine(
    val id: String, val name: String, val detail: String,
    val tint: PersonTint, val initials: String?, val photo: ImageBitmap? = null,
    val callable: Boolean = true, val nameMark: IntRange? = null, val detailMark: IntRange? = null)

internal enum class CallKind(val label: String, @DrawableRes val icon: Int) {
    Missed("Missed", R.drawable.ui_phone_missed),
    Incoming("Incoming", R.drawable.ui_arrow_down_left),
    Outgoing("Outgoing", R.drawable.ui_arrow_up_right),
    Declined("Declined", R.drawable.call_phone_off),
    Blocked("Blocked", R.drawable.ui_bell_off),
    Other("Call", R.drawable.call_phone)
}

internal data class CallLine(
    val id: String, val title: String, val known: Boolean, val count: Int, val kind: CallKind, val length: String?,
    val time: String, val callable: Boolean, val tint: PersonTint, val initials: String?, val photo: ImageBitmap? = null, val seconds: Long = 0)
/** The caller on top of Calls. [ground] is the dark color beside the photo. */
internal data class MissedLine(val call: CallLine, val title: String, val detail: String, val photo: ImageBitmap? = null, val ground: Long = 0xFF1C2628L)
internal data class CallDay(val title: String, val calls: List<CallLine>)

/** [direct] is the one person the Call button offers, when what was typed can only mean them. */
internal data class KeypadView(val matches: List<PersonLine>, val favorites: List<PersonLine>, val speed: Map<Int, PersonLine>, val direct: PersonLine? = null)
internal data class RecentsView(val allowed: Boolean, val loading: Boolean, val failed: Boolean, val any: Boolean,
    val filter: String, val searching: Boolean, val term: String, val days: List<CallDay>, val missed: MissedLine? = null)
internal data class PeopleView(val allowed: Boolean, val connected: Boolean, val loading: Boolean, val failed: Boolean,
    val source: String, val updated: String?, val term: String, val favorites: List<PersonLine>,
    val people: List<PersonLine>, val pickingFor: Int? = null)

internal data class NumberLine(val id: String, val number: String, val label: String)
internal data class CallBrief(val kind: CallKind, val moment: String, val length: String?, val seconds: Long)
/** One person. [calls] is null while Dialer may not read the call history. */
internal data class PersonView(val name: String, val tint: PersonTint, val initials: String?, val photo: ImageBitmap?, val favorite: Boolean, val canStar: Boolean,
    val numbers: List<NumberLine>, val calls: List<CallBrief>?, val facts: List<Pair<String, String>>, val hasMore: Boolean,
    /** The dark color of the photo itself. */
    val ground: Long = 0xFF1C2628L)

internal data class SettingsView(val phoneApp: Boolean, val phoneAppPossible: Boolean, val declined: Boolean, val options: String,
    val speedDial: String, val quiet: String, val source: String, val look: String, val screenshots: String)
/** How Dialer looks: like the phone, or always light or dark. */
internal enum class AppTheme(val title: String, val spoken: String) { Phone("Same as phone", "Same as phone"), Light("Light", "Always light"), Dark("Dark", "Always dark") }
internal data class LookView(val theme: AppTheme, val fullPhoto: Boolean, val widgetNames: Boolean)
/** What the third button beside Answer and Decline does. */
internal enum class ExtraButton(val title: String) { Message("Message"), Silence("Silence"), None("None") }
/** When someone calls. [remind] is in minutes, 0 for never. [face] is only for the small picture on the page. */
internal data class OptionsView(val full: Boolean, val tap: Boolean, val whenLocked: Boolean, val extra: ExtraButton, val callButtons: Boolean,
    val missed: Boolean, val remind: Int, val face: ImageBitmap? = null)
internal data class ScreenshotsView(val mode: GoreeScreenshotMode, val signIn: Boolean, val inRecents: Boolean, val canHide: Boolean)
internal data class HelpView(val version: String)
internal data class AccessLine(val id: String, @DrawableRes val icon: Int, val title: String, val detail: String, val allowed: Boolean)
internal data class AccessView(val lines: List<AccessLine>, val favorites: Int)
internal data class SpeedLine(val slot: Int, val person: PersonLine?)
/** [written] is the number as people write it. [lately] says when they called last, if Dialer may know. */
internal data class QuietLine(val number: String, val written: String, val name: String, val lately: String)
internal data class QuietView(val possible: Boolean, val on: Boolean, val numbers: List<QuietLine>,
    val always: Int, val refuse: Boolean, val refused: Int)
internal data class BookLine(val id: String, val name: String, val on: Boolean, val people: Int = 0)
internal data class SourceView(val connected: Boolean, val saved: Boolean, val loading: Boolean, val server: String, val people: Int,
    val status: String, val updated: String, val auto: Boolean, val autoPossible: Boolean,
    val phoneAllowed: Boolean, val phonePeople: Int, val books: List<BookLine>)

/** Exactly one of the views is filled: the one for [tab] and, in Settings, [page]. Only recents, keypad and contacts are in the bar. */
internal data class MainView(
    val tab: String, val page: String = "", val callGoingOn: Boolean = false,
    val keypad: KeypadView? = null, val recents: RecentsView? = null, val people: PeopleView? = null,
    val person: PersonView? = null,
    val settings: SettingsView? = null, val access: AccessView? = null, val speed: List<SpeedLine>? = null,
    val quiet: QuietView? = null, val source: SourceView? = null, val look: LookView? = null, val options: OptionsView? = null,
    val screenshots: ScreenshotsView? = null, val help: HelpView? = null, val setup: SetupView? = null)

internal class MainUi {
    var view by mutableStateOf<MainView?>(null)
    var draft by mutableStateOf(TextFieldValue(""))
    /** Pixels at the bottom that Android's own navigation covers. */
    var below by mutableStateOf(0)
    /** Pixels at the top that the clock and battery cover. */
    var above by mutableStateOf(0)
    /** The tip on the keypad: 1, 2, or 0 for none. It points at where its key or field stands. */
    var tip by mutableStateOf(0)
    var keyAt by mutableStateOf<Rect?>(null)
    var numberAt by mutableStateOf<Rect?>(null)
    fun type(text: String) {
        val at = draft.selection
        val next = draft.text.replaceRange(at.min, at.max, text)
        draft = TextFieldValue(next, TextRange(at.min + text.length))
    }
    fun erase() {
        val at = draft.selection
        if (!at.collapsed) draft = TextFieldValue(draft.text.removeRange(at.min, at.max), TextRange(at.min))
        else if (at.min > 0) draft = TextFieldValue(draft.text.removeRange(at.min - 1, at.min), TextRange(at.min - 1))
    }
}

internal interface MainActions {
    fun tab(id: String)
    fun page(id: String)
    fun back()
    fun returnToCall()
    fun typed()
    fun call()
    fun chooseSim()
    fun saveTyped()
    fun voicemail()
    fun speedKey(slot: Int)
    fun callPerson(id: String)
    fun useMatch(id: String)
    fun filter(name: String)
    fun callCounts()
    fun searchCalls(open: Boolean)
    fun callTerm(text: String)
    fun callBack(id: String)
    fun message(id: String)
    fun allCalls(id: String)
    fun caller(id: String)
    fun allow(what: String)
    fun retry()
    fun chooseSource()
    fun openContacts()
    fun newPerson()
    fun peopleTerm(text: String)
    fun openPerson(id: String)
    fun morePerson(id: String)
    fun callNumber(id: String)
    fun messageNumber(id: String)
    fun star()
    fun personMenu()
    fun fullPhoto(on: Boolean)
    fun allCallsOfPerson()
    fun fullWhenInUse(on: Boolean)
    fun answerByTap(on: Boolean)
    fun extraButton()
    fun callButtons(on: Boolean)
    fun missedNotice(on: Boolean)
    fun reminder()
    fun sounds()
    fun tryCall()
    fun typeNumberForSpeedDial()
    fun phoneApp()
    fun appInfo()
    fun theme(theme: AppTheme)
    fun showWhenLocked(on: Boolean)
    fun widgetNames(on: Boolean)
    fun screenshots(mode: GoreeScreenshotMode)
    fun signInScreenshots(on: Boolean)
    fun pictureInRecents(on: Boolean)
    fun showTips()
    fun nextTip()
    fun setupNext()
    /** Opens a page of the project in the browser: "guide" or "security". */
    fun open(what: String)
    fun clearFavorites()
    fun clearEverything()
    fun speedSlot(slot: Int)
    fun quiet(on: Boolean)
    fun addQuiet()
    fun removeQuiet(number: String)
    fun alwaysRing()
    fun refuse()
    fun connectSource()
    fun autoRefresh(on: Boolean)
    fun refreshSource()
    fun disconnectSource()
    fun book(id: String, on: Boolean)
}
