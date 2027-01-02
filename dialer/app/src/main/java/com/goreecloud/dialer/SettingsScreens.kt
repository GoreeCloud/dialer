package com.goreecloud.dialer

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.goreecloud.ui.material3.GoreeScreenshotMode

@Composable
internal fun Settings(view: MainView, actions: MainActions) {
    val scroll = rememberScrollState()
    when (view.page) {
        "" -> view.settings?.let { SettingsList(it, scroll, view.callGoingOn, actions) }
        "speed" -> view.speed?.let { Page("Speed dial", "Hold a key to bring up its number. It never calls by itself.", scroll, view.callGoingOn, actions) { SpeedDial(it, actions) } }
        "screening" -> view.quiet?.let { Page("Quiet callers", null, scroll, view.callGoingOn, actions) { QuietCallers(it, actions) } }
        "radicale" -> view.source?.let { Page("Contacts", null, scroll, view.callGoingOn, actions) { Source(it, actions) } }
        "privacy" -> view.access?.let { Page("What Dialer can see", null, scroll, view.callGoingOn, actions) { Access(it, actions) } }
        "look" -> view.look?.let { Page("Look", null, scroll, view.callGoingOn, actions) { Look(it, actions) } }
        "screenshots" -> view.screenshots?.let { Page("Screenshots", "Dialer shows who you talk to. You decide whether its screens can be captured.", scroll, view.callGoingOn, actions) { Screenshots(it, actions) } }
        "help" -> view.help?.let { Page("Help and support", null, scroll, view.callGoingOn, actions) { Help(it, actions) } }
        "questions" -> Page("Questions and answers", null, scroll, view.callGoingOn, actions) { QuestionsAndAnswers(actions) }
    }
}

/** Every settings page starts with the same teal head. It scrolls away, so a long page has the whole screen. */
@Composable
private fun Page(title: String, text: String?, scroll: ScrollState, inCall: Boolean, actions: MainActions, body: @Composable () -> Unit) =
    Under(scroll, inCall, actions, title, { if (text != null) Words(text, 16, Color(0xFFD6F1F4), modifier = Modifier.padding(start = 4.dp, top = 8.dp), lines = 6) }) { body() }

@Composable
private fun Under(scroll: ScrollState, inCall: Boolean, actions: MainActions, title: String, head: @Composable () -> Unit, body: @Composable () -> Unit) {
    val paint = LocalPaint.current
    val above = LocalAbove.current
    val covered = scroll.value > with(LocalDensity.current) { 100.dp.toPx() }
    if (!inCall) ClockOn(covered && !paint.dark)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 28.dp + LocalBelow.current)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)).background(paint.panel)
            .padding(start = 20.dp, end = 20.dp, top = above + 4.dp, bottom = 18.dp)) {
            Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(R.drawable.call_arrow_left, "Back", Color.White, onClick = actions::back)
                Big(title, 28, Color.White, Modifier.padding(start = 4.dp), 2)
            }
            head()
        }
        Column(Modifier.padding(horizontal = 20.dp)) { body() }
    }
    if (covered) Box(Modifier.fillMaxWidth().height(above).background(paint.back.copy(alpha = .94f)))
}

@Composable
private fun SettingRow(@DrawableRes icon: Int?, title: String, detail: String, line: Boolean = true, color: Color? = null,
    onClick: (() -> Unit)?, right: @Composable () -> Unit = {
        Icon(painterResource(R.drawable.ui_chevron_right), null, Modifier.size(20.dp), tint = LocalPaint.current.soft)
    }) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (onClick != null) Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick) else Modifier)
        .semantics(mergeDescendants = true) {}.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = color ?: paint.brand)
        Column(Modifier.weight(1f)) {
            Words(title, 16, color ?: paint.text, FontWeight.SemiBold, lines = 2)
            if (detail.isNotBlank()) Words(detail, 14, paint.soft, modifier = Modifier.padding(top = 2.dp), lines = 3)
        }
        right()
    }
    if (line) Line()
}

