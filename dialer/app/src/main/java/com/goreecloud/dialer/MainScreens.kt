package com.goreecloud.dialer

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

/** The colors of the drawings approved on December 27, 2026. Every text pair keeps at least 4.5 to 1. */
private class Paint(val dark: Boolean, val back: Color, val tonal: Color, val text: Color, val soft: Color, val line: Color,
    val brand: Color, val onBrand: Color, val chosen: Color, val onChosen: Color, val yes: Color, val no: Color,
    val panel: Color, val key: Color, val bar: Color, val barLine: Color)

private val LightPaint = Paint(false, Color(0xFFF5F9F9), Color(0xFFE6EFF0), Color(0xFF0C2024), Color(0xFF4C6266), Color(0xFFDBE6E7),
    Color(0xFF00697A), Color.White, Color(0xFFCFEFF3), Color(0xFF064D58), Color(0xFF166B4B), Color(0xFFB3261E),
    Color(0xFF064D58), Color(0xFF0A5C69), Color.White, Color(0xFFD5E1E2))
private val DarkPaint = Paint(true, Color(0xFF081214), Color(0xFF13262A), Color(0xFFE9F5F6), Color(0xFF9BB2B6), Color(0xFF1B2B2E),
    Color(0xFF8BE7F1), Color(0xFF003A42), Color(0xFF0F4C57), Color(0xFFD7FAFF), Color(0xFF95E0BB), Color(0xFFFF9C93),
    Color(0xFF0C2B31), Color(0xFF123B43), Color(0xFF14262A), Color(0xFF284045))
private val LocalPaint = staticCompositionLocalOf { LightPaint }

// On the teal panel and over photos the colors are the same in light and dark.
private val CallGreen = Color(0xFF17854F)
private val OnPanelSoft = Color(0xFFB5E3E9)
private val Glass = Color(0xFF062026).copy(alpha = .6f)
private val Night = Color(0xFF04141A)

/** The part of the screen that Android's own navigation covers. Lists scroll behind it, so nothing ends in a hard line. */
private val LocalBelow = staticCompositionLocalOf { 0.dp }
/** The part that the clock and battery cover. Pictures at the top go behind it, words never do. */
private val LocalAbove = staticCompositionLocalOf { 0.dp }
private val barSpace: Dp
    @Composable get() = 100.dp + LocalBelow.current

/** Tells Android whether the clock stands on something light. */
private val LocalClock = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
private fun ClockOn(light: Boolean) {
    val tell = LocalClock.current
    LaunchedEffect(light) { tell(light) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainScreen(ui: MainUi, actions: MainActions, darkIcons: (Boolean) -> Unit = {}) {
    val view = ui.view ?: return
    val paint = if (isSystemInDarkTheme()) DarkPaint else LightPaint
    val density = LocalDensity.current
    val above = with(density) { ui.above.toDp() }
    CompositionLocalProvider(LocalPaint provides paint, LocalBelow provides with(density) { ui.below.toDp() }, LocalClock provides darkIcons) {
        Box(Modifier.fillMaxSize().background(paint.back).testTag("main-screen")) {
            Column(Modifier.fillMaxSize()) {
                if (view.callGoingOn) ReturnToCall(above, actions)
                CompositionLocalProvider(LocalAbove provides if (view.callGoingOn) 0.dp else above) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        when (view.tab) {
                            "recents" -> view.recents?.let { Calls(it, view.callGoingOn, actions) }
                            "contacts" -> view.people?.let { People(it, actions) }
                            "person" -> view.person?.let { Person(it, view.callGoingOn, actions) }
                            "settings" -> Settings(view, actions)
                            else -> view.keypad?.let { Keypad(it, ui, actions) }
                        }
                    }
                }
            }
            val main = view.tab in listOf("recents", "keypad", "contacts") && view.people?.pickingFor == null
            if (main && !WindowInsets.isImeVisible) Bar(view.tab, actions, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalBelow.current))
        }
    }
}

@Composable
private fun ReturnToCall(above: Dp, actions: MainActions) {
    ClockOn(!LocalPaint.current.dark)
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = above + 6.dp, bottom = 6.dp).heightIn(min = 54.dp).clip(RoundedCornerShape(20.dp))
        .background(CallGreen).clickable(role = Role.Button, onClick = actions::returnToCall).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.call_phone_fill), null, Modifier.size(22.dp), tint = Color.White)
        Words("Return to call", 16, Color.White, FontWeight.Bold)
    }
}

