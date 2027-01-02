package com.goreecloud.dialer

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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

/** The colors of the drawings approved on January 1, 2027. Every text pair keeps at least 4.5 to 1. */
internal class Paint(val dark: Boolean, val back: Color, val tonal: Color, val text: Color, val soft: Color, val line: Color,
    val brand: Color, val onBrand: Color, val chosen: Color, val onChosen: Color, val yes: Color, val no: Color,
    val panel: Color, val bar: Color)

internal val LightPaint = Paint(false, Color(0xFFEDF6F7), Color(0xFFD9E9EB), Color(0xFF0C2024), Color(0xFF4C6266), Color(0xFFD3E2E4),
    Color(0xFF00697A), Color.White, Color(0xFFCFEBEF), Color(0xFF064D58), Color(0xFF166B4B), Color(0xFFA3221A),
    Color(0xFF064D58), Color.White)
internal val DarkPaint = Paint(true, Color(0xFF0A1719), Color(0xFF1A2E32), Color(0xFFEAF4F5), Color(0xFF9DB3B7), Color(0xFF1F3236),
    Color(0xFF7FDDE8), Color(0xFF003A42), Color(0xFF153F49), Color(0xFFD7FAFF), Color(0xFF95E0BB), Color(0xFFFFB4A9),
    Color(0xFF12505C), Color(0xFF13262A))
internal val LocalPaint = staticCompositionLocalOf { LightPaint }

// On the teal panel and over photos the colors are the same in light and dark.
internal val CallGreen = AnswerGreen
internal val Night = Color(0xFF04141A)

/** The part of the screen that Android's own navigation covers. Lists scroll behind it, so nothing ends in a hard line. */
internal val LocalBelow = staticCompositionLocalOf { 0.dp }
/** The part that the clock and battery cover. Pictures at the top go behind it, words never do. */
internal val LocalAbove = staticCompositionLocalOf { 0.dp }
/** The bar at the bottom, with the space that Android's own navigation takes. */
private val barHeight: Dp
    @Composable get() = 66.dp + LocalBelow.current.coerceAtLeast(14.dp)

/** Tells Android whether the clock stands on something light. */
private val LocalClock = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
internal fun ClockOn(light: Boolean) {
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
    val setup = view.setup
    if (setup != null) {
        CompositionLocalProvider(LocalPaint provides paint, LocalAbove provides above, LocalBelow provides with(density) { ui.below.toDp() }) { SetupScreen(setup, actions, darkIcons) }
        return
    }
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
            if (main && !WindowInsets.isImeVisible) Bar(view.tab, actions, Modifier.align(Alignment.BottomCenter))
            if (view.tab == "keypad" && ui.tip in 1..2) Tip(ui.tip, view.keypad?.speed?.get(2)?.name?.substringBefore(' '), if (ui.tip == 1) ui.keyAt else ui.numberAt, actions)
        }
    }
}

@Composable
private fun ReturnToCall(above: Dp, actions: MainActions) {
    ClockOn(!LocalPaint.current.dark)
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = above + 6.dp, bottom = 6.dp).heightIn(min = 54.dp).clip(CircleShape)
        .background(CallGreen).clickable(role = Role.Button, onClick = actions::returnToCall).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.call_phone_fill), null, Modifier.size(22.dp), tint = Color.White)
        Words("Return to call", 16, Color.White, FontWeight.Bold)
    }
}

@Composable
private fun Bar(tab: String, actions: MainActions, modifier: Modifier) {
    val paint = LocalPaint.current
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.4f))) {
        Box(modifier.fillMaxWidth().height(barHeight).background(paint.bar, RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)), contentAlignment = Alignment.TopCenter) {
            Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp).widthIn(max = 520.dp).fillMaxWidth().height(60.dp).selectableGroup()) {
                for ((id, name, icon) in listOf(Triple("recents", "Calls", R.drawable.ui_clock), Triple("keypad", "Keypad", R.drawable.call_keypad),
                    Triple("contacts", "People", R.drawable.ui_user))) {
                    val chosen = id == tab
                    val ink = if (chosen) paint.brand else paint.soft
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp)).selectable(chosen, role = Role.Tab) { actions.tab(id) }.testTag("tab-$id"),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = ink)
                        Words(name, 13, ink, if (chosen) FontWeight.Bold else FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

// Small parts

@Composable
internal fun Words(text: String, size: Int, color: Color, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    lines: Int = 1, align: TextAlign? = null) = Words(AnnotatedString(text), size, color, weight, modifier, lines, align)

@Composable
internal fun Words(text: AnnotatedString, size: Int, color: Color, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    lines: Int = 1, align: TextAlign? = null) {
    Text(text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontWeight = weight, maxLines = lines,
        overflow = TextOverflow.Ellipsis, textAlign = align,
        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum", letterSpacing = 0.em))
}

@Composable
internal fun Big(text: String, size: Int, color: Color, modifier: Modifier = Modifier, lines: Int = 2, spoken: String? = null) {
    Text(text, modifier.semantics { heading(); if (spoken != null) contentDescription = spoken }, color = color, fontSize = size.sp, lineHeight = (size * 1.04f).sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.03).em, maxLines = lines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.displayLarge)
}

@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) = Big(text, 32, LocalPaint.current.text, modifier, 3)

