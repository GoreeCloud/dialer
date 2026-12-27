package com.goreecloud.dialer

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

/** The colors of the approved drawings. Every text pair keeps at least 4.5 to 1. */
private class Paint(val dark: Boolean, val back: Color, val surface: Color, val tonal: Color, val text: Color, val soft: Color,
    val line: Color, val brand: Color, val onBrand: Color, val chosen: Color, val onChosen: Color,
    val yes: Color, val onYes: Color, val no: Color)

private val LightPaint = Paint(false, Color(0xFFF7F7F7), Color.White, Color(0xFFECECEC), Color(0xFF202020), Color(0xFF525252),
    Color(0xFFDEDEDE), Color(0xFF00697A), Color.White, Color(0xFFC4F2F4), Color(0xFF064D58),
    Color(0xFF166B4B), Color.White, Color(0xFFB3261E))
private val DarkPaint = Paint(true, Color(0xFF121212), Color(0xFF1C1C1C), Color(0xFF292929), Color(0xFFF4F4F4), Color(0xFFC9C9C9),
    Color(0xFF343434), Color(0xFF8BE7F1), Color(0xFF003A42), Color(0xFF19525B), Color(0xFFD7FAFF),
    Color(0xFF95E0BB), Color(0xFF0D271D), Color(0xFFFFB4AB))
private val LocalPaint = staticCompositionLocalOf { LightPaint }

/** The part of the screen that Android's own navigation covers. Lists scroll behind it, so nothing ends in a hard line. */
private val LocalBelow = staticCompositionLocalOf { 0.dp }
private val barSpace: Dp
    @Composable get() = 96.dp + LocalBelow.current

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainScreen(ui: MainUi, actions: MainActions) {
    val view = ui.view ?: return
    val paint = if (isSystemInDarkTheme()) DarkPaint else LightPaint
    CompositionLocalProvider(LocalPaint provides paint, LocalBelow provides with(LocalDensity.current) { ui.below.toDp() }) {
        Box(Modifier.fillMaxSize().background(paint.back).testTag("main-screen")) {
            Column(Modifier.fillMaxSize()) {
                if (view.callGoingOn) ReturnToCall(actions)
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when (view.tab) {
                        "recents" -> view.recents?.let { Recents(it, actions) }
                        "contacts" -> view.people?.let { People(it, actions) }
                        "settings" -> Settings(view, actions)
                        else -> view.keypad?.let { Keypad(it, ui, actions) }
                    }
                }
            }
            val inside = view.page.isNotEmpty() || view.people?.pickingFor != null
            if (!inside && !WindowInsets.isImeVisible) Bar(view.tab, actions, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalBelow.current))
        }
    }
}

@Composable
private fun ReturnToCall(actions: MainActions) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
        .background(paint.yes).clickable(role = Role.Button, onClick = actions::returnToCall).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.call_phone), null, Modifier.size(22.dp), tint = paint.onYes)
        Words("Return to call", 16, paint.onYes, FontWeight.SemiBold)
    }
}