@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, enabled: Boolean = true, line: Boolean = true, @DrawableRes icon: Int? = null, change: (Boolean) -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = paint.brand)
        Column(Modifier.weight(1f)) {
            Words(title, 16, paint.text, FontWeight.SemiBold, lines = 2)
            if (detail.isNotBlank()) Words(detail, 14, paint.soft, modifier = Modifier.padding(top = 2.dp), lines = 4)
        }
        Box(Modifier.width(58.dp).height(34.dp).background(if (on) paint.brand else paint.soft, RoundedCornerShape(17.dp)).padding(4.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Spacer(Modifier.size(26.dp).background(if (on) paint.onBrand else paint.back, CircleShape))
        }
    }
    if (line) Line()
}

@Composable
private fun Radio(on: Boolean) {
    val paint = LocalPaint.current
    Spacer(Modifier.size(24.dp).border(if (on) 8.dp else 2.dp, if (on) paint.brand else paint.soft, CircleShape))
}

@Composable
private fun RadioRow(title: String, detail: String, on: Boolean, line: Boolean = true, choose: () -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).selectable(on, role = Role.RadioButton, onClick = choose).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Words(title, 16, paint.text, FontWeight.SemiBold, lines = 2)
            Words(detail, 14, paint.soft, modifier = Modifier.padding(top = 2.dp), lines = 3)
        }
        Radio(on)
    }
    if (line) Line()
}

@Composable
private fun Allowed(yes: Boolean) {
    val paint = LocalPaint.current
    Words(if (yes) "Allowed" else "Allow", 15, if (!yes) paint.brand else if (paint.dark) paint.text else paint.yes, FontWeight.SemiBold)
}

@Composable
private fun SettingsList(view: SettingsView, scroll: ScrollState, inCall: Boolean, actions: MainActions) = Under(scroll, inCall, actions, "Settings", {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        AppIconArt(64.dp)
        Column(Modifier.weight(1f)) {
            Words(when { view.phoneApp -> "Your phone app"; view.phoneAppPossible -> "Not your phone app yet"; else -> "Calls are not possible here" },
                18, Color.White, FontWeight.Bold, lines = 2)
            Words(when { view.phoneApp -> "Calls ring and open here"; view.phoneAppPossible -> "Calls open in another app"; else -> "This device offers no phone app" },
                14, Color(0xFFC6EBF0), lines = 2)
        }
        if (view.phoneAppPossible) Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .14f))
            .clickable(role = Role.Button, onClick = actions::phoneApp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Words(if (view.phoneApp) "Change" else "Set up", 15, Color.White, FontWeight.SemiBold)
        }
    }
}) { SettingRows(view, actions) }

@Composable
private fun SettingRows(view: SettingsView, actions: MainActions) {
    if (view.declined && !view.phoneApp) {
        Words("Android did not make Dialer your phone app. If it showed a warning, open the app info and read what it says there.", 14, LocalPaint.current.soft,
            modifier = Modifier.padding(top = 10.dp), lines = 6)
        Quiet("Open app info", onClick = actions::appInfo)
    }
    Section("Calls")
    SettingRow(R.drawable.ui_grip, "Speed dial", view.speedDial, onClick = { actions.page("speed") })
    SettingRow(R.drawable.ui_voicemail, "Voicemail", "From your carrier", onClick = actions::voicemail)
    SettingRow(R.drawable.ui_bell_off, "Quiet callers", view.quiet, onClick = { actions.page("screening") })
    SwitchRow("Full-screen photos", "Fill the screen when someone calls", view.fullPhoto, line = false, icon = R.drawable.ui_user, change = actions::fullPhoto)
    Section("People")
    SettingRow(R.drawable.ui_contacts, "Contacts", view.source, line = false, onClick = { actions.page("radicale") })
    Section("Privacy and look")
    SettingRow(R.drawable.ui_eye, "What Dialer can see", "Contacts, call history, notifications", onClick = { actions.page("privacy") })
    SettingRow(R.drawable.ui_look, "Look", view.look, onClick = { actions.page("look") })
    SettingRow(R.drawable.ui_picture, "Screenshots", view.screenshots, onClick = { actions.page("screenshots") })
    SettingRow(R.drawable.ui_help, "Help and support", "Tips, answers, security problems", line = false, onClick = { actions.page("help") })
}