@Composable
internal fun Section(text: String, top: Dp = 18.dp) {
    Words(text, 16, LocalPaint.current.text, FontWeight.Bold, Modifier.padding(top = top, bottom = 2.dp).semantics { heading() })
}

@Composable
internal fun Line() = HorizontalDivider(color = LocalPaint.current.line)

/** An icon to press. With [back] it stands on its own circle. */
@Composable
internal fun RoundIcon(@DrawableRes icon: Int, label: String, tint: Color = LocalPaint.current.text, back: Color = Color.Transparent, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(back).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(24.dp), tint = tint) }
}

@Composable
private fun SettingsIcon(actions: MainActions, tint: Color = LocalPaint.current.text, back: Color = Color.Transparent) =
    RoundIcon(R.drawable.ui_tune, "Settings", tint, back) { actions.page("") }

/** A tall photo has the face in its upper part. */
internal val FaceFirst = BiasAlignment(0f, -.64f)

@Composable
internal fun Avatar(initials: String?, tint: PersonTint, photo: ImageBitmap?, size: Dp) {
    val shape = CircleShape
    if (photo != null) Image(photo, null, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop, alignment = FaceFirst)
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
            addStyle(SpanStyle(color = brand, fontWeight = FontWeight.Bold), range.first, range.last + 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonRow(person: PersonLine, onOpen: () -> Unit, onMore: (() -> Unit)?) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(34.dp)).combinedClickable(role = Role.Button, onClick = onOpen,
        onLongClickLabel = if (onMore != null) "More" else null, onLongClick = onMore).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Avatar(person.initials, person.tint, person.photo, 50.dp)
        Column(Modifier.weight(1f)) {
            Words(marked(person.name, person.nameMark), 18, paint.text, FontWeight.SemiBold)
            if (person.detail.isNotBlank()) Words(marked(person.detail, person.detailMark), 15, paint.soft)
        }
    }
}

@Composable
private fun SearchField(text: String, hint: String, onText: (String) -> Unit, focus: Boolean = false, shown: String = hint, onClose: (() -> Unit)? = null) {
    val paint = LocalPaint.current
    val asked = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { asked.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 54.dp).background(paint.tonal, RoundedCornerShape(27.dp))
        .padding(start = 22.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(end = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Words(shown, 17, paint.soft, modifier = Modifier.clearAndSetSemantics {})
            BasicTextField(text, { onText(it.take(120)) }, Modifier.fillMaxWidth().focusRequester(asked).semantics { contentDescription = hint },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = paint.text, fontSize = 17.sp), singleLine = true,
                cursorBrush = SolidColor(paint.brand), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search))
        }
        if (text.isNotEmpty() || onClose != null) RoundIcon(R.drawable.ui_close, if (text.isNotEmpty()) "Clear search" else "Close search", paint.soft) {
            if (text.isNotEmpty()) onText("") else onClose?.invoke()
        }
    }
}

@Composable
internal fun Filled(text: String, soft: Boolean = false, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.heightIn(min = 56.dp).clip(CircleShape).background(if (soft) paint.chosen else paint.brand)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = if (soft) paint.onChosen else paint.onBrand)
        Words(text, 17, if (soft) paint.onChosen else paint.onBrand, FontWeight.Bold)
    }
}

@Composable
internal fun Quiet(text: String, color: Color = LocalPaint.current.brand, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    Row(Modifier.heightIn(min = 52.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color)
        Words(text, 17, color, FontWeight.Bold, lines = 2)
    }
}

@Composable
internal fun EmptyPage(title: String, text: String, art: @Composable () -> Unit, more: @Composable ColumnScope.() -> Unit = {}) {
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
internal fun AppIconArt(size: Dp = 156.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .235f)).background(Color(0xFF00697A)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.dialer_launcher_foreground), null, Modifier.requiredSize(size * 1.5f), contentScale = ContentScale.FillBounds)
    }
}

@Composable
internal fun IconArt(@DrawableRes icon: Int) {
    val paint = LocalPaint.current
    Box(Modifier.size(128.dp).background(paint.chosen, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(56.dp), tint = paint.onChosen)
    }
}

/** The two large buttons under a person: one to call, one to write. [ground] is what they stand on. */
@Composable
private fun CallAndMessage(call: String, spoken: String, ground: Color, onDark: Boolean, onCall: () -> Unit, onMessage: () -> Unit, green: Boolean = false) {
    // Side by side while the words fit, below each other with large text.
    val stacked = LocalDensity.current.fontScale >= 1.5f
    val first: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier.heightIn(min = 54.dp).clip(CircleShape).background(if (green) AnswerGreen else Color.White).clickable(role = Role.Button, onClick = onCall)
            .semantics { contentDescription = spoken }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            val ink = if (green) Color.White else if (onDark) lerp(ground, Color.Black, .2f) else Color(0xFF0C2024)
            Icon(painterResource(R.drawable.call_phone_fill), null, Modifier.size(22.dp), tint = ink)
            Words(call, 18, ink, FontWeight.Bold)
        }
    }
    val second: @Composable (Modifier) -> Unit = { modifier ->
        // On a photo the button needs a ground of its own.
        val ink = if (onDark) Color.White else LocalGroundInk.current
        Row(modifier.heightIn(min = 54.dp).clip(CircleShape).background(if (onDark) lerp(ground, Color.White, .16f).copy(alpha = .88f) else ink.copy(alpha = .15f))
            .clickable(role = Role.Button, onClick = onMessage).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally)) {
            Icon(painterResource(R.drawable.ui_message), null, Modifier.size(22.dp), tint = ink)
            Words("Message", 18, ink, FontWeight.Bold)
        }
    }
    if (stacked) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { first(Modifier.fillMaxWidth()); second(Modifier.fillMaxWidth()) }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { first(Modifier.weight(if (green) 1.35f else 1f)); second(Modifier.weight(1f)) }
}