@Composable
private fun Bar(tab: String, actions: MainActions, modifier: Modifier) {
    val paint = LocalPaint.current
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.4f))) {
        Row(modifier.padding(16.dp).widthIn(max = 560.dp).fillMaxWidth().shadow(if (paint.dark) 14.dp else 10.dp, RoundedCornerShape(26.dp))
            .background(paint.surface, RoundedCornerShape(26.dp)).border(1.dp, paint.line, RoundedCornerShape(26.dp))
            .height(68.dp).padding(6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((id, name, icon) in listOf(Triple("keypad", "Keypad", R.drawable.call_keypad), Triple("recents", "Recents", R.drawable.ui_clock),
                Triple("contacts", "People", R.drawable.ui_contacts), Triple("settings", "Settings", R.drawable.ui_settings))) {
                val chosen = id == tab
                val ink = if (chosen) paint.onChosen else paint.text
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(if (chosen) paint.chosen else Color.Transparent)
                    .selectable(chosen, role = Role.Tab) { actions.tab(id) }.testTag("tab-$id"),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                    Icon(painterResource(icon), null, Modifier.size(22.dp), tint = ink)
                    Words(name, 12, ink, if (chosen) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

// Small parts

@Composable
private fun Words(text: String, size: Int, color: Color, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    lines: Int = 1, align: TextAlign? = null) = Words(AnnotatedString(text), size, color, weight, modifier, lines, align)

@Composable
private fun Words(text: AnnotatedString, size: Int, color: Color, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    lines: Int = 1, align: TextAlign? = null) {
    Text(text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontWeight = weight, maxLines = lines,
        overflow = TextOverflow.Ellipsis, textAlign = align,
        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum", letterSpacing = 0.em))
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, color = LocalPaint.current.text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.03).em, style = MaterialTheme.typography.displayLarge)
}

@Composable
private fun Section(text: String, top: Dp = 18.dp) {
    Words(text, 14, LocalPaint.current.soft, FontWeight.SemiBold, Modifier.padding(top = top, bottom = 2.dp).semantics { heading() })
}

@Composable
private fun Line() = HorizontalDivider(color = LocalPaint.current.line)

@Composable
private fun RoundIcon(@DrawableRes icon: Int, label: String, tint: Color = LocalPaint.current.text, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(24.dp), tint = tint) }
}

@Composable
private fun Avatar(initials: String?, tint: PersonTint, photo: ImageBitmap?, size: Dp) {
    val paint = LocalPaint.current
    if (photo != null) Image(photo, null, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    else Box(Modifier.size(size).background(Color(if (paint.dark) tint.dark else tint.light), CircleShape), contentAlignment = Alignment.Center) {
        if (initials != null) Text(initials, Modifier.clearAndSetSemantics {}, color = paint.text, fontWeight = FontWeight.SemiBold,
            fontSize = with(LocalDensity.current) { (size * .34f).toSp() }, lineHeight = with(LocalDensity.current) { (size * .42f).toSp() }, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        else Icon(painterResource(R.drawable.call_circle_user), null, Modifier.size(size * .52f), tint = paint.soft)
    }
}

@Composable
private fun marked(text: String, range: IntRange?): AnnotatedString {
    val brand = LocalPaint.current.brand
    return buildAnnotatedString {
        append(text)
        if (range != null && range.first >= 0 && range.last < text.length)
            addStyle(SpanStyle(color = brand, fontWeight = FontWeight.Bold), range.first, range.last + 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonRow(person: PersonLine, height: Dp, line: Boolean, onOpen: () -> Unit, onMore: (() -> Unit)?, onCall: (() -> Unit)?) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().heightIn(min = height), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).combinedClickable(role = Role.Button, onClick = onOpen,
            onLongClickLabel = if (onMore != null) "More" else null, onLongClick = onMore).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(person.initials, person.tint, person.photo, 46.dp)
            Column(Modifier.weight(1f)) {
                Words(marked(person.name, person.nameMark), 17, paint.text, FontWeight.SemiBold)
                if (person.detail.isNotBlank()) Words(marked(person.detail, person.detailMark), 14, paint.soft)
            }
        }
        if (onCall != null && person.callable) RoundIcon(R.drawable.call_phone, "Call ${person.name}", paint.brand, onClick = onCall)
    }
    if (line) Line()
}

@Composable
private fun SearchField(text: String, hint: String, onText: (String) -> Unit, focus: Boolean = false, onClose: (() -> Unit)? = null) {
    val paint = LocalPaint.current
    val asked = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { asked.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 50.dp).background(paint.surface, RoundedCornerShape(25.dp))
        .border(1.dp, paint.line, RoundedCornerShape(25.dp)).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ui_search), null, Modifier.size(20.dp), tint = paint.soft)
        Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Words(hint, 16, paint.soft, modifier = Modifier.clearAndSetSemantics {})
            BasicTextField(text, { onText(it.take(120)) }, Modifier.fillMaxWidth().focusRequester(asked).semantics { contentDescription = hint },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = paint.text, fontSize = 16.sp), singleLine = true,
                cursorBrush = SolidColor(paint.brand), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search))
        }
        if (text.isNotEmpty() || onClose != null) RoundIcon(R.drawable.ui_close, if (text.isNotEmpty()) "Clear search" else "Close search", paint.soft) {
            if (text.isNotEmpty()) onText("") else onClose?.invoke()
        }
    }
}

@Composable
private fun Filled(text: String, soft: Boolean = false, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.heightIn(min = 54.dp).clip(RoundedCornerShape(27.dp)).background(if (soft) paint.tonal else paint.brand)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = if (soft) paint.brand else paint.onBrand)
        Words(text, 16, if (soft) paint.text else paint.onBrand, FontWeight.Bold)
    }
}

@Composable
private fun Quiet(text: String, color: Color = LocalPaint.current.brand, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    Row(Modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color)
        Words(text, 16, color, FontWeight.SemiBold, lines = 2)
    }
}

@Composable
private fun EmptyPage(title: String, text: String, art: @Composable () -> Unit, more: @Composable ColumnScope.() -> Unit = {}) {
    val paint = LocalPaint.current
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 72.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        art()
        Text(title, Modifier.padding(top = 26.dp).semantics { heading() }, color = paint.text, fontSize = 26.sp, lineHeight = 30.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-0.03).em, textAlign = TextAlign.Center, style = MaterialTheme.typography.displayLarge)
        Words(text, 16, paint.soft, modifier = Modifier.padding(top = 10.dp, bottom = 24.dp), lines = 6, align = TextAlign.Center)
        more()
    }
}