@Composable
private fun Bar(tab: String, actions: MainActions, modifier: Modifier) {
    val paint = LocalPaint.current
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
        Row(modifier.padding(start = 20.dp, end = 20.dp, bottom = 18.dp).widthIn(max = 520.dp).fillMaxWidth()
            .shadow(if (paint.dark) 14.dp else 10.dp, RoundedCornerShape(28.dp))
            .background(paint.bar, RoundedCornerShape(28.dp)).border(1.dp, paint.barLine, RoundedCornerShape(28.dp))
            .height(68.dp).padding(6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((id, name, icon) in listOf(Triple("recents", "Calls", R.drawable.ui_clock), Triple("keypad", "Keypad", R.drawable.call_keypad),
                Triple("contacts", "People", R.drawable.ui_user))) {
                val chosen = id == tab
                val ink = if (chosen) paint.onChosen else paint.soft
                Row(Modifier.weight(if (id == "keypad") 1.2f else 1f).fillMaxHeight().clip(RoundedCornerShape(22.dp))
                    .background(if (chosen) paint.chosen else Color.Transparent)
                    .selectable(chosen, role = Role.Tab) { actions.tab(id) }.testTag("tab-$id"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
                    Icon(painterResource(icon), null, Modifier.size(20.dp), tint = ink)
                    Words(name, 14, ink, FontWeight.SemiBold)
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
private fun Big(text: String, size: Int, color: Color, modifier: Modifier = Modifier, lines: Int = 2) {
    Text(text, modifier.semantics { heading() }, color = color, fontSize = size.sp, lineHeight = (size * 1.04f).sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.04).em, maxLines = lines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.displayLarge)
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) = Big(text, 34, LocalPaint.current.text, modifier, 3)

@Composable
private fun Section(text: String, top: Dp = 18.dp) {
    Words(text, 14, LocalPaint.current.text, FontWeight.Bold, Modifier.padding(top = top, bottom = 2.dp).semantics { heading() })
}

@Composable
private fun Line() = HorizontalDivider(color = LocalPaint.current.line)

/** An icon to press. With [back] it stands on its own rounded square. */
@Composable
private fun RoundIcon(@DrawableRes icon: Int, label: String, tint: Color = LocalPaint.current.text, back: Color = Color.Transparent, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(17.dp)).background(back).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(23.dp), tint = tint) }
}

@Composable
private fun SettingsIcon(actions: MainActions, tint: Color = LocalPaint.current.text, back: Color = LocalPaint.current.tonal) =
    RoundIcon(R.drawable.ui_settings, "Settings", tint, back) { actions.page("") }

@Composable
private fun Avatar(initials: String?, tint: PersonTint, photo: ImageBitmap?, size: Dp) {
    val shape = RoundedCornerShape(size * .34f)
    if (photo != null) Image(photo, null, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
    else Box(Modifier.size(size).background(Color(tint.light), shape), contentAlignment = Alignment.Center) {
        if (initials != null) Text(initials, Modifier.clearAndSetSemantics {}, color = Color(tint.ink), fontWeight = FontWeight.Bold,
            fontSize = with(LocalDensity.current) { (size * .36f).toSp() }, lineHeight = with(LocalDensity.current) { (size * .44f).toSp() },
            style = MaterialTheme.typography.bodyLarge.copy(letterSpacing = 0.em), maxLines = 1)
        else Icon(painterResource(R.drawable.ui_user), null, Modifier.size(size * .5f), tint = Color(tint.ink))
    }
}

@Composable
private fun marked(text: String, range: IntRange?): AnnotatedString {
    val brand = LocalPaint.current.brand
    return buildAnnotatedString {
        append(text)
        if (range != null && range.first >= 0 && range.last < text.length)
            addStyle(SpanStyle(color = brand, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline), range.first, range.last + 1)
    }
}

/** [letter] stands beside the first person of each letter. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonRow(person: PersonLine, height: Dp, onOpen: () -> Unit, onMore: (() -> Unit)?, onCall: (() -> Unit)?, letter: String? = null, letters: Boolean = false) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().heightIn(min = height), verticalAlignment = Alignment.CenterVertically) {
        if (letters) Box(Modifier.width(33.dp)) {
            if (letter != null) Words(letter, 19, paint.brand, FontWeight.Bold, Modifier.semantics { heading() })
        }
        Row(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).combinedClickable(role = Role.Button, onClick = onOpen,
            onLongClickLabel = if (onMore != null) "More" else null, onLongClick = onMore).padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Avatar(person.initials, person.tint, person.photo, 48.dp)
            Column(Modifier.weight(1f)) {
                Words(marked(person.name, person.nameMark), 17, paint.text, FontWeight.SemiBold)
                if (person.detail.isNotBlank()) Words(marked(person.detail, person.detailMark), 14, paint.soft)
            }
        }
        if (onCall != null && person.callable) RoundIcon(R.drawable.call_phone_fill, "Call ${person.name}", paint.brand, onClick = onCall)
    }
}

@Composable
private fun SearchField(text: String, hint: String, onText: (String) -> Unit, focus: Boolean = false, onClose: (() -> Unit)? = null) {
    val paint = LocalPaint.current
    val asked = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { asked.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp).background(paint.tonal, RoundedCornerShape(20.dp))
        .padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
    Row(Modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(21.dp)).background(if (soft) paint.tonal else paint.brand)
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
        Text(title, Modifier.padding(top = 26.dp).semantics { heading() }, color = paint.text, fontSize = 28.sp, lineHeight = 31.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-0.035).em, textAlign = TextAlign.Center, style = MaterialTheme.typography.displayLarge)
        Words(text, 16, paint.soft, modifier = Modifier.padding(top = 10.dp, bottom = 24.dp), lines = 6, align = TextAlign.Center)
        more()
    }
}

/** The app icon in its own shape. The launcher artwork keeps its drawing in the middle 72 of 108 units. */
@Composable
private fun AppIconArt(size: Dp = 156.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .235f)).background(Color(0xFF00697A)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.dialer_launcher_foreground), null, Modifier.requiredSize(size * 1.5f), contentScale = ContentScale.FillBounds)
    }
}

@Composable
private fun IconArt(@DrawableRes icon: Int) {
    val paint = LocalPaint.current
    Box(Modifier.size(128.dp).background(paint.chosen, RoundedCornerShape(44.dp)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(56.dp), tint = paint.onChosen)
    }
}

/** The two large buttons under a person: one to call, one to write. */
@Composable
private fun CallAndMessage(call: String, spoken: String, onCall: () -> Unit, onMessage: () -> Unit, message: Boolean = true) {
    // Side by side while the words fit, below each other with large text.
    val stacked = LocalDensity.current.fontScale >= 1.5f
    val first: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(21.dp)).background(Color.White).clickable(role = Role.Button, onClick = onCall)
            .semantics { contentDescription = spoken }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            Icon(painterResource(R.drawable.call_phone_fill), null, Modifier.size(21.dp), tint = Color(0xFF147A48))
            Words(call, 17, Color(0xFF0C2024), FontWeight.Bold)
        }
    }
    val second: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(21.dp)).background(Glass).background(Color.White.copy(alpha = .12f))
            .clickable(role = Role.Button, onClick = onMessage).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally)) {
            Icon(painterResource(R.drawable.ui_message), null, Modifier.size(20.dp), tint = Color.White)
            Words("Message", 16, Color.White, FontWeight.SemiBold)
        }
    }
    if (stacked) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { first(Modifier.fillMaxWidth()); if (message) second(Modifier.fillMaxWidth()) }
    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { first(Modifier.weight(1f)); if (message) second(Modifier) }
}