/** The text color on the person's own color, for the button that stands on it. */
private val LocalGroundInk = staticCompositionLocalOf { Color.White }

/** Large areas in a person's color match the call screen: light by day, deep by night, and gray for nobody known. */
internal fun groundOf(tint: PersonTint, dark: Boolean): Color =
    if (tint == PersonTint.Unknown) Color(0xFF2B3436) else Color(if (dark) tint.dark else tint.light)
internal fun onGround(tint: PersonTint, dark: Boolean): Color =
    if (tint == PersonTint.Unknown || dark) Color(0xFFF4F4F4) else Color(tint.ink)
private fun lightGround(tint: PersonTint, dark: Boolean) = !dark && tint != PersonTint.Unknown

/** A person without a photo: the first letter, very large, in the person's color. Nobody known: the gray figure of the call screen. */
@Composable
internal fun LetterArt(initials: String?, tint: PersonTint, modifier: Modifier) {
    val dark = LocalPaint.current.dark
    BoxWithConstraints(modifier.background(groundOf(tint, dark)).clipToBounds(), contentAlignment = Alignment.CenterEnd) {
        val letter = onGround(tint, dark).copy(alpha = .12f)
        val height = minOf(maxHeight, maxWidth * 1.25f)
        if (initials.isNullOrBlank()) Canvas(Modifier.fillMaxSize()) {
            val middle = Offset(size.width * .74f, size.height * .4f)
            val head = minOf(size.height * .21f, size.width * .24f)
            val figure = if (tint == PersonTint.Unknown) Color(0xFF3A474A) else letter
            drawCircle(figure, head, middle)
            drawCircle(figure, head * 2.3f, Offset(middle.x, middle.y + head * 3.65f))
        }
        else Text(initials.take(1), Modifier.clearAndSetSemantics {}.wrapContentSize(unbounded = true).offset(x = if (maxWidth < 200.dp) 0.dp else 10.dp), color = letter, fontWeight = FontWeight.Bold,
            fontSize = with(LocalDensity.current) { (height * 1.15f).toSp() }, lineHeight = with(LocalDensity.current) { (height * 1.15f).toSp() },
            style = MaterialTheme.typography.displayLarge, maxLines = 1, softWrap = false)
    }
}

// Keypad

internal val PhoneKeys = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to "")