@Composable
private fun AppIconArt() {
    Box(Modifier.size(168.dp).clip(CircleShape).background(Color(0xFF00697A)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.dialer_launcher_foreground), null, Modifier.requiredSize(252.dp), contentScale = ContentScale.FillBounds)
    }
}

@Composable
private fun IconArt(@DrawableRes icon: Int) {
    val paint = LocalPaint.current
    Box(Modifier.size(132.dp).background(Color(if (paint.dark) PersonTint.Sea.dark else PersonTint.Sea.light), CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(56.dp), tint = paint.text)
    }
}

// Keypad

@Composable
private fun Keypad(view: KeypadView, ui: MainUi, actions: MainActions) {
    val density = LocalDensity.current
    // The digits are already large. Without this limit very large text would push Call off a small screen.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.5f))) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, bottom = barSpace)) {
            val room = when { maxHeight >= 660.dp -> 3; maxHeight >= 560.dp -> 2; else -> 1 }
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Number(ui, actions, 60.dp)
                    Suggestions(view, ui, actions, 3, true)
                }
                Column(Modifier.weight(1f).fillMaxHeight()) { Keys(view, ui, actions, Modifier.weight(1f)); CallRow(ui, actions) }
            } else Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(if (room == 1) 80.dp else (room * 64).dp).padding(top = 4.dp)) { Suggestions(view, ui, actions, room, room == 3) }
                Number(ui, actions, 76.dp)
                Keys(view, ui, actions, Modifier.weight(1f))
                CallRow(ui, actions)
            }
        }
    }
}

@Composable
private fun Suggestions(view: KeypadView, ui: MainUi, actions: MainActions, room: Int, pills: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        if (ui.draft.text.isNotEmpty()) {
            // Larger text needs taller rows: show one person less instead of cutting one off.
            val shown = view.matches.take(if (LocalDensity.current.fontScale > 1.15f) maxOf(1, room - 1) else room)
            shown.forEachIndexed { index, person ->
                PersonRow(person, 63.dp, index < shown.size - 1, { actions.useMatch(person.id) }, null) { actions.callPerson(person.id) }
            }
            return@Column
        }
        if (view.favorites.isNotEmpty() && room > 1) Favorites(view.favorites, 68.dp, actions)
        if (pills || view.favorites.isEmpty() || room == 1) Row(Modifier.fillMaxWidth().padding(top = if (view.favorites.isNotEmpty() && room > 1) 16.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            Pill(R.drawable.ui_voicemail, "Voicemail", actions::voicemail)
            Pill(R.drawable.ui_grip, "Speed dial") { actions.page("speed") }
        }
    }
}

@Composable
private fun Favorites(people: List<PersonLine>, size: Dp, actions: MainActions) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        people.forEach { person ->
            Column(Modifier.width(size + 12.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { actions.callPerson(person.id) }
                .semantics { contentDescription = "Call ${person.name}" }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Avatar(person.initials, person.tint, person.photo, size)
                Words(person.name.substringBefore(' '), 14, LocalPaint.current.text, FontWeight.SemiBold, Modifier.clearAndSetSemantics {})
            }
        }
    }
}

@Composable
private fun Pill(@DrawableRes icon: Int, text: String, onClick: () -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(paint.tonal).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = paint.brand)
        Words(text, 15, paint.text, FontWeight.SemiBold)
    }
}