@Composable
private fun Access(view: AccessView, actions: MainActions) {
    val paint = LocalPaint.current
    Spacer(Modifier.height(4.dp))
    view.lines.forEachIndexed { index, line ->
        SettingRow(line.icon, line.title, line.detail, index < view.lines.lastIndex, onClick = { if (line.allowed) actions.appInfo() else actions.allow(line.id) }) { Allowed(line.allowed) }
    }
    Section("Never")
    listOf("Records your calls", "Tracks you or shows ads", "Uploads your contacts").forEach {
        Row(Modifier.heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
            Icon(painterResource(R.drawable.ui_close), null, Modifier.size(19.dp), tint = paint.soft)
            Words(it, 16, paint.text, FontWeight.Medium, lines = 2)
        }
    }
    Section("Saved on this phone")
    if (view.favorites > 0) SettingRow(R.drawable.ui_star, "Clear favorites", people(view.favorites), onClick = actions::clearFavorites)
    SettingRow(R.drawable.ui_trash, "Clear everything Dialer saved", "Contacts and call history stay", line = false, color = paint.no, onClick = actions::clearEverything) {}
}

internal fun people(count: Int): String = if (count == 1) "1 person" else "$count people"
internal fun numbers(count: Int): String = if (count == 1) "1 number" else "$count numbers"

/** The keys as they lie on the keypad, each with the person it brings up. */
@Composable
private fun SpeedDial(lines: List<SpeedLine>, actions: MainActions) {
    val bySlot = lines.associateBy { it.slot }
    Column(Modifier.padding(top = 18.dp).widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        (1..9).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { slot ->
                    val shape = RoundedCornerShape(if (slot == 1) 28.dp else 4.dp, if (slot == 3) 28.dp else 4.dp, if (slot == 9) 28.dp else 4.dp, if (slot == 7) 28.dp else 4.dp)
                    SpeedKey(slot, bySlot[slot]?.person, Modifier.weight(1f).clip(shape)) { if (slot == 1) actions.voicemail() else actions.speedSlot(slot) }
                }
            }
        }
    }
}