/** A digit with its letters, without a box around it. The same on the keypad and during a call. */
@Composable
internal fun KeyFace(digit: String, letters: String, height: Dp, ink: Color, soft: Color) {
    // Keys have a fixed height, so their text does not grow past it.
    val size = with(LocalDensity.current) { (height * .44f).coerceIn(20.dp, 38.dp).toSp() }
    val under = with(LocalDensity.current) { (height * .15f).coerceIn(9.dp, 13.dp).toSp() }
    Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(digit, color = ink, fontSize = size, lineHeight = size, fontWeight = FontWeight.Medium, maxLines = 1, style = MaterialTheme.typography.displayLarge.copy(letterSpacing = 0.em))
        // An empty line keeps every digit at the same height.
        Text(letters.ifEmpty { " " }, color = soft, fontSize = under, lineHeight = under * 1.25f, fontWeight = FontWeight.Bold, letterSpacing = .08.em, maxLines = 1, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Keypad(view: KeypadView, ui: MainUi, actions: MainActions) {
    val density = LocalDensity.current
    val above = LocalAbove.current
    ClockOn(!LocalPaint.current.dark)
    // The digits are already large. Without this limit very large text would push Call off a small screen.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.5f))) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = above, bottom = barHeight)) {
            val room = maxHeight
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) { Number(ui, false, actions); BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) { Suggestions(view, ui, actions, maxHeight) } }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Keys(view, ui, actions, ((room - 72.dp) / 4).coerceIn(34.dp, 88.dp))
                    Spacer(Modifier.weight(1f))
                    CallRow(view, ui, actions, 60.dp)
                }
            } else {
                // As drawn: the number and the people on top, the keys below them, and Call within reach of a thumb.
                val call = if (room < 560.dp) 62.dp else 74.dp
                val top = when { room >= 660.dp -> 206.dp; room >= 560.dp -> 164.dp; else -> 116.dp }
                val key = ((room - top - call - 30.dp) / 4).coerceIn(44.dp, 90.dp)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val typed = ui.draft.text.isNotEmpty() && top > 200.dp
                    Column(Modifier.fillMaxWidth().height(top)) {
                        Number(ui, typed, actions)
                        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) { Suggestions(view, ui, actions, maxHeight) }
                    }
                    Spacer(Modifier.weight(.5f))
                    Keys(view, ui, actions, key)
                    Spacer(Modifier.weight(.5f).heightIn(min = 6.dp))
                    CallRow(view, ui, actions, call)
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun Keys(view: KeypadView, ui: MainUi, actions: MainActions, height: Dp) {
    Column(Modifier.padding(horizontal = 26.dp).widthIn(max = 440.dp).fillMaxWidth()) {
        PhoneKeys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().height(height)) {
                row.forEach { (digit, letters) ->
                    val slot = digit.toInt10()?.takeIf { it in 2..9 }
                    Key(digit, letters, slot?.let { view.speed[it] }, height, Modifier.weight(1f).then(if (slot == 2) Modifier.onGloballyPositioned { ui.keyAt = it.boundsInRoot() } else Modifier), {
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
}

private fun String.toInt10(): Int? = singleOrNull()?.takeIf { it in '0'..'9' }?.let { it - '0' }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(digit: String, letters: String, held: PersonLine?, height: Dp, modifier: Modifier, onPress: () -> Unit, onHold: (() -> Unit)?) {
    val paint = LocalPaint.current
    val spoken = when {
        digit == "0" -> "Zero. Hold for plus"
        digit == "1" -> "1. Hold for voicemail"
        digit == "*" -> "Star"
        digit == "#" -> "Pound"
        held != null -> "$digit, $letters. Hold for ${held.name}"
        else -> "$digit, $letters"
    }
    Box(modifier.fillMaxHeight().padding(vertical = if (height > 80.dp) 4.dp else 1.dp).clip(RoundedCornerShape(height / 2)).combinedClickable(role = Role.Button, onClick = onPress,
        onLongClickLabel = when { digit == "0" -> "Plus"; digit == "1" -> "Voicemail"; held != null -> "Bring up ${held.name}"; else -> null }, onLongClick = onHold)
        .semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) { KeyFace(digit, letters, height, paint.text, paint.brand) }
}

/** What stands between the number and the keys: the favorites, or whoever fits what was typed. */
@Composable
private fun Suggestions(view: KeypadView, ui: MainUi, actions: MainActions, room: Dp) {
    val paint = LocalPaint.current
    val face = minOf(if (ui.draft.text.isEmpty()) room - 48.dp else room - 14.dp, if (ui.draft.text.isEmpty()) 80.dp else 60.dp)
    if (ui.draft.text.isNotEmpty()) {
        if (face < 34.dp) return
        when {
            view.matches.isEmpty() -> if (ui.draft.text.count(Char::isDigit) >= 3) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { NewPerson(face, actions) }
            view.matches.size == 1 -> Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Match(view.matches.single(), face, actions) }
            else -> LazyRow(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                items(view.matches.size) { Match(view.matches[it], face, actions) }
            }
        }
        return
    }
    if (view.favorites.isEmpty()) {
        if (room >= 76.dp) Words("People you mark as a favorite show up here. Open someone and press the star.", 16, paint.soft,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp), lines = 3)
        return
    }
    if (face < 34.dp) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Four fill the width. More of them can be pushed aside.
        val each = ((maxWidth - 32.dp) / view.favorites.size.coerceIn(4, if (maxWidth > 440.dp) 6 else 4)).coerceIn(72.dp, 124.dp)
        LazyRow(Modifier.fillMaxWidth().padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(view.favorites.size) { index ->
                val person = view.favorites[index]
                Column(Modifier.width(each).clip(RoundedCornerShape(30.dp)).clickable(role = Role.Button) { actions.callPerson(person.id) }.semantics { contentDescription = "Call ${person.name}" },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(person.initials, person.tint, person.photo, minOf(face, each - 6.dp))
                    Words(person.name.substringBefore(' '), 15, paint.text, FontWeight.SemiBold, Modifier.padding(top = 6.dp, bottom = 4.dp).clearAndSetSemantics {})
                }
            }
        }
    }
}

@Composable
private fun Match(person: PersonLine, face: Dp, actions: MainActions) {
    val paint = LocalPaint.current
    Row(Modifier.clip(CircleShape).clickable(role = Role.Button) { actions.useMatch(person.id) }.padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Avatar(person.initials, person.tint, person.photo, face)
        Column {
            Words(marked(person.name, person.nameMark), if (face < 50.dp) 17 else 20, paint.text, FontWeight.SemiBold)
            if (person.detail.isNotBlank()) Words(marked(person.detail, person.detailMark), 16, paint.soft)
        }
    }
}

@Composable
private fun NewPerson(face: Dp, actions: MainActions) {
    val paint = LocalPaint.current
    Row(Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = actions::saveTyped).semantics(mergeDescendants = true) {}.padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(face).background(paint.tonal, CircleShape), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.call_user_plus), null, Modifier.size(face * .44f), tint = paint.brand) }
        Words("Save as a new contact", 17, paint.text, FontWeight.SemiBold)
    }
}