/** The number stays a real text field: paste, a cursor and a connected keyboard work. Only the on-screen keyboard is held back. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Number(ui: MainUi, actions: MainActions, height: Dp) {
    val paint = LocalPaint.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        val scale = LocalDensity.current.fontScale
        val size = (maxWidth.value / scale / (ui.draft.text.length.coerceAtLeast(1) * .6f)).coerceIn(20f, 46f / scale.coerceAtLeast(1f))
        if (ui.draft.text.isEmpty()) Words("Type a name or a number", 20, paint.soft, align = TextAlign.Center)
        InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) {
            BasicTextField(ui.draft, { next -> ui.draft = next.copy(text = next.text.replace("\n", "").take(120)); actions.typed() },
                Modifier.fillMaxWidth().semantics { contentDescription = "Phone number" }, singleLine = true, cursorBrush = SolidColor(paint.brand),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { actions.call() }),
                textStyle = MaterialTheme.typography.displayLarge.copy(color = paint.text, fontSize = size.sp, lineHeight = (size * 1.2f).sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em, textAlign = TextAlign.Center, fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun Keys(view: KeypadView, ui: MainUi, actions: MainActions, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
        listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
            "*" to "", "0" to "+", "#" to "").chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 92.dp)) {
                row.forEach { (digit, letters) ->
                    val slot = digit.toInt10()?.takeIf { it in 2..9 }
                    Key(digit, letters, slot?.let { view.speed[it] }, Modifier.weight(1f), {
                        ui.type(digit); actions.typed()
                    }, when {
                        digit == "0" -> ({ ui.type("+"); actions.typed() })
                        slot != null && view.speed[slot] != null -> ({ actions.speedKey(slot) })
                        else -> null
                    })
                }
            }
        }
    }
}

private fun String.toInt10(): Int? = singleOrNull()?.takeIf { it in '0'..'9' }?.let { it - '0' }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(digit: String, letters: String, held: PersonLine?, modifier: Modifier, onPress: () -> Unit, onHold: (() -> Unit)?) {
    val paint = LocalPaint.current
    val spoken = when {
        digit == "0" -> "Zero. Hold for plus"
        digit == "*" -> "Star"
        digit == "#" -> "Pound"
        letters.isEmpty() -> digit
        held != null -> "$digit, $letters. Hold for ${held.name}"
        else -> "$digit, $letters"
    }
    Box(modifier.fillMaxSize().clip(RoundedCornerShape(30.dp)).combinedClickable(role = Role.Button, onClick = onPress,
        onLongClickLabel = when { digit == "0" -> "Plus"; held != null -> "Bring up ${held.name}"; else -> null }, onLongClick = onHold)
        .semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
        Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(digit, color = paint.text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.02).em,
                style = MaterialTheme.typography.displayLarge)
            Text(letters.ifEmpty { " " }, color = paint.soft, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = .09.em, style = MaterialTheme.typography.bodyLarge)
        }
        if (held != null) Box(Modifier.offset(x = 31.dp, y = (-12).dp)) { Avatar(held.initials?.take(1), held.tint, held.photo, 26.dp) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallRow(ui: MainUi, actions: MainActions) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Column(Modifier.width(72.dp).heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = actions::chooseSim)
                .semantics { contentDescription = "Call using SIM" }, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                Icon(painterResource(R.drawable.ui_card_sim), null, Modifier.size(22.dp), tint = paint.soft)
                Words("SIM", 13, paint.soft, FontWeight.SemiBold, Modifier.clearAndSetSemantics {})
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.width(96.dp).height(68.dp).clip(RoundedCornerShape(34.dp)).background(paint.yes)
                .clickable(role = Role.Button, onClick = actions::call).semantics { contentDescription = "Place phone call" },
                contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.call_phone), null, Modifier.size(30.dp), tint = paint.onYes) }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (ui.draft.text.isNotEmpty()) Box(Modifier.size(56.dp).clip(CircleShape).combinedClickable(role = Role.Button,
                onClick = { ui.erase(); actions.typed() }, onLongClickLabel = "Clear number",
                onLongClick = { ui.draft = androidx.compose.ui.text.input.TextFieldValue(""); actions.typed() })
                .semantics { contentDescription = "Delete last digit" }, contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ui_delete), null, Modifier.size(26.dp), tint = paint.text)
            }
        }
    }
}

// Recents

@Composable
private fun Recents(view: RecentsView, actions: MainActions) {
    val paint = LocalPaint.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = barSpace)) {
        item {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Heading("Recents", Modifier.weight(1f))
                if (view.allowed && view.any) {
                    RoundIcon(R.drawable.ui_search, "Search calls") { actions.searchCalls(!view.searching) }
                    RoundIcon(R.drawable.ui_sliders_horizontal, "More filters", onClick = actions::moreFilters)
                }
            }
        }
        if (!view.allowed) {
            item {
                EmptyPage("See who called", "Dialer needs your OK to read the call history. It stays on this phone.", { AppIconArt() }) {
                    Filled("Allow call history") { actions.allow("calls") }
                }
            }
            return@LazyColumn
        }
        if (view.failed) {
            item {
                EmptyPage("The call history did not open", "Android could not read it. Nothing was changed.", { IconArt(R.drawable.ui_clock) }) {
                    Filled("Try again", onClick = actions::retry)
                }
            }
            return@LazyColumn
        }
        if (!view.any) {
            item {
                if (view.loading) Words("Loading…", 16, paint.soft, modifier = Modifier.padding(top = 20.dp))
                else EmptyPage("No calls yet", "Calls you make and get show up here.", { IconArt(R.drawable.ui_clock) }) {
                    Filled("Open keypad", soft = true, icon = R.drawable.call_keypad) { actions.tab("keypad") }
                }
            }
            return@LazyColumn
        }
        if (view.searching) item { SearchField(view.term, "Search calls", actions::callTerm, focus = view.term.isEmpty()) { actions.searchCalls(false) } }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()).selectableGroup()) {
                val names = listOf("All", "Missed", "Incoming", "Outgoing")
                (if (view.filter in names) names else names + view.filter).forEach { name ->
                    val chosen = name == view.filter
                    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (chosen) paint.chosen else Color.Transparent)
                        .selectable(chosen, role = Role.RadioButton) { actions.filter(name) }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Words(name, 15, if (chosen) paint.onChosen else paint.soft, FontWeight.SemiBold)
                    }
                }
            }
        }
        if (view.days.isEmpty()) item {
            EmptyPage("Nothing here", if (view.term.isNotBlank()) "No call fits this search." else "No ${view.filter.lowercase()} calls.",
                { IconArt(R.drawable.ui_search) }) { Filled("Show all calls", soft = true) { actions.callTerm(""); actions.filter("All") } }
        }
        view.days.forEach { day ->
            item { Section(day.title, 16.dp) }
            items(day.calls.size) { index ->
                val call = day.calls[index]
                CallRowLine(call, open == call.id, index < day.calls.lastIndex, { open = if (open == call.id) null else call.id }, actions)
            }
        }
    }
}

@Composable
private fun CallRowLine(call: CallLine, open: Boolean, line: Boolean, onOpen: () -> Unit, actions: MainActions) {
    val paint = LocalPaint.current
    val missed = call.kind == CallKind.Missed
    val ink = if (missed) paint.no else paint.soft
    // With large text the time gets its own line, so the name keeps the whole width.
    val large = LocalDensity.current.fontScale >= 1.3f
    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = if (open) "Close" else "More", onClick = onOpen)
            .semantics { stateDescription = if (open) "Open" else "Closed" }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(call.initials, call.tint, call.photo, 46.dp)
            Column(Modifier.weight(1f)) {
                Row {
                    Words(call.title, 17, paint.text, FontWeight.SemiBold, Modifier.weight(1f, fill = false))
                    if (call.count > 1) Words(" (${call.count})", 17, paint.soft, FontWeight.Medium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(call.kind.icon), null, Modifier.size(16.dp), tint = ink)
                    Words(call.kind.label + call.length?.let { " · $it" }.orEmpty(), 14, ink, if (missed) FontWeight.SemiBold else FontWeight.Normal)
                }
                if (large) Words(call.time, 14, paint.soft)
            }
            if (!large) Words(call.time, 14, paint.soft)
        }
        if (call.callable) RoundIcon(R.drawable.call_phone, "Call ${call.title}", paint.brand) { actions.callBack(call.id) }
        else Spacer(Modifier.size(48.dp))
    }
    if (open && call.callable) Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Small(R.drawable.ui_message, "Message") { actions.message(call.id) }
        Small(R.drawable.ui_clock, "All calls") { actions.allCalls(call.id) }
        Small(R.drawable.call_circle_user, if (call.known) "Person" else "Add") { actions.caller(call.id) }
    }
    if (line) Line()
}

@Composable
private fun RowScope.Small(@DrawableRes icon: Int, text: String, onClick: () -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(paint.chosen).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        if (LocalDensity.current.fontScale < 1.3f) Icon(painterResource(icon), null, Modifier.size(18.dp), tint = paint.onChosen)
        Words(text, 15, paint.onChosen, FontWeight.SemiBold)
    }
}

// People

@Composable
private fun People(view: PeopleView, actions: MainActions) {
    val paint = LocalPaint.current
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val picking = view.pickingFor != null
    val nobody = view.people.isEmpty() && view.term.isEmpty()
    // The list as it is drawn: a letter, then its people.
    val rows = remember(view.people) {
        buildList<Any> {
            var last = ""
            view.people.forEach { person ->
                val letter = ContactNavigation.section(person.name)
                if (letter != last) { add(letter); last = letter }
                add(person)
            }
        }
    }
    val letters = remember(rows) { rows.mapIndexedNotNull { index, row -> (row as? String)?.let { it to index } } }
    val before = 2 + if (view.favorites.isNotEmpty() && view.term.isEmpty() && !picking) 1 else 0
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 20.dp, end = if (letters.size > 4) 28.dp else 20.dp,
            top = 4.dp, bottom = if (picking) 24.dp + LocalBelow.current else barSpace)) {
            item {
                if (picking) Column {
                    RoundIcon(R.drawable.call_arrow_left, "Back", onClick = actions::back)
                    Heading("Choose someone for ${view.pickingFor}", Modifier.padding(top = 6.dp))
                    Quiet("Type a number", icon = R.drawable.call_keypad, onClick = actions::typeNumberForSpeedDial)
                } else Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.Top) {
                    val large = LocalDensity.current.fontScale >= 1.3f
                    Column(Modifier.weight(1f)) {
                        Heading("People")
                        if (view.allowed || view.connected) Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Choose whose people to show",
                            onClick = actions::chooseSource).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Words(view.source, 14, paint.text, FontWeight.SemiBold, Modifier.weight(1f, fill = false))
                            Icon(painterResource(R.drawable.ui_chevron_down), null, Modifier.size(16.dp), tint = paint.soft)
                            if (view.updated != null && !large) Words(view.updated, 14, paint.soft)
                        }
                        if (view.updated != null && large && (view.allowed || view.connected)) Words(view.updated, 14, paint.soft)
                    }
                    RoundIcon(R.drawable.ui_external, "Open Contacts", onClick = actions::openContacts)
                    RoundIcon(R.drawable.call_user_plus, "New contact", onClick = actions::newPerson)
                }
            }
            item { if (!nobody) SearchField(view.term, "Search names and numbers", actions::peopleTerm) }
            if (before == 3) item { Box(Modifier.padding(top = 18.dp)) { Favorites(view.favorites, 60.dp, actions) } }
            if (nobody) item {
                when {
                    view.loading -> Words("Loading…", 16, paint.soft, modifier = Modifier.padding(top = 20.dp))
                    view.failed -> EmptyPage("Your people did not open", "Android could not read the contacts. Nothing was changed.", { IconArt(R.drawable.ui_contacts) }) {
                        Filled("Try again", onClick = actions::retry)
                    }
                    !view.allowed && !view.connected -> EmptyPage("See your people here", "Dialer needs your OK to read the contacts. They stay on this phone.", { IconArt(R.drawable.ui_contacts) }) {
                        Filled("Allow contacts") { actions.allow("contacts") }
                        Quiet("Connect your family book") { actions.connectSource() }
                    }
                    else -> EmptyPage("No people yet", "People you save show up here.", { IconArt(R.drawable.ui_contacts) }) {
                        Filled("New contact", soft = true, icon = R.drawable.call_user_plus, onClick = actions::newPerson)
                    }
                }
            } else if (view.people.isEmpty()) item {
                EmptyPage("Nobody found", "Try another name or number.", { IconArt(R.drawable.ui_search) })
            }
            items(rows.size) { index ->
                when (val row = rows[index]) {
                    is PersonLine -> PersonRow(row, 60.dp, false, { actions.openPerson(row.id) }, if (picking) null else ({ actions.morePerson(row.id) }),
                        if (picking) null else ({ actions.callPerson(row.id) }))
                    else -> Section(row.toString(), if (index == 0) 14.dp else 6.dp)
                }
            }
            if (!nobody && !view.allowed && !picking) item { Quiet("Also show people saved on this phone") { actions.allow("contacts") } }
        }
        if (letters.size > 4 && !nobody && LocalDensity.current.fontScale < 1.6f) Letters(letters.map { it.first },
            Modifier.align(Alignment.CenterEnd).padding(bottom = if (picking) LocalBelow.current else barSpace)) { at ->
            scope.launch { list.scrollToItem(before + letters[at].second) }
        }
    }
}

/** Slide or tap to jump. Hidden from screen readers, which have headings and search. */
@Composable
private fun Letters(letters: List<String>, modifier: Modifier, onJump: (Int) -> Unit) {
    val paint = LocalPaint.current
    BoxWithConstraints(modifier.fillMaxHeight(.72f).width(28.dp), contentAlignment = Alignment.Center) {
        val each = minOf(20f, maxHeight.value / letters.size)
        Column(Modifier.clearAndSetSemantics {}.pointerInput(letters) {
            awaitEachGesture {
                var change = awaitFirstDown()
                var last = -1
                while (true) {
                    change.consume()
                    val at = (change.position.y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                    if (at != last) { last = at; onJump(at) }
                    change = awaitPointerEvent().changes.firstOrNull { it.id == change.id && it.pressed } ?: break
                }
            }
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            letters.forEach { letter ->
                Box(Modifier.width(28.dp).height(each.dp), contentAlignment = Alignment.Center) {
                    Text(letter, color = paint.brand, fontWeight = FontWeight.SemiBold, fontSize = with(LocalDensity.current) { minOf(12f, each * .8f).dp.toSp() },
                        style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                }
            }
        }
    }
}

// Settings

@Composable
private fun Settings(view: MainView, actions: MainActions) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp,
        bottom = if (view.page.isEmpty()) barSpace else 24.dp + LocalBelow.current)) {
        if (view.page.isNotEmpty()) Box(Modifier.offset(x = (-12).dp)) { RoundIcon(R.drawable.call_arrow_left, "Back", onClick = actions::back) }
        when (view.page) {
            "calls" -> view.look?.let { CallLookPage(it, actions::lookChanged) }
            "speed" -> view.speed?.let { SpeedDial(it, actions) }
            "screening" -> view.quiet?.let { QuietCallers(it, actions) }
            "privacy" -> view.access?.let { Access(it, actions) }
            "radicale" -> view.source?.let { Source(it, actions) }
            else -> view.settings?.let { SettingsList(it, actions) }
        }
    }
}