@Composable
private fun SpeedKey(slot: Int, person: PersonLine?, modifier: Modifier, onClick: () -> Unit) {
    val paint = LocalPaint.current
    val photo = person?.photo
    val back = when { slot == 1 -> paint.panel; person != null -> groundOf(person.tint, paint.dark); else -> paint.tonal }
    Box(modifier.height(166.dp).background(back).clickable(role = Role.Button, onClick = onClick).semantics {
        contentDescription = when { slot == 1 -> "1, voicemail"; person == null -> "$slot, choose someone"; else -> "$slot, ${person.name}. Change" }
    }) {
        if (photo != null) {
            Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.4f))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Night.copy(alpha = .66f), .32f to Color.Transparent, .55f to Color.Transparent,
                .78f to Night.copy(alpha = .66f), 1f to Night.copy(alpha = .86f))))
        } else if (person != null) LetterArt(person.initials, person.tint, Modifier.fillMaxSize())
        val ink = when { slot == 1 || photo != null -> Color.White; person != null -> onGround(person.tint, paint.dark); else -> paint.soft }
        Big(slot.toString(), 27, ink, Modifier.clearAndSetSemantics {}.padding(start = 13.dp, top = 8.dp), 1)
        Column(Modifier.align(Alignment.BottomStart).clearAndSetSemantics {}.padding(start = 13.dp, end = 6.dp, bottom = 10.dp)) {
            when {
                slot == 1 -> { Icon(painterResource(R.drawable.ui_voicemail), null, Modifier.size(25.dp), tint = Color.White); Words("Voicemail", 14, Color.White, FontWeight.SemiBold) }
                person == null -> Icon(painterResource(R.drawable.ui_plus), null, Modifier.size(27.dp), tint = paint.brand)
                else -> Words(person.name.substringBefore(' '), 16, ink, FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun QuietCallers(view: QuietView, actions: MainActions) {
    val paint = LocalPaint.current
    if (!view.possible) {
        Words("This needs Android 10 or later and Android’s call screening.", 16, paint.soft, modifier = Modifier.padding(top = 18.dp), lines = 4)
        return
    }
    Spacer(Modifier.height(8.dp))
    SwitchRow("Keep these callers quiet", "The phone does not ring. You still see the call", view.on, line = false, icon = R.drawable.ui_bell_off, change = actions::quiet)
    Section(if (view.numbers.isEmpty()) "Quiet" else "Quiet, ${numbers(view.numbers.size)}", 14.dp)
    view.numbers.forEachIndexed { index, entry ->
        Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(entry.name.ifBlank { entry.written }, 17, paint.text, FontWeight.SemiBold)
                val under = if (entry.name.isNotBlank()) entry.written else entry.lately
                if (under.isNotBlank()) Words(under, 14, paint.soft)
            }
            Box(Modifier.offset(x = 12.dp)) { RoundIcon(R.drawable.ui_close, "Remove ${entry.name.ifBlank { entry.written }}", paint.soft) { actions.removeQuiet(entry.number) } }
        }
        if (index < view.numbers.lastIndex) Line()
    }
    Quiet("Add a number", icon = R.drawable.ui_plus, onClick = actions::addQuiet)
    Section("More", 12.dp)
    SettingRow(R.drawable.ui_star, "Always let ring", if (view.always == 0) "Nobody yet" else numbers(view.always), onClick = actions::alwaysRing)
    SettingRow(R.drawable.call_phone_off, "Refuse calls completely", if (view.refuse) "On, ${numbers(view.refused)}. The caller is turned away"
        else "Off. The caller would be turned away", line = false, onClick = actions::refuse)
}

@Composable
private fun Source(view: SourceView, actions: MainActions) {
    val paint = LocalPaint.current
    Section("Family book")
    if (view.connected) {
        SettingRow(R.drawable.ui_book, view.server, "Dialer only reads it. ${people(view.people)}" + if (view.status.isBlank()) "" else "\n${view.status}", onClick = null) {}
        SwitchRow("Refresh by itself", if (view.autoPossible) "While you look at People" else "Needs your sign-in saved on this phone", view.auto && view.autoPossible,
            view.autoPossible, icon = R.drawable.ui_refresh_cw, change = actions::autoRefresh)
        SettingRow(R.drawable.ui_clock, if (view.loading) "Refreshing…" else "Refresh now", view.updated, onClick = { if (!view.loading) actions.refreshSource() }) {}
        SettingRow(R.drawable.ui_log_out, "Disconnect", "Removes its people from Dialer", line = false, color = paint.no, onClick = actions::disconnectSource) {}
    } else {
        Words(if (view.saved) view.status else "The people your family shares. Dialer reads them from your own server and never changes them.", 16, paint.soft,
            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp), lines = 6)
        if (view.loading) Words("Opening…", 16, paint.soft) else Filled(if (view.saved) "Manage saved people" else "Connect", onClick = actions::connectSource)
    }
    if (view.connected && view.books.isNotEmpty()) {
        Section("Address books")
        view.books.forEachIndexed { index, book ->
            SwitchRow(book.name, if (book.on) people(book.people) else "Not shown", book.on, !view.loading, index < view.books.lastIndex) { actions.book(book.id, it) }
        }
    }
    Section("This phone")
    SettingRow(R.drawable.ui_contacts, "People saved on the phone", if (view.phoneAllowed) people(view.phonePeople) else "Dialer cannot see them",
        line = false, onClick = { if (view.phoneAllowed) actions.appInfo() else actions.allow("contacts") }) { Allowed(view.phoneAllowed) }
}

@Composable
private fun Look(view: LookView, actions: MainActions) {
    // With large text the three previews keep their size and the names wrap below them.
    Row(Modifier.fillMaxWidth().padding(top = 26.dp).widthIn(max = 460.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (theme in AppTheme.entries) {
            val on = view.theme == theme
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).selectable(on, role = Role.RadioButton) { actions.theme(theme) }.padding(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Preview(theme, on)
                Words(theme.title, 14, LocalPaint.current.text, FontWeight.SemiBold, lines = 3, align = TextAlign.Center)
                Radio(on)
            }
        }
    }
    Section("When someone calls", 26.dp)
    SwitchRow("Full-screen photos", "Fill the screen when someone calls", view.fullPhoto, icon = R.drawable.ui_user, change = actions::fullPhoto)
    SwitchRow("Show who it is when locked", "Anyone near your phone can see it", view.whenLocked, line = false, icon = R.drawable.call_lock, change = actions::showWhenLocked)
    Section("Widgets")
    SwitchRow("Names in widgets", "Anyone who sees your home screen can read them", view.widgetNames, line = false, icon = R.drawable.ui_grip, change = actions::widgetNames)
}