/**
 * The number stays a real text field: paste, a cursor and a connected keyboard work. Only the on-screen keyboard is held back.
 * With [lower] it stands in the middle under the settings button, as drawn. It is the same field in both places, so the cursor stays.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Number(ui: MainUi, lower: Boolean, actions: MainActions) {
    val paint = LocalPaint.current
    val typed = ui.draft.text
    Box(Modifier.fillMaxWidth().height(if (lower) 112.dp else 58.dp)) {
        BoxWithConstraints(Modifier.align(if (lower) Alignment.BottomCenter else Alignment.TopStart).padding(start = if (lower) 20.dp else 24.dp, end = if (lower) 20.dp else 70.dp, top = if (lower) 0.dp else 4.dp).fillMaxWidth().height(54.dp)
            .onGloballyPositioned { ui.numberAt = it.boundsInRoot().inflate(6f) }, contentAlignment = if (lower) Alignment.Center else Alignment.CenterStart) {
            val scale = LocalDensity.current.fontScale
            val size = (maxWidth.value / scale / (typed.length.coerceAtLeast(1) * .6f)).coerceIn(18f, 48f / scale.coerceAtLeast(1f))
            if (typed.isEmpty()) Text("Name or number", color = paint.soft, fontSize = (30 / scale.coerceAtLeast(1f)).sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.03).em, maxLines = 1, style = MaterialTheme.typography.displayLarge)
            InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) {
                BasicTextField(ui.draft, { next -> ui.draft = next.copy(text = next.text.replace("\n", "").take(120)); actions.typed() },
                    Modifier.fillMaxWidth().semantics { contentDescription = "Phone number" }, singleLine = true, cursorBrush = SolidColor(paint.brand),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { actions.call() }),
                    textStyle = MaterialTheme.typography.displayLarge.copy(color = paint.text, fontSize = size.sp, lineHeight = (size * 1.12f).sp, textAlign = if (lower) TextAlign.Center else TextAlign.Start,
                        fontWeight = FontWeight.Medium, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum"))
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 4.dp)) { SettingsIcon(actions) }
    }
}

@Composable
private fun Beside(@DrawableRes icon: Int, text: String, spoken: String, onClick: () -> Unit) {
    val paint = LocalPaint.current
    val density = LocalDensity.current
    Column(Modifier.width(74.dp).heightIn(min = 60.dp).clip(RoundedCornerShape(26.dp)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = paint.soft)
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) { Words(text, 13, paint.soft, FontWeight.SemiBold, Modifier.clearAndSetSemantics {}) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallRow(view: KeypadView, ui: MainUi, actions: MainActions, height: Dp) {
    val paint = LocalPaint.current
    val empty = ui.draft.text.isEmpty()
    val person = view.direct.takeIf { !empty }
    Row(Modifier.padding(horizontal = 14.dp).widthIn(max = 460.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Beside(R.drawable.ui_voicemail, "Voicemail", "Voicemail", actions::voicemail)
        // Names the person it will call. Nobody has to read a number to know who that is.
        Row(Modifier.weight(1f).widthIn(max = 236.dp).height(height).clip(CircleShape).background(AnswerGreen).combinedClickable(role = Role.Button,
            onClick = { if (person != null) actions.callPerson(person.id) else actions.call() }, onLongClickLabel = if (empty) null else "Choose a SIM", onLongClick = if (empty) null else actions::chooseSim)
            .semantics { contentDescription = if (person != null) "Call ${person.name}" else "Place phone call" }.padding(start = if (person != null) 7.dp else 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, if (person != null) Alignment.Start else Alignment.CenterHorizontally)) {
            if (person != null) Avatar(person.initials, person.tint, person.photo, height - 14.dp)
            else Icon(painterResource(R.drawable.call_phone_fill), null, Modifier.size(27.dp), tint = Color.White)
            Words(if (person != null) "Call ${person.name.substringBefore(' ')}" else "Call", 21, Color.White, FontWeight.Bold, Modifier.clearAndSetSemantics {})
        }
        if (empty) Beside(R.drawable.ui_card_sim, "SIM", "Call using SIM", actions::chooseSim)
        else Box(Modifier.width(74.dp).height(60.dp).clip(RoundedCornerShape(26.dp)).combinedClickable(role = Role.Button,
            onClick = { ui.erase(); actions.typed() }, onLongClickLabel = "Clear number",
            onLongClick = { ui.draft = androidx.compose.ui.text.input.TextFieldValue(""); actions.typed() })
            .semantics { contentDescription = "Delete last digit" }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ui_delete), null, Modifier.size(27.dp), tint = paint.soft)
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
    val covered by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 700 } }
    if (!inCall) ClockOn(if (missed != null && !covered) missed.photo == null && lightGround(missed.call.tint, paint.dark) else !paint.dark)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = barHeight + 16.dp)) {
            if (missed != null) item(key = "missed") { MissedHeader(missed, actions) }
            else item(key = "title") {
                Title("Calls") {
                    if (view.allowed && view.any) RoundIcon(R.drawable.ui_search, if (view.searching) "Close search" else "Search calls") { actions.searchCalls(!view.searching) }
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
                    if (view.loading) Words("Loading…", 16, paint.soft, modifier = Modifier.padding(24.dp))
                    else EmptyPage("Quiet in here", "Calls you make and get show up here.", { SleepingPhone(Modifier.size(156.dp).clearAndSetSemantics {}) }) {
                        Filled("Open keypad", soft = true, icon = R.drawable.call_keypad) { actions.tab("keypad") }
                    }
                }
                return@LazyColumn
            }
            // Searching also offers the kinds of calls. Without it the list stands alone, as drawn.
            if (view.searching || view.filter != "All") item {
                if (view.searching) Box(Modifier.padding(horizontal = 20.dp)) { SearchField(view.term, "Search calls", actions::callTerm, focus = view.term.isEmpty()) { actions.searchCalls(false) } }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf("All", "Missed", "Incoming", "Outgoing", "Declined", "Blocked").forEach { name ->
                        val chosen = name == view.filter
                        Box(Modifier.heightIn(min = 48.dp).widthIn(min = 62.dp).clip(CircleShape).background(if (chosen) paint.panel else Color.Transparent)
                            .selectable(chosen, role = Role.RadioButton) { actions.filter(name) }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Words(name, 15, if (chosen) Color.White else paint.soft, FontWeight.SemiBold)
                        }
                    }
                }
            }
            if (view.days.isEmpty()) item {
                EmptyPage("Nothing here", if (view.term.isNotBlank()) "No call fits this search." else "No ${view.filter.lowercase()} calls.",
                    { IconArt(R.drawable.ui_search) }) { Filled("Show all calls", soft = true) { actions.callTerm(""); actions.filter("All") } }
            }
            view.days.forEach { day ->
                item { Box(Modifier.padding(horizontal = 24.dp)) { Section(day.title, 16.dp) } }
                items(day.calls.size) { index ->
                    val call = day.calls[index]
                    Column(Modifier.padding(start = 24.dp, end = 18.dp)) { CallRowLine(call, open == call.id, { open = if (open == call.id) null else call.id }, actions) }
                }
            }
            if (view.days.isNotEmpty() && !view.searching) item { Box(Modifier.padding(start = 20.dp, top = 6.dp)) { Quiet("How many calls", icon = R.drawable.ui_clock, onClick = actions::callCounts) } }
        }
        if (missed == null || covered) UnderClock(Modifier.align(Alignment.TopCenter), list.canScrollBackward)
    }
}

/** The name of a page, with what can be done there at its right. */
@Composable
private fun Title(text: String, buttons: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = LocalAbove.current + 4.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Big(text, 32, LocalPaint.current.text, Modifier.weight(1f), 1)
        buttons()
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
    val glass = if (photo != null) ground.copy(alpha = .6f) else ink.copy(alpha = .14f)
    Box(Modifier.fillMaxWidth().heightIn(min = above + 326.dp).clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)).background(ground).testTag("missed-header")) {
        if (photo != null) {
            Box(Modifier.matchParentSize()) {
                Image(photo, null, Modifier.align(Alignment.CenterEnd).fillMaxWidth(.6f).fillMaxHeight(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.5f))
            }
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to ground, .4f to ground, .62f to ground.copy(alpha = 0f))))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(.62f to ground.copy(alpha = 0f), 1f to ground.copy(alpha = .92f))))
        } else LetterArt(call.initials, call.tint, Modifier.matchParentSize())
        CompositionLocalProvider(LocalGroundInk provides ink) { Column(Modifier.fillMaxWidth().heightIn(min = above + 326.dp).padding(top = above + 4.dp, bottom = 20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp).heightIn(min = 52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Big("Calls", 32, ink, Modifier.weight(1f), 1)
                RoundIcon(R.drawable.ui_search, "Search calls", ink, glass) { actions.searchCalls(true) }
                SettingsIcon(actions, ink, glass)
            }
            Column(Modifier.padding(top = 12.dp)) {
                // Leave the face free: the name keeps to the left part, where the ground is solid. Large text wraps instead of covering it.
                Column(Modifier.padding(start = 24.dp, end = 16.dp).fillMaxWidth(if (photo != null) .52f else 1f)) {
                    Big(if (photo != null) missed.title.replaceFirst(" called", "\ncalled") else missed.title, if (scale >= 1.3f || missed.title.length > 24) 27 else if (photo != null) 32 else 36, ink, lines = 4, spoken = missed.title)
                    Words(missed.detail, 16, ink, FontWeight.Medium, Modifier.padding(top = 8.dp), lines = 3)
                }
                Spacer(Modifier.height(if (photo != null) 42.dp else 24.dp))
                Box(Modifier.padding(horizontal = 20.dp)) { CallAndMessage("Call back", "Call ${call.title} back", ground, photo != null, { actions.callBack(call.id) }, { actions.message(call.id) }) }
            }
        } }
    }
}