/** How long a call took, as a bar. An hour and more fill it. */
@Composable
private fun LengthBar(seconds: Long) {
    if (seconds <= 0) return
    Box(Modifier.width((seconds / 60f * 1.75f).coerceIn(6f, 105f).dp).height(6.dp).background(LocalPaint.current.brand, CircleShape))
}

/** Large areas in a person's color match the call screen: light by day, deep by night, and gray for nobody known. */
private fun groundOf(tint: PersonTint, dark: Boolean): Color =
    if (tint == PersonTint.Unknown) Color(0xFF2B3436) else Color(if (dark) tint.dark else tint.light)
private fun onGround(tint: PersonTint, dark: Boolean): Color =
    if (tint == PersonTint.Unknown || dark) Color(0xFFF4F4F4) else Color(tint.ink)
private fun lightGround(tint: PersonTint, dark: Boolean) = !dark && tint != PersonTint.Unknown

/** A person without a photo: the first letter, very large, in the person's color. Nobody known: the gray figure of the call screen. */
@Composable
private fun LetterArt(initials: String?, tint: PersonTint, modifier: Modifier) {
    val dark = LocalPaint.current.dark
    BoxWithConstraints(modifier.background(groundOf(tint, dark)).clipToBounds(), contentAlignment = Alignment.CenterEnd) {
        val letter = onGround(tint, dark).copy(alpha = .12f)
        val height = maxHeight
        if (initials.isNullOrBlank()) Canvas(Modifier.fillMaxSize()) {
            val middle = Offset(size.width * .74f, size.height * .4f)
            val head = minOf(size.height * .21f, size.width * .24f)
            val figure = if (tint == PersonTint.Unknown) Color(0xFF3A474A) else letter
            drawCircle(figure, head, middle)
            drawCircle(figure, head * 2.3f, Offset(middle.x, middle.y + head * 3.65f))
        }
        else Text(initials.take(1), Modifier.clearAndSetSemantics {}.wrapContentSize(unbounded = true).offset(x = 10.dp), color = letter, fontWeight = FontWeight.Bold,
            fontSize = with(LocalDensity.current) { (height * 1.15f).toSp() }, lineHeight = with(LocalDensity.current) { (height * 1.15f).toSp() },
            style = MaterialTheme.typography.displayLarge, maxLines = 1, softWrap = false)
    }
}

// Keypad

@Composable
private fun Keypad(view: KeypadView, ui: MainUi, actions: MainActions) {
    val density = LocalDensity.current
    val paint = LocalPaint.current
    val above = LocalAbove.current
    val below = LocalBelow.current
    ClockOn(!paint.dark)
    // The digits are already large. Without this limit very large text would push Call off a small screen.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.5f))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val room = maxHeight - above - below
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 20.dp, end = 20.dp, top = above + 4.dp, bottom = barSpace)) {
                    Number(ui, actions)
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) { Suggestions(view, ui, actions, maxHeight) }
                }
                Panel(view, ui, actions, ((room - 190.dp) / 4).coerceIn(34.dp, 76.dp), RoundedCornerShape(topStart = 34.dp), Modifier.weight(1f).fillMaxHeight(), above)
            } else {
                // What the panel holds besides its keys: its edges, the row with Call, and the bar.
                val rest = 205.dp
                val wanted = when { room >= 740.dp -> 280.dp; room >= 640.dp -> 205.dp; else -> 135.dp }
                val key = ((room - wanted - rest) / 4).coerceIn(40.dp, 76.dp)
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxWidth().weight(1f).padding(start = 20.dp, end = 20.dp, top = above + 4.dp)) {
                        Number(ui, actions)
                        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) { Suggestions(view, ui, actions, maxHeight) }
                    }
                    Panel(view, ui, actions, key, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp), Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Panel(view: KeypadView, ui: MainUi, actions: MainActions, key: Dp, shape: RoundedCornerShape, modifier: Modifier, above: Dp = 0.dp) {
    val paint = LocalPaint.current
    Column(modifier.clip(shape).background(paint.panel).padding(start = 20.dp, end = 20.dp, top = above + 18.dp, bottom = barSpace)) {
        Column(Modifier.fillMaxWidth().widthIn(max = 480.dp).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(26.dp)), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
                "*" to "", "0" to "+", "#" to "").chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().height(key), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEach { (digit, letters) ->
                        val slot = digit.toInt10()?.takeIf { it in 2..9 }
                        Key(digit, letters, slot?.let { view.speed[it] }, key < 54.dp, Modifier.weight(1f), {
                            ui.type(digit); actions.typed()
                        }, when {
                            digit == "0" -> ({ ui.type("+"); actions.typed() })
                            digit == "1" -> actions::voicemail
                            slot != null && view.speed[slot] != null -> ({ actions.speedKey(slot) })
                            else -> null
                        })
                    }
                }
            }
        }
        CallRow(ui, actions, if (key < 50.dp) 54.dp else 64.dp)
    }
}