@Composable
private fun Preview(theme: AppTheme, on: Boolean) {
    val paint = LocalPaint.current
    val shape = RoundedCornerShape(20.dp)
    Canvas(Modifier.fillMaxWidth().height(206.dp).border(if (on) 3.dp else 1.dp, if (on) paint.brand else paint.barLine, shape).clip(shape)) {
        if (theme != AppTheme.Dark) small(LightPaint)
        if (theme == AppTheme.Dark) small(DarkPaint)
        if (theme == AppTheme.Phone) clipPath(Path().apply { moveTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }) { small(DarkPaint) }
    }
}

/** The keypad page in small. */
private fun DrawScope.small(paint: Paint) {
    fun box(color: Color, left: Float, top: Float, right: Float, bottom: Float, round: Float) =
        drawRoundRect(color, Offset(left.dp.toPx(), top.dp.toPx()), Size(size.width - (left + right).dp.toPx(), bottom.dp.toPx()), CornerRadius(round.dp.toPx()))
    val wide = size.width / density
    drawRect(paint.back)
    box(paint.text, 12f, 20f, wide - 62f, 8f, 4f)
    box(paint.chosen, 12f, 42f, 12f, 34f, 9f)
    box(paint.panel, 0f, 92f, 0f, 140f, 14f)
    box(paint.key, 10f, 102f, 10f, 68f, 9f)
    box(CallGreen, wide * .31f, 179f, wide * .31f, 17f, 7f)
}

@Composable
private fun Screenshots(view: ScreenshotsView, actions: MainActions) {
    Section("Screenshots")
    Column(Modifier.selectableGroup()) {
        RadioRow("Always allow", "Remembered until you change it", view.mode == GoreeScreenshotMode.Always) { actions.screenshots(GoreeScreenshotMode.Always) }
        RadioRow("Allow until I leave Dialer", "Then they are blocked again", view.mode == GoreeScreenshotMode.UntilLeaving) { actions.screenshots(GoreeScreenshotMode.UntilLeaving) }
        RadioRow("Block", "Also blocks screen recording and sharing", view.mode == GoreeScreenshotMode.Block, line = false) { actions.screenshots(GoreeScreenshotMode.Block) }
    }
    if (view.mode == GoreeScreenshotMode.Block) return
    Section("Sign-in window")
    SwitchRow("Allow there too", "A picture of it can give away your password", view.signIn, line = false, icon = R.drawable.call_lock, change = actions::signInScreenshots)
    if (view.mode == GoreeScreenshotMode.Always) {
        Section("Recent apps")
        if (view.canHide) SwitchRow("Show Dialer’s picture", "In the list of apps you used last", view.inRecents, line = false, icon = R.drawable.ui_eye, change = actions::pictureInRecents)
        else Words("On this version of Android, recent apps can show the last screen while screenshots are allowed.", 14, LocalPaint.current.soft, modifier = Modifier.padding(top = 8.dp), lines = 4)
    }
}

@Composable
private fun Help(view: HelpView, actions: MainActions) {
    val paint = LocalPaint.current
    val out: @Composable () -> Unit = { Icon(painterResource(R.drawable.ui_external), "Opens in your browser", Modifier.size(19.dp), tint = paint.soft) }
    Section("Help")
    SettingRow(R.drawable.ui_spark, "Show the tips again", "Two short tips, on the keypad", onClick = actions::showTips)
    SettingRow(R.drawable.ui_help, "Questions and answers", "Calls do not ring, names are missing", onClick = { actions.page("questions") })
    SettingRow(R.drawable.ui_book, "How Dialer works", "Opens the guide in your browser", line = false, onClick = { actions.open("guide") }, right = out)
    Section("Something is wrong", 20.dp)
    SettingRow(R.drawable.ui_shield, "Report a security problem", "Private, to GoreeCloud Support. Needs a GitHub account", line = false, onClick = { actions.open("security") }, right = out)
    Row(Modifier.padding(top = 30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        AppIconArt(58.dp)
        Column {
            Words("Dialer ${view.version}", 17, paint.text, FontWeight.Bold)
            Words("Android itself handles emergency calls.", 14, paint.soft, modifier = Modifier.padding(top = 3.dp), lines = 3)
        }
    }
}