@Composable
private fun SettingRow(@DrawableRes icon: Int, title: String, detail: String, line: Boolean = true, color: Color? = null,
    onClick: (() -> Unit)?, right: @Composable () -> Unit = {
        Icon(painterResource(R.drawable.ui_chevron_right), null, Modifier.size(20.dp), tint = LocalPaint.current.soft)
    }) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (onClick != null) Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick) else Modifier)
        .semantics(mergeDescendants = true) {}.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = color ?: paint.brand)
        Column(Modifier.weight(1f)) {
            Words(title, 16, color ?: paint.text, FontWeight.SemiBold, lines = 2)
            if (detail.isNotBlank()) Words(detail, 14, paint.soft, modifier = Modifier.padding(top = 2.dp), lines = 3)
        }
        right()
    }
    if (line) Line()
}

@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, enabled: Boolean = true, line: Boolean = true, change: (Boolean) -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
private fun SettingsList(view: SettingsView, actions: MainActions) {
    val paint = LocalPaint.current
    Heading("Settings", Modifier.padding(top = 4.dp))
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(56.dp).background(paint.chosen, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.call_phone), null, Modifier.size(28.dp), tint = paint.onChosen)
        }
        Column(Modifier.weight(1f)) {
            Words(when { view.phoneApp -> "Your phone app"; view.phoneAppPossible -> "Not your phone app yet"; else -> "Calls are not possible here" },
                18, paint.text, FontWeight.SemiBold, lines = 2)
            Words(when { view.phoneApp -> "Calls ring and open in Dialer"; view.phoneAppPossible -> "Calls open in another app"; else -> "This device offers no phone app" },
                14, paint.soft, lines = 2)
        }
        if (view.phoneAppPossible) Quiet(if (view.phoneApp) "Change" else "Set up", onClick = actions::phoneApp)
    }
    if (view.declined && !view.phoneApp) {
        Words("Android did not make Dialer your phone app. If it showed a warning, open the app info and read what it says there.", 14, paint.soft,
            modifier = Modifier.padding(top = 10.dp), lines = 6)
        Quiet("Open app info", onClick = actions::appInfo)
    }
    Section("Calls")
    SettingRow(R.drawable.call_phone_incoming, "When someone calls", if (view.fullPhoto) "Full-screen photo" else "Photo in a circle", onClick = { actions.page("calls") })
    SettingRow(R.drawable.ui_grip, "Speed dial", view.speedDial, onClick = { actions.page("speed") })
    SettingRow(R.drawable.ui_voicemail, "Voicemail", "From your carrier", onClick = actions::voicemail)
    SettingRow(R.drawable.ui_bell_off, "Quiet callers", view.quiet, line = false, onClick = { actions.page("screening") })
    Section("People")
    SettingRow(R.drawable.ui_contacts, "Contacts", view.source, line = false, onClick = { actions.page("radicale") })
    Section("Privacy")
    SettingRow(R.drawable.ui_eye, "What Dialer can see", "Contacts, call history, notifications", line = false, onClick = { actions.page("privacy") })
    Words("Dialer ${view.version}. Android itself handles emergency calls.", 14, paint.soft, modifier = Modifier.padding(top = 22.dp), lines = 3)
}