@Composable
private fun Suggestions(view: KeypadView, ui: MainUi, actions: MainActions, room: Dp) {
    val paint = LocalPaint.current
    val scale = LocalDensity.current.fontScale
    if (ui.draft.text.isNotEmpty()) {
        // Show as many people as fit whole, never half a row.
        val row = if (scale > 1.15f) 74.dp else 64.dp
        Column(Modifier.fillMaxWidth()) {
            view.matches.take((room / row).toInt().coerceIn(1, 3)).forEach { person ->
                PersonRow(person, row, { actions.useMatch(person.id) }, null, { actions.callPerson(person.id) })
            }
        }
        return
    }
    val tile = room - 58.dp
    when {
        view.favorites.isEmpty() -> if (room >= 90.dp) Words("People you mark as a favorite show up here. Open someone and press the star.", 15, paint.soft,
            modifier = Modifier.padding(top = 14.dp), lines = 3)
        tile >= 60.dp -> Column {
            Section("Favorites", 12.dp)
            Box(Modifier.padding(top = 6.dp)) { Portraits(view.favorites, tile.coerceAtMost(140.dp), true, actions) }
        }
        room >= 64.dp -> Box(Modifier.padding(top = 4.dp)) { Portraits(view.favorites, room - 12.dp, true, actions) }
    }
}

/** People as pictures, edge to edge. [rounded] closes the strip with round ends. */
@Composable
private fun Portraits(people: List<PersonLine>, height: Dp, rounded: Boolean, actions: MainActions) {
    val dark = LocalPaint.current.dark
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val few = people.size <= 4
        val width = if (rounded && few) (maxWidth - 3.dp * (people.size - 1)) / people.size.coerceAtLeast(3) else (height * .72f).coerceAtLeast(84.dp)
        LazyRow(Modifier.fillMaxWidth().then(if (rounded) Modifier.clip(RoundedCornerShape(24.dp)) else Modifier), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            items(people.size) { index ->
                val person = people[index]
                Box(Modifier.width(width).height(height).background(groundOf(person.tint, dark)).clickable(role = Role.Button) { actions.callPerson(person.id) }
                    .semantics { contentDescription = "Call ${person.name}" }) {
                    if (person.photo != null) {
                        Image(person.photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.4f))
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.46f).background(Brush.verticalGradient(
                            0f to Color.Transparent, .55f to Night.copy(alpha = .66f), 1f to Night.copy(alpha = .86f))))
                    } else LetterArt(person.initials, person.tint, Modifier.fillMaxSize())
                    Words(person.name.substringBefore(' '), 15, if (person.photo != null) Color.White else onGround(person.tint, dark), FontWeight.Bold,
                        Modifier.align(Alignment.BottomStart).padding(horizontal = 11.dp, vertical = 8.dp).clearAndSetSemantics {})
                }
            }
        }
    }
}