/** "Called you, 12 min" says who called whom without a symbol to learn. */
internal fun told(kind: CallKind, length: String?): String = when (kind) {
    CallKind.Incoming -> "Called you"
    CallKind.Outgoing -> "You called"
    else -> kind.label
} + if (length != null && (kind == CallKind.Incoming || kind == CallKind.Outgoing)) ", $length" else ""

@Composable
private fun CallRowLine(call: CallLine, open: Boolean, onOpen: () -> Unit, actions: MainActions) {
    val paint = LocalPaint.current
    val missed = call.kind == CallKind.Missed
    val name = if (missed) paint.no else paint.text
    // With large text the time gets its own line, so the name keeps the whole width.
    val large = LocalDensity.current.fontScale >= 1.3f
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(30.dp)).clickable(role = Role.Button, onClickLabel = if (open) "Close" else "More", onClick = onOpen)
            .semantics { stateDescription = if (open) "Open" else "Closed" }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(call.initials, call.tint, call.photo, 52.dp)
            Column(Modifier.weight(1f)) {
                Row {
                    Words(call.title, 18, name, FontWeight.SemiBold, Modifier.weight(1f, fill = false))
                    if (call.count > 1) Words(" (${call.count})", 18, if (missed) paint.no else paint.soft, FontWeight.Medium)
                }
                Words(told(call.kind, call.length), 15, paint.soft)
                if (large) Words(call.time, 15, paint.soft)
            }
            if (!large) Words(call.time, 15, paint.soft)
        }
        if (call.callable) RoundIcon(R.drawable.call_phone, "Call ${call.title}", paint.brand, paint.tonal) { actions.callBack(call.id) }
        else Spacer(Modifier.size(48.dp))
    }
    if (open && call.callable) Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Small(R.drawable.ui_message, "Message") { actions.message(call.id) }
        Small(R.drawable.ui_clock, "All calls") { actions.allCalls(call.id) }
        Small(R.drawable.ui_user, if (call.known) "Person" else "Add") { actions.caller(call.id) }
    }
}