@Composable
private fun Access(view: AccessView, actions: MainActions) {
    val paint = LocalPaint.current
    Heading("What Dialer can see", Modifier.padding(top = 6.dp, bottom = 10.dp))
    view.lines.forEachIndexed { index, line ->
        SettingRow(line.icon, line.title, line.detail, index < view.lines.lastIndex, onClick = { if (line.allowed) actions.appInfo() else actions.allow(line.id) }) {
            Words(if (line.allowed) "Allowed" else "Allow", 15, if (line.allowed) paint.yes else paint.brand, FontWeight.SemiBold)
        }
    }
    Section("Never", 24.dp)
    listOf("Records your calls", "Tracks you or shows ads", "Uploads your contacts").forEach {
        Row(Modifier.heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ui_close), null, Modifier.size(18.dp), tint = paint.soft)
            Words(it, 16, paint.text, FontWeight.Medium, lines = 2)
        }
    }
    Section("Saved on this phone", 24.dp)
    if (view.favorites > 0) SettingRow(R.drawable.ui_star, "Clear favorites", people(view.favorites), onClick = actions::clearFavorites)
    SettingRow(R.drawable.ui_trash, "Clear everything Dialer saved", "Contacts and call history stay", line = false, color = paint.no, onClick = actions::clearEverything) {}
}