/** The number stays a real text field: paste, a cursor and a connected keyboard work. Only the on-screen keyboard is held back. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Number(ui: MainUi, actions: MainActions) {
    val paint = LocalPaint.current
    val typed = ui.draft.text
    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).padding(end = 10.dp), contentAlignment = Alignment.CenterStart) {
            val scale = LocalDensity.current.fontScale
            val size = (maxWidth.value / scale / (typed.length.coerceAtLeast(1) * .62f)).coerceIn(18f, 50f / scale.coerceAtLeast(1f))
            if (typed.isEmpty()) Text("Name or number", color = paint.soft, fontSize = (30 / scale.coerceAtLeast(1f)).sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-0.035).em, maxLines = 1, style = MaterialTheme.typography.displayLarge)
            InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) {
                BasicTextField(ui.draft, { next -> ui.draft = next.copy(text = next.text.replace("\n", "").take(120)); actions.typed() },
                    Modifier.fillMaxWidth().semantics { contentDescription = "Phone number" }, singleLine = true, cursorBrush = SolidColor(paint.brand),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { actions.call() }),
                    textStyle = MaterialTheme.typography.displayLarge.copy(color = paint.text, fontSize = size.sp, lineHeight = (size * 1.15f).sp,
                        fontWeight = FontWeight.Bold, letterSpacing = (-0.035).em, fontFeatureSettings = "tnum"))
            }
        }
        if (typed.isEmpty()) SettingsIcon(actions)
        else RoundIcon(R.drawable.call_user_plus, "Save as a new contact", back = paint.tonal) { actions.saveTyped() }
    }
}

private fun String.toInt10(): Int? = singleOrNull()?.takeIf { it in '0'..'9' }?.let { it - '0' }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(digit: String, letters: String, held: PersonLine?, low: Boolean, modifier: Modifier, onPress: () -> Unit, onHold: (() -> Unit)?) {
    val spoken = when {
        digit == "0" -> "Zero. Hold for plus"
        digit == "1" -> "1. Hold for voicemail"
        digit == "*" -> "Star"
        digit == "#" -> "Pound"
        held != null -> "$digit, $letters. Hold for ${held.name}"
        else -> "$digit, $letters"
    }
    Box(modifier.fillMaxHeight().background(LocalPaint.current.key).combinedClickable(role = Role.Button, onClick = onPress,
        onLongClickLabel = when { digit == "0" -> "Plus"; digit == "1" -> "Voicemail"; held != null -> "Bring up ${held.name}"; else -> null }, onLongClick = onHold)
        .semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
        // Keys have a fixed height, so their text does not grow past it.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(if (low) 1f else 1.2f))) {
            Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(digit, color = Color.White, fontSize = if (low) 25.sp else 31.sp, lineHeight = if (low) 27.sp else 34.sp, fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.02).em, style = MaterialTheme.typography.displayLarge)
                if (digit == "1") Icon(painterResource(R.drawable.ui_voicemail), null, Modifier.size(if (low) 13.dp else 16.dp), tint = OnPanelSoft)
                else if (letters.isNotEmpty()) Text(letters, color = OnPanelSoft, fontSize = if (low) 10.sp else 12.sp, lineHeight = if (low) 12.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = .09.em, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (held != null) Box(Modifier.align(Alignment.TopEnd).padding(if (low) 5.dp else 10.dp)) { Avatar(held.initials?.take(1), held.tint, held.photo, if (low) 20.dp else 24.dp) }
    }
}

@Composable
private fun PanelButton(@DrawableRes icon: Int, text: String, spoken: String, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.width(84.dp).height(height).clip(RoundedCornerShape(24.dp)).background(LocalPaint.current.key).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(21.dp), tint = Color.White)
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
            Words(text, 13, Color.White, FontWeight.SemiBold, Modifier.clearAndSetSemantics {})
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.CallRow(ui: MainUi, actions: MainActions, height: Dp) {
    Row(Modifier.fillMaxWidth().widthIn(max = 480.dp).align(Alignment.CenterHorizontally).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelButton(R.drawable.ui_card_sim, "SIM", "Call using SIM", height, onClick = actions::chooseSim)
        Row(Modifier.weight(1f).height(height).clip(RoundedCornerShape(24.dp)).background(CallGreen).clickable(role = Role.Button, onClick = actions::call)
            .semantics { contentDescription = "Place phone call" }, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            Icon(painterResource(R.drawable.call_phone_fill), null, Modifier.size(24.dp), tint = Color.White)
            Words("Call", 19, Color.White, FontWeight.Bold, Modifier.clearAndSetSemantics {})
        }
        if (ui.draft.text.isEmpty()) PanelButton(R.drawable.ui_voicemail, "Voicemail", "Voicemail", height, onClick = actions::voicemail)
        else Box(Modifier.width(84.dp).height(height).clip(RoundedCornerShape(24.dp)).background(LocalPaint.current.key).combinedClickable(role = Role.Button,
            onClick = { ui.erase(); actions.typed() }, onLongClickLabel = "Clear number",
            onLongClick = { ui.draft = androidx.compose.ui.text.input.TextFieldValue(""); actions.typed() })
            .semantics { contentDescription = "Delete last digit" }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ui_delete), null, Modifier.size(25.dp), tint = Color.White)
        }
    }
}

// Calls

@Composable
private fun Calls(view: RecentsView, inCall: Boolean, actions: MainActions) {
    val paint = LocalPaint.current
    val above = LocalAbove.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val missed = view.missed.takeIf { view.allowed && !view.failed && view.any && !view.searching }
    // The clock stands on the picture until the list has moved over it.
    val covered by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 500 } }
    if (!inCall) ClockOn(if (missed != null && !covered) missed.photo == null && lightGround(missed.call.tint, paint.dark) else !paint.dark)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = barSpace)) {
            if (missed != null) item(key = "missed") { MissedHeader(missed, actions) }
            else item(key = "title") {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = above + 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Big("Calls", 38, paint.text, Modifier.weight(1f), 1)
                    if (view.allowed && view.any) RoundIcon(R.drawable.ui_search, "Search calls", back = paint.tonal) { actions.searchCalls(!view.searching) }
                    SettingsIcon(actions)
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
                    if (view.loading) Words("Loading…", 16, paint.soft, modifier = Modifier.padding(20.dp))
                    else EmptyPage("No calls yet", "Calls you make and get show up here.", { IconArt(R.drawable.ui_clock) }) {
                        Filled("Open keypad", soft = true, icon = R.drawable.call_keypad) { actions.tab("keypad") }
                    }
                }
                return@LazyColumn
            }
            if (view.searching) item {
                Box(Modifier.padding(horizontal = 20.dp)) { SearchField(view.term, "Search calls", actions::callTerm, focus = view.term.isEmpty()) { actions.searchCalls(false) } }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf("All", "Missed", "Incoming", "Outgoing", "Declined", "Blocked").forEach { name ->
                        val chosen = name == view.filter
                        Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(if (chosen) paint.text else Color.Transparent)
                            .selectable(chosen, role = Role.RadioButton) { actions.filter(name) }.padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
                            Words(name, 15, if (chosen) paint.back else paint.soft, FontWeight.SemiBold)
                        }
                    }
                }
            }
            if (view.days.isEmpty()) item {
                EmptyPage("Nothing here", if (view.term.isNotBlank()) "No call fits this search." else "No ${view.filter.lowercase()} calls.",
                    { IconArt(R.drawable.ui_search) }) { Filled("Show all calls", soft = true) { actions.callTerm(""); actions.filter("All") } }
            }
            view.days.forEach { day ->
                item { Box(Modifier.padding(horizontal = 20.dp)) { Section(day.title, 12.dp) } }
                items(day.calls.size) { index ->
                    val call = day.calls[index]
                    Column(Modifier.padding(start = 20.dp, end = 12.dp)) { CallRowLine(call, open == call.id, { open = if (open == call.id) null else call.id }, actions) }
                }
            }
            if (view.days.isNotEmpty() && !view.searching) item { Box(Modifier.padding(start = 16.dp, top = 6.dp)) { Quiet("How many calls", icon = R.drawable.ui_clock, onClick = actions::callCounts) } }
        }
        if (missed == null || covered) UnderClock(Modifier.align(Alignment.TopCenter), list.canScrollBackward)
    }
}

/** Keeps the clock readable while a list scrolls behind it. */
@Composable
private fun UnderClock(modifier: Modifier, scrolled: Boolean) {
    if (scrolled) Box(modifier.fillMaxWidth().height(LocalAbove.current).background(LocalPaint.current.back.copy(alpha = .94f)))
}