@Composable
private fun RowScope.Small(@DrawableRes icon: Int, text: String, onClick: () -> Unit) {
    val paint = LocalPaint.current
    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(paint.chosen).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        if (LocalDensity.current.fontScale < 1.3f) Icon(painterResource(icon), null, Modifier.size(18.dp), tint = paint.onChosen)
        Words(text, 15, paint.onChosen, FontWeight.Bold)
    }
}

// People

/** Favorites as large pictures, one beside the other. */
@Composable
private fun Portraits(people: List<PersonLine>, actions: MainActions) {
    val dark = LocalPaint.current.dark
    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(people.size) { index ->
            val person = people[index]
            Box(Modifier.width(138.dp).height(206.dp).clip(RoundedCornerShape(36.dp)).background(groundOf(person.tint, dark)).clickable(role = Role.Button) { actions.callPerson(person.id) }
                .semantics { contentDescription = "Call ${person.name}" }) {
                if (person.photo != null) {
                    Image(person.photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.4f))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.46f).background(Brush.verticalGradient(
                        0f to Color.Transparent, .55f to Night.copy(alpha = .62f), 1f to Night.copy(alpha = .86f))))
                } else LetterArt(person.initials, person.tint, Modifier.fillMaxSize())
                Words(person.name.substringBefore(' '), 19, if (person.photo != null) Color.White else onGround(person.tint, dark), FontWeight.Bold,
                    Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp, vertical = 14.dp).clearAndSetSemantics {})
            }
        }
    }
}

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
    // Who is shown, where more than one source is connected. On top only while it leaves somebody out.
    val source = !picking && (view.allowed || view.connected)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = if (picking) 24.dp + LocalBelow.current else barHeight + 16.dp)) {
            item {
                if (picking) Column(Modifier.padding(start = 20.dp, end = 20.dp, top = above + 4.dp)) {
                    Box(Modifier.offset(x = (-12).dp)) { RoundIcon(R.drawable.ui_chevron_left, "Back", onClick = actions::back) }
                    Heading("Choose someone for ${view.pickingFor}", Modifier.padding(start = 4.dp, top = 6.dp))
                    Quiet("Type a number", icon = R.drawable.call_keypad, onClick = actions::typeNumberForSpeedDial)
                } else Title("People") {
                    RoundIcon(R.drawable.call_user_plus, "New contact", onClick = actions::newPerson)
                    SettingsIcon(actions)
                }
            }
            item { if (!nobody) Box(Modifier.padding(horizontal = 20.dp)) { SearchField(view.term, "Search names and numbers", actions::peopleTerm, shown = "Search ${people(view.people.size)}") } }
            if (strip) item { Box(Modifier.padding(top = 20.dp, bottom = 4.dp)) { Portraits(view.favorites, actions) } }
            item { if (source && view.source != "Everyone" && view.connected) SourceRow(view, actions) }
            if (nobody) item {
                when {
                    view.loading -> Words("Loading…", 16, paint.soft, modifier = Modifier.padding(24.dp))
                    view.failed -> EmptyPage("Your people did not open", "Android could not read the contacts. Nothing was changed.", { IconArt(R.drawable.ui_user) }) {
                        Filled("Try again", onClick = actions::retry)
                    }
                    !view.allowed && !view.connected -> EmptyPage("See your people here", "Dialer needs your OK to read the contacts. They stay on this phone.", { IconArt(R.drawable.ui_user) }) {
                        Filled("Allow contacts") { actions.allow("contacts") }
                        Quiet("Connect your family book") { actions.connectSource() }
                    }
                    else -> EmptyPage("No people yet", "People you save show up here.", { IconArt(R.drawable.ui_user) }) {
                        Filled("New contact", soft = true, icon = R.drawable.call_user_plus, onClick = actions::newPerson)
                    }
                }
            } else if (view.people.isEmpty()) item {
                EmptyPage("Nobody found", "Try another name or number.", { IconArt(R.drawable.ui_search) })
            }
            items(view.people.size) { at ->
                val person = view.people[at]
                Column(Modifier.padding(start = 24.dp, end = if (index) 30.dp else 20.dp)) {
                    starts[at]?.let { Words(it, 16, paint.brand, FontWeight.Bold, Modifier.padding(top = 14.dp, bottom = 2.dp).semantics { heading() }) }
                    PersonRow(person, { actions.openPerson(person.id) }, if (picking) null else ({ actions.morePerson(person.id) }))
                }
            }
            if (!nobody && source && (view.source == "Everyone" || !view.connected)) item { SourceRow(view, actions) }
            if (!nobody && !view.allowed && !picking) item { Box(Modifier.padding(horizontal = 20.dp)) { Quiet("Also show people saved on this phone") { actions.allow("contacts") } } }
        }
        UnderClock(Modifier.align(Alignment.TopCenter), list.canScrollBackward)
        val from = held ?: names
        if (index && from != null) Letters(letters.map { it.first },
            Modifier.align(Alignment.TopEnd).padding(top = from, bottom = if (picking) LocalBelow.current else barHeight),
            { on -> held = if (on) from else null }) { at ->
            scope.launch { list.scrollToItem(before + letters[at].second, -with(density) { above.roundToPx() }) }
        }
    }
}