internal fun people(count: Int): String = if (count == 1) "1 person" else "$count people"
internal fun numbers(count: Int): String = if (count == 1) "1 number" else "$count numbers"

@Composable
private fun SpeedDial(lines: List<SpeedLine>, actions: MainActions) {
    val paint = LocalPaint.current
    Heading("Speed dial", Modifier.padding(top = 6.dp))
    Words("Hold a key to bring up its number. It never calls by itself.", 16, paint.soft, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp), lines = 3)
    lines.forEachIndexed { index, line ->
        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { actions.speedSlot(line.slot) }
            .semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Words(line.slot.toString(), 27, paint.text, FontWeight.SemiBold, Modifier.width(34.dp))
            if (line.person == null) {
                Icon(painterResource(R.drawable.ui_plus), null, Modifier.size(19.dp), tint = paint.brand)
                Words("Choose someone", 16, paint.brand, FontWeight.SemiBold)
            } else {
                Avatar(line.person.initials, line.person.tint, line.person.photo, 42.dp)
                Column(Modifier.weight(1f)) {
                    Words(line.person.name, 17, paint.text, FontWeight.SemiBold)
                    if (line.person.detail.isNotBlank()) Words(line.person.detail, 14, paint.soft)
                }
                Icon(painterResource(R.drawable.ui_chevron_right), null, Modifier.size(20.dp), tint = paint.soft)
            }
        }
        if (index < lines.lastIndex) Line()
    }
}