@Composable
private fun MissedHeader(missed: MissedLine, actions: MainActions) {
    val above = LocalAbove.current
    val call = missed.call
    val photo = missed.photo
    val scale = LocalDensity.current.fontScale
    val dark = LocalPaint.current.dark
    val ground = if (photo != null) Color(missed.ground) else groundOf(call.tint, dark)
    val ink = if (photo != null) Color.White else onGround(call.tint, dark)
    Box(Modifier.fillMaxWidth().heightIn(min = above + 262.dp).clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)).background(ground).testTag("missed-header")) {
        if (photo != null) {
            Box(Modifier.matchParentSize()) {
                Image(photo, null, Modifier.align(Alignment.CenterEnd).fillMaxWidth(.56f).fillMaxHeight(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.5f))
            }
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to ground, .5f to ground, .74f to ground.copy(alpha = 0f))))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(.62f to Color.Transparent, 1f to ground.copy(alpha = .9f))))
        } else LetterArt(call.initials, call.tint, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().heightIn(min = above + 262.dp).padding(start = 20.dp, end = 16.dp, top = above + 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                RoundIcon(R.drawable.ui_search, "Search calls", Color.White, Glass) { actions.searchCalls(true) }
                SettingsIcon(actions, Color.White, Glass)
            }
            Column(Modifier.padding(top = 10.dp)) {
                // Leave the face free: the name keeps to the left part, where the ground is solid. Large text wraps instead of covering it.
                Column(Modifier.fillMaxWidth(if (photo != null) .56f else 1f)) {
                    Big(missed.title, if (scale >= 1.3f || missed.title.length > 24) 30 else 38, ink, lines = 3)
                    Words(missed.detail, 15, ink, FontWeight.Medium, Modifier.padding(top = 8.dp), lines = 3)
                }
                Spacer(Modifier.height(16.dp))
                CallAndMessage("Call back", "Call ${call.title} back", { actions.callBack(call.id) }, { actions.message(call.id) })
            }
        }
    }
}

@Composable
private fun CallRowLine(call: CallLine, open: Boolean, onOpen: () -> Unit, actions: MainActions) {
    val paint = LocalPaint.current
    val missed = call.kind == CallKind.Missed
    val ink = if (missed) paint.no else paint.soft
    // With large text the time gets its own line, so the name keeps the whole width.
    val large = LocalDensity.current.fontScale >= 1.3f
    Row(Modifier.fillMaxWidth().heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClickLabel = if (open) "Close" else "More", onClick = onOpen)
            .semantics { stateDescription = if (open) "Open" else "Closed" }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!large) Words(call.time.replace(' ', '\n').replace('\u202F', '\n'), 13, paint.soft, FontWeight.Medium, Modifier.width(44.dp), lines = 2)
            Avatar(call.initials, call.tint, call.photo, 46.dp)
            Column(Modifier.weight(1f)) {
                Row {
                    Words(call.title, 17, paint.text, FontWeight.SemiBold, Modifier.weight(1f, fill = false))
                    if (call.count > 1) Words(" (${call.count})", 17, paint.soft, FontWeight.Medium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    val answered = call.length != null && (call.kind == CallKind.Incoming || call.kind == CallKind.Outgoing)
                    Icon(painterResource(call.kind.icon), if (answered) call.kind.label else null, Modifier.size(16.dp), tint = ink)
                    if (answered) LengthBar(call.seconds)
                    Words(if (answered) call.length.orEmpty() else call.kind.label, 14, ink, if (missed) FontWeight.SemiBold else FontWeight.Normal)
                }
                if (large) Words(call.time, 14, paint.soft)
            }
        }
        if (call.callable) RoundIcon(R.drawable.call_phone_fill, "Call ${call.title}", paint.brand) { actions.callBack(call.id) }
        else Spacer(Modifier.size(48.dp))
    }
    if (open && call.callable) Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Small(R.drawable.ui_message, "Message", RoundedCornerShape(20.dp, 8.dp, 8.dp, 20.dp)) { actions.message(call.id) }
        Small(R.drawable.ui_clock, "All calls", RoundedCornerShape(8.dp)) { actions.allCalls(call.id) }
        Small(R.drawable.ui_user, if (call.known) "Person" else "Add", RoundedCornerShape(8.dp, 20.dp, 20.dp, 8.dp)) { actions.caller(call.id) }
    }
}

@Composable
private fun RowScope.Small(@DrawableRes icon: Int, text: String, shape: RoundedCornerShape, onClick: () -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape).background(paint.chosen).clickable(role = Role.Button, onClick = onClick)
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
    val above = LocalAbove.current
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val picking = view.pickingFor != null
    val nobody = view.people.isEmpty() && view.term.isEmpty()
    ClockOn(!paint.dark)
    // The letter of each person who starts a new one.
    val starts = remember(view.people) {
        var last = ""
        view.people.map { person -> ContactNavigation.section(person.name).let { letter -> if (letter != last) letter.also { last = it } else null } }
    }
    val letters = remember(starts) { starts.mapIndexedNotNull { index, letter -> letter?.let { it to index } } }
    val strip = view.favorites.isNotEmpty() && view.term.isEmpty() && !picking
    val index = letters.size > 4 && !nobody && LocalDensity.current.fontScale < 1.6f
    val before = 3 + if (strip) 1 else 0
    // The index stands beside the names, never on the pictures above them. It keeps its place while a finger is on it.
    val density = LocalDensity.current
    val names by remember(before, above) { derivedStateOf {
        val seen = list.layoutInfo.visibleItemsInfo
        val first = seen.firstOrNull { it.index == before }
        when {
            first != null -> maxOf(with(density) { first.offset.toDp() }, above)
            seen.isEmpty() || seen.last().index < before -> null
            else -> above
        }
    } }
    var held by remember { mutableStateOf<Dp?>(null) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = if (picking) 24.dp + LocalBelow.current else barSpace)) {
            item {
                if (picking) Column(Modifier.padding(start = 20.dp, end = 20.dp, top = above + 4.dp)) {
                    Box(Modifier.offset(x = (-12).dp)) { RoundIcon(R.drawable.call_arrow_left, "Back", onClick = actions::back) }
                    Heading("Choose someone for ${view.pickingFor}", Modifier.padding(top = 6.dp))
                    Quiet("Type a number", icon = R.drawable.call_keypad, onClick = actions::typeNumberForSpeedDial)
                } else Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = above + 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Big("People", 38, paint.text, Modifier.weight(1f), 1)
                    RoundIcon(R.drawable.call_user_plus, "New contact", back = paint.tonal, onClick = actions::newPerson)
                    SettingsIcon(actions)
                }
            }
            item { if (!nobody) Box(Modifier.padding(horizontal = 20.dp)) { SearchField(view.term, "Search names and numbers", actions::peopleTerm) } }
            if (strip) item { Box(Modifier.padding(top = 16.dp)) { Portraits(view.favorites, 164.dp, false, actions) } }
            item { if (!picking && (view.allowed || view.connected)) SourceRow(view, actions) }
            if (nobody) item {
                when {
                    view.loading -> Words("Loading…", 16, paint.soft, modifier = Modifier.padding(20.dp))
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
            items(view.people.size) { at ->
                val person = view.people[at]
                Box(Modifier.padding(start = 20.dp, end = if (index) 24.dp else 12.dp)) {
                    PersonRow(person, 66.dp, { actions.openPerson(person.id) }, if (picking) null else ({ actions.morePerson(person.id) }),
                        if (picking) null else ({ actions.callPerson(person.id) }), starts[at], letters = true)
                }
            }
            if (!nobody && !view.allowed && !picking) item { Box(Modifier.padding(horizontal = 16.dp)) { Quiet("Also show people saved on this phone") { actions.allow("contacts") } } }
        }
        UnderClock(Modifier.align(Alignment.TopCenter), list.canScrollBackward)
        val from = held ?: names
        if (index && from != null) Letters(letters.map { it.first },
            Modifier.align(Alignment.TopEnd).padding(top = from, bottom = if (picking) LocalBelow.current else barSpace),
            { on -> held = if (on) from else null }) { at ->
            scope.launch { list.scrollToItem(before + letters[at].second, -with(density) { above.roundToPx() }) }
        }
    }
}