@Composable
private fun SourceRow(view: PeopleView, actions: MainActions) {
    val paint = LocalPaint.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClickLabel = "Choose whose people to show", onClick = actions::chooseSource)
            .heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Words(view.source, 16, paint.text, FontWeight.Bold, Modifier.weight(1f, fill = false))
                Icon(painterResource(R.drawable.ui_chevron_down), null, Modifier.size(17.dp), tint = paint.soft)
            }
            if (view.updated != null) Words(view.updated, 14, paint.soft)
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
            val height = (maxHeight * .57f).coerceIn(300.dp, 540.dp) + if (density.fontScale >= 1.5f) 90.dp else 0.dp
            val covered by remember(height) { derivedStateOf { scroll.value > with(density) { (height - above).toPx() } } }
            if (!inCall) ClockOn(if (covered) !paint.dark else view.photo == null && lightGround(view.tint, paint.dark))
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 28.dp + LocalBelow.current)) {
                PersonHeader(view, height, actions)
                Column(Modifier.padding(start = 24.dp, end = 20.dp, top = 8.dp)) {
                    view.numbers.forEach { number ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Words(number.number, 19, paint.text, FontWeight.SemiBold)
                                if (number.label.isNotBlank()) Words(number.label, 15, paint.soft)
                            }
                            RoundIcon(R.drawable.ui_message, "Message ${number.number}", paint.brand) { actions.messageNumber(number.id) }
                            RoundIcon(R.drawable.call_phone, "Call ${number.number}", paint.brand, paint.tonal) { actions.callNumber(number.id) }
                        }
                    }
                    if (view.numbers.isEmpty()) Words("No phone number", 17, paint.soft, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                    if (view.calls?.isNotEmpty() == true) {
                        Section("Your calls", 14.dp)
                        view.calls.forEach { PastCall(it) }
                        Box(Modifier.offset(x = (-4).dp)) { Quiet("All calls with ${view.name.substringBefore(' ')}", onClick = actions::allCallsOfPerson) }
                    }
                    if (view.facts.isNotEmpty()) {
                        Section("More", 14.dp)
                        view.facts.forEach { (what, value) ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {}) {
                                Words(value, 17, paint.text, FontWeight.Medium, lines = 6)
                                Words(what, 15, paint.soft)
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
    val ground = if (photo != null) Color(view.ground) else groundOf(view.tint, dark)
    val ink = if (photo != null) Color.White else onGround(view.tint, dark)
    val glass = if (photo != null) ground.copy(alpha = .56f) else ink.copy(alpha = .14f)
    Box(Modifier.fillMaxWidth().heightIn(min = height).clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)).background(ground)) {
        if (photo != null) {
            Image(photo, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.6f))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(.52f to ground.copy(alpha = 0f), .76f to ground.copy(alpha = .78f), 1f to ground)))
        } else LetterArt(view.initials, view.tint, Modifier.matchParentSize())
        CompositionLocalProvider(LocalGroundInk provides ink) { Column(Modifier.fillMaxWidth().heightIn(min = height).padding(start = 14.dp, end = 14.dp, top = above + 4.dp, bottom = 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIcon(R.drawable.ui_chevron_left, "Back", ink, glass, actions::back)
                Spacer(Modifier.weight(1f))
                if (view.canStar) RoundIcon(if (view.favorite) R.drawable.ui_star_fill else R.drawable.ui_star, if (view.favorite) "Remove from favorites" else "Add to favorites", ink, glass, actions::star)
                if (view.hasMore) RoundIcon(R.drawable.ui_more, "More", ink, glass, actions::personMenu)
            }
            Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 24.dp)) {
                Big(view.name, when { view.name.length > 24 -> 32; view.name.length > 14 -> 38; else -> 46 }, ink, Modifier.padding(start = 5.dp), lines = 3)
                if (view.numbers.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    // With a label the button says which number it uses. Without one, several numbers are offered first.
                    val first = view.numbers.first()
                    val direct = first.label.isNotBlank() || view.numbers.size == 1
                    val call = if (first.label.isBlank() || view.numbers.size == 1) "Call" else "Call " + first.label.lowercase()
                    CallAndMessage(call, "Call ${view.name}", ground, photo != null, { actions.callNumber(if (direct) first.id else "") }, { actions.messageNumber(if (direct) first.id else "") }, green = true)
                }
            }
        } }
    }
}

@Composable
private fun PastCall(call: CallBrief) {
    val paint = LocalPaint.current
    val what: @Composable (Modifier) -> Unit = { Words(told(call.kind, call.length), 17, paint.text, FontWeight.Medium, it) }
    if (LocalDensity.current.fontScale >= 1.3f) Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) { what(Modifier); Words(call.moment, 16, paint.soft) }
    else Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        what(Modifier.weight(1f)); Words(call.moment, 16, paint.soft)
    }
}