@Composable
private fun QuietCallers(view: QuietView, actions: MainActions) {
    val paint = LocalPaint.current
    Heading("Quiet callers", Modifier.padding(top = 6.dp, bottom = 8.dp))
    if (!view.possible) {
        Words("This needs Android 10 or later and Android’s call screening.", 16, paint.soft, lines = 4)
        return
    }
    SwitchRow("Keep these callers quiet", "The phone does not ring. You still see the call", view.on, line = false, change = actions::quiet)
    Section(if (view.numbers.isEmpty()) "Quiet" else "Quiet, ${numbers(view.numbers.size)}", 14.dp)
    view.numbers.forEachIndexed { index, (number, note) ->
        Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(note.ifBlank { number }, 17, paint.text, FontWeight.SemiBold)
                if (note.isNotBlank()) Words(number, 14, paint.soft)
            }
            RoundIcon(R.drawable.ui_close, "Remove ${note.ifBlank { number }}", paint.soft) { actions.removeQuiet(number) }
        }
        if (index < view.numbers.lastIndex) Line()
    }
    Quiet("Add a number", icon = R.drawable.ui_plus, onClick = actions::addQuiet)
    Section("More", 14.dp)
    SettingRow(R.drawable.call_phone, "Always let ring", if (view.always == 0) "Nobody yet" else numbers(view.always), onClick = actions::alwaysRing)
    SettingRow(R.drawable.call_phone_off, "Refuse calls completely", if (view.refuse) "On, ${numbers(view.refused)}. The caller is turned away"
        else "Off. The caller would be turned away", line = false, onClick = actions::refuse)
}

@Composable
private fun Source(view: SourceView, actions: MainActions) {
    val paint = LocalPaint.current
    Heading("Contacts", Modifier.padding(top = 6.dp))
    Section("Family book", 14.dp)
    if (view.connected) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Words(view.server, 16, paint.text, FontWeight.SemiBold, lines = 2)
            Words("Dialer only reads it. ${people(view.people)}", 14, paint.soft, lines = 2)
            Words(view.status, 14, paint.soft, lines = 3)
        }
        Line()
        SwitchRow("Refresh by itself", if (view.autoPossible) "While you look at People" else "Needs your sign-in saved on this phone", view.auto && view.autoPossible,
            view.autoPossible, change = actions::autoRefresh)
        SettingRow(R.drawable.ui_refresh_cw, if (view.loading) "Refreshing…" else "Refresh now", view.updated, onClick = { if (!view.loading) actions.refreshSource() }) {}
        SettingRow(R.drawable.ui_log_out, "Disconnect", "Removes its people from Dialer", line = false, color = paint.no, onClick = actions::disconnectSource) {}
    } else {
        Words(if (view.saved) view.status else "The people your family shares. Dialer reads them from your own server and never changes them.", 16, paint.soft,
            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp), lines = 6)
        if (view.loading) Words("Opening…", 16, paint.soft) else Filled(if (view.saved) "Manage saved people" else "Connect", onClick = actions::connectSource)
    }
    Section("This phone", 20.dp)
    SettingRow(R.drawable.ui_contacts, "People saved on the phone", if (view.phoneAllowed) people(view.phonePeople) else "Dialer cannot see them",
        line = false, onClick = { if (view.phoneAllowed) actions.appInfo() else actions.allow("contacts") }) {
        Words(if (view.phoneAllowed) "Allowed" else "Allow", 15, if (view.phoneAllowed) paint.yes else paint.brand, FontWeight.SemiBold)
    }
    if (view.connected && view.books.isNotEmpty()) {
        Section("Address books", 20.dp)
        view.books.forEachIndexed { index, book ->
            SwitchRow(book.name, if (book.on) "Shown in Dialer" else "Not loaded", book.on, !view.loading, index < view.books.lastIndex) { actions.book(book.id, it) }
        }
    }
}