@Composable
private fun SourceRow(view: PeopleView, actions: MainActions) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val large = LocalDensity.current.fontScale >= 1.3f
        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClickLabel = "Choose whose people to show", onClick = actions::chooseSource)
            .heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Words(view.source, 15, paint.text, FontWeight.Bold, Modifier.weight(1f, fill = false))
                Icon(painterResource(R.drawable.ui_chevron_down), null, Modifier.size(17.dp), tint = paint.soft)
                if (view.updated != null && !large) Words(view.updated, 15, paint.soft, modifier = Modifier.padding(start = 4.dp))
            }
            if (view.updated != null && large) Words(view.updated, 14, paint.soft)
        }
        RoundIcon(R.drawable.ui_external, "Open Contacts", paint.soft, onClick = actions::openContacts)
    }
}

/** Slide or tap to jump. Hidden from screen readers, which have headings and search. */
@Composable
private fun Letters(letters: List<String>, modifier: Modifier, onHold: (Boolean) -> Unit, onJump: (Int) -> Unit) {
    val paint = LocalPaint.current
    val hold by rememberUpdatedState(onHold)
    val jump by rememberUpdatedState(onJump)
    BoxWithConstraints(modifier.fillMaxHeight().width(28.dp).testTag("letters"), contentAlignment = Alignment.Center) {
        val each = minOf(22f, maxHeight.value / letters.size)
        // Too low to read or hit, as on a phone held sideways: scrolling still works.
        if (each >= 9f) Column(Modifier.clearAndSetSemantics {}.pointerInput(letters) {
            awaitEachGesture {
                var change = awaitFirstDown()
                var last = -1
                hold(true)
                try {
                    while (true) {
                        change.consume()
                        val at = (change.position.y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                        if (at != last) { last = at; jump(at) }
                        change = awaitPointerEvent().changes.firstOrNull { it.id == change.id && it.pressed } ?: break
                    }
                } finally { hold(false) }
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

// One person

@Composable
private fun Person(view: PersonView, inCall: Boolean, actions: MainActions) {
    val paint = LocalPaint.current
    val above = LocalAbove.current
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Tall enough for a face, and the numbers below still show without scrolling.
            val height = (maxHeight * .62f).coerceIn(300.dp, 560.dp)
            val covered by remember(height) { derivedStateOf { scroll.value > with(density) { (height - above).toPx() } } }
            if (!inCall) ClockOn(if (covered) !paint.dark else view.photo == null && lightGround(view.tint, paint.dark))
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 28.dp + LocalBelow.current)) {
                PersonHeader(view, height, actions)
                Column(Modifier.padding(start = 20.dp, end = 12.dp)) {
                    view.numbers.forEachIndexed { at, number ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Words(number.number, 18, paint.text, FontWeight.SemiBold)
                                if (number.label.isNotBlank()) Words(number.label, 14, paint.soft)
                            }
                            RoundIcon(R.drawable.ui_message, "Message ${number.number}", paint.brand) { actions.messageNumber(number.id) }
                            RoundIcon(R.drawable.call_phone_fill, "Call ${number.number}", paint.brand) { actions.callNumber(number.id) }
                        }
                        if (at < view.numbers.lastIndex || view.calls?.isNotEmpty() == true) Line()
                    }
                    if (view.numbers.isEmpty()) Words("No phone number", 16, paint.soft, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                    if (view.calls?.isNotEmpty() == true) {
                        Section("Calls with ${view.name.substringBefore(' ')}", 18.dp)
                        view.calls.forEach { PastCall(it) }
                    }
                    if (view.facts.isNotEmpty()) {
                        Section("More", 18.dp)
                        view.facts.forEach { (what, value) ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {}) {
                                Words(value, 16, paint.text, FontWeight.Medium, lines = 6)
                                Words(what, 14, paint.soft)
                            }
                        }
                    }
                }
            }
            if (covered) Box(Modifier.fillMaxWidth().height(above).background(paint.back.copy(alpha = .94f)))
        }
    }
}

@Composable
private fun PersonHeader(view: PersonView, height: Dp, actions: MainActions) {
    val above = LocalAbove.current
    val photo = view.photo
    val dark = LocalPaint.current.dark
    val ink = if (photo != null) Color.White else onGround(view.tint, dark)
    Box(Modifier.fillMaxWidth().heightIn(min = height).clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)).background(if (photo != null) Night else groundOf(view.tint, dark))) {
        if (photo != null) {
            Image(photo, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.6f))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(.5f to Color.Transparent, .72f to Night.copy(alpha = .66f), 1f to Night.copy(alpha = .92f))))
        } else LetterArt(view.initials, view.tint, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().heightIn(min = height).padding(start = 16.dp, end = 16.dp, top = above + 4.dp, bottom = 20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIcon(R.drawable.call_arrow_left, "Back", Color.White, Glass, actions::back)
                Spacer(Modifier.weight(1f))
                if (view.canStar) RoundIcon(if (view.favorite) R.drawable.ui_star_fill else R.drawable.ui_star, if (view.favorite) "Remove from favorites" else "Add to favorites",
                    if (view.favorite) Color(0xFFFFC95C) else Color.White, Glass, actions::star)
                if (view.hasMore) RoundIcon(R.drawable.ui_more, "More", Color.White, Glass, actions::personMenu)
            }
            Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 24.dp)) {
                Big(view.name.trim().replaceFirst(" ", "\n").takeIf { view.name.length <= 28 } ?: view.name, if (view.name.length > 28) 34 else 44, ink, lines = 3)
                if (view.numbers.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    // With a label the button says which number it uses. Without one, several numbers are offered first.
                    val first = view.numbers.first()
                    val direct = first.label.isNotBlank() || view.numbers.size == 1
                    CallAndMessage(if (first.label.isBlank()) "Call" else "Call " + first.label.lowercase(), "Call ${view.name}",
                        { actions.callNumber(if (direct) first.id else "") }, { actions.messageNumber(if (direct) first.id else "") })
                }
            }
        }
    }
}

@Composable
private fun PastCall(call: CallBrief) {
    val paint = LocalPaint.current
    val missed = call.kind == CallKind.Missed
    val ink = if (missed) paint.no else paint.soft
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val answered = call.length != null && (call.kind == CallKind.Incoming || call.kind == CallKind.Outgoing)
        Icon(painterResource(call.kind.icon), if (answered) call.kind.label else null, Modifier.size(17.dp), tint = ink)
        Words(call.moment, 15, paint.text, FontWeight.Medium, Modifier.weight(1f, fill = false))
        if (answered && LocalDensity.current.fontScale < 1.3f) LengthBar(call.seconds)
        Words(if (answered) call.length.orEmpty() else call.kind.label, 15, ink, if (missed) FontWeight.SemiBold else FontWeight.Normal)
    }
}

// Settings

@Composable
private fun Settings(view: MainView, actions: MainActions) {
    val paint = LocalPaint.current
    val scroll = rememberScrollState()
    if (view.page.isEmpty()) {
        view.settings?.let { SettingsList(it, scroll, view.callGoingOn, actions) }
        return
    }
    ClockOn(!paint.dark)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 20.dp, end = 20.dp, top = LocalAbove.current + 4.dp, bottom = 24.dp + LocalBelow.current)) {
        Box(Modifier.offset(x = (-12).dp)) { RoundIcon(R.drawable.call_arrow_left, "Back", onClick = actions::back) }
        when (view.page) {
            "calls" -> view.look?.let { CallLookPage(it, actions::lookChanged) }
            "speed" -> view.speed?.let { SpeedDial(it, actions) }
            "screening" -> view.quiet?.let { QuietCallers(it, actions) }
            "privacy" -> view.access?.let { Access(it, actions) }
            "radicale" -> view.source?.let { Source(it, actions) }
        }
    }
    if (scroll.value > 0) Box(Modifier.fillMaxWidth().height(LocalAbove.current).background(paint.back.copy(alpha = .94f)))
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
private fun SettingsList(view: SettingsView, scroll: ScrollState, inCall: Boolean, actions: MainActions) {
    val paint = LocalPaint.current
    val above = LocalAbove.current
    val covered = scroll.value > with(LocalDensity.current) { 130.dp.toPx() }
    if (!inCall) ClockOn(covered && !paint.dark)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 24.dp + LocalBelow.current)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)).background(paint.panel)
            .padding(start = 20.dp, end = 20.dp, top = above + 4.dp, bottom = 18.dp)) {
            Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(R.drawable.call_arrow_left, "Back", Color.White, onClick = actions::back)
                Big("Settings", 28, Color.White, Modifier.padding(start = 4.dp), 1)
            }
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
        }
        Column(Modifier.padding(horizontal = 20.dp)) { SettingRows(view, actions) }
    }
    if (covered) Box(Modifier.fillMaxWidth().height(above).background(paint.back.copy(alpha = .94f)))
}

@Composable
private fun SettingRows(view: SettingsView, actions: MainActions) {
    val paint = LocalPaint.current
    if (view.declined && !view.phoneApp) {
        Words("Android did not make Dialer your phone app. If it showed a warning, open the app info and read what it says there.", 14, paint.soft,
            modifier = Modifier.padding(top = 10.dp), lines = 6)
        Quiet("Open app info", onClick = actions::appInfo)
    }
    Section("Calls")
    SettingRow(R.drawable.ui_grip, "Speed dial", view.speedDial, onClick = { actions.page("speed") })
    SettingRow(R.drawable.ui_voicemail, "Voicemail", "From your carrier", onClick = actions::voicemail)
    SettingRow(R.drawable.ui_bell_off, "Quiet callers", view.quiet, onClick = { actions.page("screening") })
    SwitchRow("Full-screen photos", "Fill the screen when someone calls", view.fullPhoto, icon = R.drawable.ui_user, change = actions::fullPhoto)
    SettingRow(R.drawable.call_phone_incoming, "When someone calls", "How it looks, and what a locked phone shows", line = false, onClick = { actions.page("calls") })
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
