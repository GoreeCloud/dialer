package com.goreecloud.dialer

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal enum class CallPhase { Ringing, Calling, Active, Held, Ending }
internal enum class SoundKind { Phone, Speaker, Wired, Bluetooth, Other }
internal data class SoundChoice(val id: String, val title: String, val detail: String, val kind: SoundKind, val selected: Boolean)
internal data class HeldRow(val name: String, val tint: PersonTint, val initials: String?, val canMerge: Boolean, val canSwap: Boolean, val photo: ImageBitmap? = null)

/** Everything the call screen shows. It holds no Telecom object, so a test can draw every state. */
internal data class CallView(
    val phase: CallPhase,
    val name: String,
    val line: String = "",
    val tint: PersonTint = PersonTint.Unknown,
    val initials: String? = null,
    val photo: ImageBitmap? = null,
    val fullPhoto: Boolean = true,
    val locked: Boolean = false,
    val hidden: Boolean = false,
    val connectedAt: Long = 0L,
    val muted: Boolean = false,
    val sound: List<SoundChoice> = emptyList(),
    val canHold: Boolean = false,
    val canAdd: Boolean = false,
    val canType: Boolean = false,
    val held: HeldRow? = null
)

internal interface CallActions {
    fun answer()
    fun decline()
    fun end()
    fun mute()
    fun hold()
    fun addCall()
    fun merge()
    fun swap()
    fun sound(id: String)
    fun tone(digit: Char)
}

/** What is open on the call screen. Survives redraws of the same call and nothing else. */
internal class CallUi {
    var view by mutableStateOf<CallView?>(null)
    var keypad by mutableStateOf(false)
    var typed by mutableStateOf("")
    var soundOpen by mutableStateOf(false)
    fun closeAll() { keypad = false; typed = ""; soundOpen = false }
}

private class CallInk(val back: Color, val text: Color, val soft: Color, val disc: Color, val inverse: Color,
    val no: Color, val onNo: Color, val yes: Color, val onYes: Color)

// Answer and Decline look the same over a photo, over a color, in light and in dark.
private val AnswerGreen = Color(0xFF147A48)
private val DeclineRed = Color(0xFFC62D24)
private val Graphite = Color(0xFF2B3436)

private fun ink(tint: PersonTint, dark: Boolean, photo: Boolean, teal: Boolean): CallInk = when {
    // Nobody is named yet, or the call is still on its way: the color of Dialer itself.
    teal -> CallInk(Color(0xFF00697A), Color.White, Color(0xFFD6F1F4), Color(0xFF064D58).copy(alpha = .62f), Color(0xFF0C2024), DeclineRed, Color.White, AnswerGreen, Color.White)
    photo -> CallInk(Color(0xFF0B0B0B), Color.White, Color.White, Color.White.copy(alpha = .17f), Color(0xFF0C2024), DeclineRed, Color.White, AnswerGreen, Color.White)
    // Nobody the phone knows is gray, by day and by night.
    tint == PersonTint.Unknown -> CallInk(Graphite, Color.White, Color(0xFFDDE5E6), Color.White.copy(alpha = .14f), Color(0xFF0C2024), DeclineRed, Color.White, AnswerGreen, Color.White)
    dark -> CallInk(Color(tint.dark), Color(0xFFF4F4F4), Color(0xFFF7F7F7), Color.White.copy(alpha = .14f), Color(0xFF121212), DeclineRed, Color.White, AnswerGreen, Color.White)
    else -> CallInk(Color(tint.light), Color(tint.ink), Color(tint.ink), Color.White.copy(alpha = .58f), Color.White, DeclineRed, Color.White, AnswerGreen, Color.White)
}

@Composable
internal fun CallScreen(ui: CallUi, actions: CallActions, darkIcons: (Boolean) -> Unit = {}) {
    val view = ui.view ?: return
    val system = LocalDensity.current
    // Very large text would push Answer and End off a small screen. Buttons here are already large.
    CompositionLocalProvider(LocalDensity provides Density(system.density, system.fontScale.coerceAtMost(1.5f))) {
        val dark = isSystemInDarkTheme()
        val photo = view.photo.takeIf { view.fullPhoto && !ui.keypad }
        val connecting = view.phase == CallPhase.Calling && photo == null && !ui.keypad
        val teal = view.hidden || connecting
        val ink = ink(view.tint, dark, photo != null, teal)
        // The clock and battery stay readable: white over a photo, dark on a light color.
        val light = photo == null && !dark && view.tint != PersonTint.Unknown && !teal
        LaunchedEffect(light) { darkIcons(light) }
        BoxWithConstraints(Modifier.fillMaxSize().background(ink.back).testTag("call-screen")) {
            val low = maxHeight < 700.dp
            val wide = maxWidth > maxHeight
            if (photo != null) FullPhoto(photo) else if (!ui.keypad && !teal) Backdrop(view, ink)
            // A call that rings keeps Answer and Decline in reach, so the list of sounds never covers them.
            val choosing = ui.soundOpen && view.sound.isNotEmpty() && view.phase != CallPhase.Ringing
            // Behind the list only the photo stays: no name cut in half, and nothing that a screen reader could land on.
            Box(Modifier.fillMaxSize().then(if (choosing) Modifier.clearAndSetSemantics {} else Modifier)) {
                when {
                    view.phase == CallPhase.Ringing && photo != null -> RingingOverPhoto(view, ink, low, actions)
                    view.phase == CallPhase.Ringing -> RingingOnColor(view, ink, low, wide, actions)
                    ui.keypad -> InCallKeypad(ui, view, ink, actions)
                    photo != null -> if (!choosing) CallOverPhoto(ui, view, ink, low, wide, actions)
                    else -> CallOnColor(ui, view, ink, low, wide, actions)
                }
            }
            if (choosing) SoundSheet(ui, view, dark, actions)
        }
    }
}

@Composable
private fun FullPhoto(photo: ImageBitmap) {
    Canvas(Modifier.fillMaxSize()) {
        val place = PhotoFit.place(photo.width, photo.height, size.width, size.height)
        drawImage(photo, dstOffset = IntOffset(place.left.roundToInt(), 0),
            dstSize = IntSize(place.width.roundToInt(), place.height.roundToInt()), filterQuality = FilterQuality.High)
        if (place.height < size.height - 1f) {
            // The photo ends above the bottom: let it sink into the dark instead of showing an edge.
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xFF0B0B0B),
                startY = place.height * .62f, endY = place.height))
        }
    }
}

/** Without a photo: the first letter, very large, in the person's color. Nobody known: a figure in gray. */
@Composable
private fun Backdrop(view: CallView, ink: CallInk) {
    val letter = view.initials?.take(1).orEmpty()
    val figure = Color(0xFF354043)
    val measurer = rememberTextMeasurer(1)
    val style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight * .66f
        val shown = if (letter.isEmpty()) null else remember(letter, height, density.fontScale, style) {
            measurer.measure(letter, style.copy(fontSize = with(density) { height.toSp() }, lineHeight = with(density) { height.toSp() }), softWrap = false, maxLines = 1)
        }
        Canvas(Modifier.fillMaxSize()) {
            if (shown != null) drawText(shown, ink.text.copy(alpha = .11f), Offset(size.width * .3f, size.height * .3f - shown.size.height / 2f))
            else if (view.tint == PersonTint.Unknown) {
                val unit = minOf(size.width / 390f, size.height / 844f)
                val middle = Offset(size.width / 2, size.height * .263f)
                drawCircle(figure, 104f * unit, middle)
                val shoulders = 255f * unit
                drawCircle(figure, shoulders, Offset(middle.x, middle.y + 144f * unit + shoulders))
                drawRect(figure, Offset(middle.x - shoulders, middle.y + 144f * unit + shoulders), Size(shoulders * 2, size.height))
            }
        }
    }
}

/** Text over a photo stands on at least 62 percent black, so white keeps more than 5 to 1 on pure white. */
private fun Modifier.photoShade(lead: Dp): Modifier = drawBehind {
    val start = (lead.toPx() / size.height).coerceIn(.02f, .6f)
    drawRect(Brush.verticalGradient(0f to Color.Transparent, start to Color.Black.copy(alpha = .62f),
        (start + 1f) / 2f to Color.Black.copy(alpha = .76f), 1f to Color.Black.copy(alpha = .84f)))
}

/** For panels that end at the bottom edge: the space behind the status bar is not theirs. */
@Composable
private fun Modifier.lowerInsets(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))

@Composable
private fun Label(text: String, size: Int, color: Color, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    align: TextAlign? = null, lines: Int = 2) {
    Text(text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontWeight = weight, textAlign = align,
        maxLines = lines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
}

/** The largest size at which no word breaks and the name fits. */
@Composable
private fun FittedName(name: String, largest: Int, color: Color, stacked: Boolean, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val base = MaterialTheme.typography.displayLarge
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val room = constraints.maxWidth
        fun style(size: Int): TextStyle = base.copy(color = color, fontSize = size.sp, lineHeight = (size * 1.03f).sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em)
        val shown = if (stacked) CallPresentation.stacked(name) else name.trim()
        val density = LocalDensity.current
        val size = remember(shown, largest, room, density.fontScale, base) {
            (largest downTo 26 step 4).firstOrNull { candidate ->
                val lines = shown.split('\n')
                lines.size <= 2 && lines.all { line -> measurer.measure(line, style(candidate), maxLines = 1).size.width <= room } ||
                    shown.split(Regex("\\s+")).all { measurer.measure(it, style(candidate), maxLines = 1).size.width <= room } &&
                    measurer.measure(shown.replace('\n', ' '), style(candidate),
                        constraints = androidx.compose.ui.unit.Constraints(maxWidth = room)).lineCount <= 2
            } ?: 26
        }
        val fits = shown.split('\n').all { measurer.measure(it, style(size), maxLines = 1).size.width <= room }
        Text(if (fits) shown else shown.replace('\n', ' '), style = style(size), maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading(); contentDescription = name })
    }
}

@Composable
private fun StateLine(view: CallView, color: Color) {
    val text = when (view.phase) {
        CallPhase.Ringing -> when {
            view.hidden -> "Phone locked"
            view.locked -> "Incoming call, phone locked"
            else -> "Incoming call"
        }
        CallPhase.Calling -> "Calling…"
        CallPhase.Ending -> "Ending…"
        CallPhase.Held -> "On hold"
        CallPhase.Active -> "Connected"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val icon = when {
            view.locked && view.phase == CallPhase.Ringing -> R.drawable.call_lock
            view.phase == CallPhase.Ringing -> R.drawable.call_phone_incoming
            view.phase == CallPhase.Held -> R.drawable.call_pause
            else -> R.drawable.call_phone
        }
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color)
        Label(text, 17, color, FontWeight.SemiBold)
    }
}

@Composable
private fun Elapsed(connectedAt: Long, size: Int, color: Color) {
    var now by remember(connectedAt) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connectedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L - (now - connectedAt).mod(1000L))
        }
    }
    val elapsed = CallPresentation.elapsedMillis(now, connectedAt) ?: return
    Label(CallPresentation.clock(elapsed), size, color, FontWeight.SemiBold, lines = 1)
}

/** Two halves of one bar: large enough to hit without looking. */
@Composable
private fun AnswerRow(ink: CallInk, low: Boolean, actions: CallActions) {
    val round = if (low) 28.dp else 36.dp
    Row(Modifier.fillMaxWidth().widthIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BarHalf(R.drawable.call_phone_down, "Decline", ink.no, ink.onNo, low, RoundedCornerShape(round, 10.dp, 10.dp, round), Modifier.weight(1f), actions::decline)
        BarHalf(R.drawable.call_phone_fill, "Answer", ink.yes, ink.onYes, low, RoundedCornerShape(10.dp, round, round, 10.dp), Modifier.weight(1f), actions::answer)
    }
}

@Composable
private fun BarHalf(@DrawableRes icon: Int, label: String, back: Color, ink: Color, low: Boolean, shape: RoundedCornerShape, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.heightIn(min = if (low) 80.dp else 104.dp).clip(shape).background(back).clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) {}.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (low) 4.dp else 8.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(if (low) 28.dp else 33.dp), tint = ink)
        Label(label, 18, ink, FontWeight.Bold, lines = 1)
    }
}

@Composable
private fun RingingOverPhoto(view: CallView, ink: CallInk, low: Boolean, actions: CallActions) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
        val lead = if (low) 56.dp else 96.dp
        Column(Modifier.fillMaxWidth().photoShade(lead).padding(top = lead).lowerInsets()
            .padding(start = 16.dp, end = 16.dp, bottom = if (low) 12.dp else 22.dp)) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                StateLine(view, ink.text)
                Spacer(Modifier.height(6.dp))
                FittedName(view.name, if (low) 40 else 66, ink.text, stacked = !low)
                if (view.line.isNotBlank()) Label(view.line, 17, ink.soft, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(if (low) 16.dp else 26.dp))
            AnswerRow(ink, low, actions)
        }
    }
}

@Composable
private fun RingingOnColor(view: CallView, ink: CallInk, low: Boolean, wide: Boolean, actions: CallActions) {
    // Somebody known stands at the top beside the large letter. A number stands low, near the buttons.
    val lowName = view.tint == PersonTint.Unknown && !view.hidden && view.photo == null
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 16.dp, end = 16.dp, top = if (low) 12.dp else 28.dp,
        bottom = if (low) 12.dp else 22.dp)) {
        if (lowName) Spacer(Modifier.weight(1f))
        Column(Modifier.padding(horizontal = 8.dp)) {
            StateLine(view, ink.soft)
            Spacer(Modifier.height(8.dp))
            FittedName(view.name, if (low) 40 else 66, ink.text, stacked = !wide)
            if (view.line.isNotBlank()) Label(view.line, 17, ink.soft, modifier = Modifier.padding(top = 10.dp))
        }
        if (lowName) Spacer(Modifier.height(if (low) 16.dp else 26.dp))
        else BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val room = minOf(maxHeight - 16.dp, maxWidth, if (view.hidden) 300.dp else 176.dp)
            if (room >= 72.dp && (view.hidden || view.photo != null)) Face(view, ink, room)
        }
        AnswerRow(ink, low, actions)
    }
}

@Composable
private fun Face(view: CallView, ink: CallInk, size: Dp) {
    val small = view.photo
    when {
        view.hidden -> Box(Modifier.size(size).clip(RoundedCornerShape(size * .235f)).background(Color(0xFF00697A)), contentAlignment = Alignment.Center) {
            // Shows the middle 72 of the artwork's 108 units, as a launcher does.
            Image(painterResource(R.drawable.dialer_launcher_foreground), null, Modifier.requiredSize(size * 1.5f), contentScale = ContentScale.FillBounds)
        }
        small != null -> Image(small, null, Modifier.size(size).clip(RoundedCornerShape(size * .34f)), contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High)
        else -> Box(Modifier.size(size).background(ink.disc, RoundedCornerShape(size * .34f)), contentAlignment = Alignment.Center) {
            if (view.initials != null) Text(view.initials, color = ink.text, fontWeight = FontWeight.SemiBold,
                fontSize = with(LocalDensity.current) { (size * .37f).toSp() }, style = MaterialTheme.typography.displayLarge)
            else Icon(painterResource(R.drawable.call_circle_user), null, Modifier.size(size * .48f), tint = ink.text)
        }
    }
}

/** The other call, at the very top, with what can be done about it. */
@Composable
private fun HeldBar(row: HeldRow, ink: CallInk, overPhoto: Boolean, actions: CallActions) {
    Row(Modifier.fillMaxWidth().widthIn(max = 560.dp).heightIn(min = 76.dp).background(if (overPhoto) Color(0xFF06141A).copy(alpha = .72f) else ink.disc, RoundedCornerShape(28.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(16.dp)
        if (row.photo != null) Image(row.photo, null, Modifier.size(48.dp).clip(shape), contentScale = ContentScale.Crop)
        else Box(Modifier.size(48.dp).background(Color(row.tint.light), shape), contentAlignment = Alignment.Center) {
            if (row.initials != null) Label(row.initials, 17, Color(row.tint.ink), FontWeight.Bold, lines = 1, modifier = Modifier.clearAndSetSemantics {})
            else Icon(painterResource(R.drawable.ui_user), null, Modifier.size(24.dp), tint = Color(row.tint.ink))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Label(row.name, 17, ink.text, FontWeight.Bold, lines = 1)
            Label("On hold", 14, ink.soft, lines = 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val both = row.canMerge && row.canSwap
            if (row.canMerge) SmallAction("Merge", if (overPhoto) Color.White.copy(alpha = .17f) else ink.disc, ink.text,
                if (both) RoundedCornerShape(18.dp, 8.dp, 8.dp, 18.dp) else RoundedCornerShape(18.dp), actions::merge)
            if (row.canSwap) SmallAction("Swap", ink.text, ink.inverse, if (both) RoundedCornerShape(8.dp, 18.dp, 18.dp, 8.dp) else RoundedCornerShape(18.dp), actions::swap)
        }
    }
}

@Composable
private fun SmallAction(label: String, back: Color, text: Color, shape: RoundedCornerShape, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 52.dp).clip(shape).background(back).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Label(label, 16, text, FontWeight.Bold, lines = 1) }
}

@Composable
private fun Control(@DrawableRes icon: Int, label: String, on: Boolean?, enabled: Boolean, ink: CallInk, height: Dp, shape: RoundedCornerShape,
    modifier: Modifier, onClick: () -> Unit) {
    val back = if (on == true) ink.text else ink.disc
    val front = if (on == true) ink.inverse else ink.text
    Column(modifier.heightIn(min = height).clip(shape).background(back).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { if (on != null) stateDescription = if (on) "On" else "Off" }
        .alpha(if (enabled) 1f else .45f).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(26.dp), tint = front)
        Label(label, 15, front, FontWeight.SemiBold, align = TextAlign.Center, lines = 1)
    }
}

/** The buttons of a call as one block, with End call as its base. */
@Composable
private fun CallBlock(ui: CallUi, view: CallView, ink: CallInk, low: Boolean, wide: Boolean, actions: CallActions) {
    val picked = view.sound.firstOrNull { it.selected }
    val simple = view.sound.size == 2 && view.sound.all { it.kind == SoundKind.Phone || it.kind == SoundKind.Speaker }
    val held = view.phase == CallPhase.Held
    val height = if (low) 66.dp else 84.dp
    val outer = if (low) 26.dp else 34.dp
    val inner = 10.dp
    val cells = listOf<@Composable (RoundedCornerShape, Modifier) -> Unit>(
        { s, m -> Control(if (view.muted) R.drawable.call_mic_off else R.drawable.call_mic, if (view.muted) "Muted" else "Mute",
            view.muted, true, ink, height, s, m, actions::mute) },
        { s, m -> Control(R.drawable.call_keypad, "Keypad", null, view.canType, ink, height, s, m) { ui.typed = ""; ui.keypad = true } },
        { s, m -> Control(if (picked?.kind == SoundKind.Bluetooth || picked?.kind == SoundKind.Wired) R.drawable.call_buds else R.drawable.call_volume,
            if (simple || view.sound.isEmpty()) "Speaker" else "Sound", if (simple) picked?.kind == SoundKind.Speaker else null,
            view.sound.isNotEmpty(), ink, height, s, m) {
            if (simple) view.sound.firstOrNull { !it.selected }?.let { actions.sound(it.id) } else ui.soundOpen = true
        } },
        { s, m -> Control(R.drawable.call_pause, if (held) "Resume" else "Hold", held, view.canHold, ink, height, s, m, actions::hold) },
        { s, m -> Control(R.drawable.call_user_plus, "Add call", null, view.canAdd, ink, height, s, m, actions::addCall) }
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val rows = if (wide) listOf(cells) else listOf(cells.take(3), cells.drop(3))
        rows.forEachIndexed { at, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEachIndexed { index, cell ->
                    cell(RoundedCornerShape(topStart = if (at == 0 && index == 0) outer else inner, topEnd = if (at == 0 && index == row.lastIndex) outer else inner,
                        bottomStart = inner, bottomEnd = inner), Modifier.weight(1f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = if (low) 60.dp else 80.dp).clip(RoundedCornerShape(inner, inner, outer, outer)).background(ink.no)
            .clickable(role = Role.Button, onClick = actions::end), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.call_phone_down), null, Modifier.size(29.dp), tint = ink.onNo)
            Label("End call", 19, ink.onNo, FontWeight.Bold, lines = 1)
        }
    }
}

@Composable
private fun CallOverPhoto(ui: CallUi, view: CallView, ink: CallInk, low: Boolean, wide: Boolean, actions: CallActions) {
    Box(Modifier.fillMaxSize()) {
        view.held?.let { Box(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(horizontal = 16.dp, vertical = if (low) 6.dp else 12.dp)) { HeldBar(it, ink, true, actions) } }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().photoShade(if (low) 56.dp else 110.dp)
            .padding(top = if (low) 56.dp else 110.dp).lowerInsets()
            .padding(start = 16.dp, end = 16.dp, bottom = if (low) 12.dp else 22.dp)) {
            if (view.phase != CallPhase.Active) Box(Modifier.padding(start = 8.dp, bottom = 4.dp)) { StateLine(view, ink.text) }
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.Bottom) {
                FittedName(view.name, if (low) 34 else 50, ink.text, stacked = !low, modifier = Modifier.weight(1f))
                if (view.phase == CallPhase.Active || view.phase == CallPhase.Held) {
                    Spacer(Modifier.width(12.dp)); Elapsed(view.connectedAt, 24, ink.text)
                }
            }
            Spacer(Modifier.height(if (low) 14.dp else 20.dp))
            CallBlock(ui, view, ink, low, wide, actions)
        }
    }
}

@Composable
private fun CallOnColor(ui: CallUi, view: CallView, ink: CallInk, low: Boolean, wide: Boolean, actions: CallActions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val room = maxHeight
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 16.dp, end = 16.dp, top = if (low) 10.dp else 22.dp,
        bottom = if (low) 12.dp else 22.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            view.held?.let { HeldBar(it, ink, false, actions); Spacer(Modifier.height(if (low) 14.dp else 28.dp)) }
            if (view.phase != CallPhase.Active) { StateLine(view, ink.soft); Spacer(Modifier.height(8.dp)) }
            FittedName(view.name, if (low) 40 else 66, ink.text, stacked = !wide)
            if (view.line.isNotBlank()) Label(view.line, 17, ink.soft, modifier = Modifier.padding(top = 10.dp))
            if (view.phase == CallPhase.Active || view.phase == CallPhase.Held) {
                Spacer(Modifier.height(10.dp)); Elapsed(view.connectedAt, 30, ink.text)
            }
            if (view.phase == CallPhase.Calling) {
                // Drawn for this moment only. It gives way when the words need the room.
                if (room > 520.dp) ConnectingPhones(Modifier.fillMaxWidth().height((room - 500.dp).coerceIn(120.dp, 270.dp)).padding(top = 12.dp).clearAndSetSemantics {})
            } else if (!view.fullPhoto && view.photo != null && !low) {
                Spacer(Modifier.height(20.dp)); Face(view, ink, 120.dp)
            }
        }
        Spacer(Modifier.height(12.dp))
        CallBlock(ui, view, ink, low, wide, actions)
    }
}

@Composable
private fun InCallKeypad(ui: CallUi, view: CallView, ink: CallInk, actions: CallActions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val low = maxHeight < 700.dp
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 16.dp, end = 16.dp, top = if (low) 8.dp else 26.dp, bottom = if (low) 12.dp else 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Face(view, ink, if (low) 44.dp else 54.dp)
            Column(Modifier.weight(1f)) {
                Label(view.name, 24, ink.text, FontWeight.Bold, lines = 1, modifier = Modifier.semantics { heading() })
                Elapsed(view.connectedAt, 16, ink.text)
            }
        }
        // The newest tones stay in sight: long rows get smaller, then lose their beginning.
        val shown = ui.typed.takeLast(16)
        val size = when { low -> 34; shown.length <= 7 -> 60; shown.length <= 10 -> 44; else -> 30 }
        // The keys stand at the bottom, where a thumb reaches them. What is left above them belongs to the typed tones.
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val lead = if (low) 0.dp else 32.dp
            // Room for the largest tones, so that the keys keep their place while somebody types.
            val key = ((maxHeight - lead - (if (low) 38.dp else 66.dp) - 9.dp) / 4).coerceIn(24.dp, 82.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(shown.ifEmpty { " " }, Modifier.fillMaxWidth().weight(1f).padding(start = 8.dp, end = 8.dp, top = lead), color = ink.text,
                    fontSize = with(LocalDensity.current) { size.dp.toSp() }, lineHeight = with(LocalDensity.current) { (size * 1.1f).dp.toSp() },
                    fontWeight = FontWeight.Bold, letterSpacing = .02.em, maxLines = 1, style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"))
                Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp, 32.dp, 10.dp, 10.dp)).testTag("tone-keys"), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV",
                        "9" to "WXYZ", "*" to "", "0" to "+", "#" to "").chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(key), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            row.forEach { (digit, letters) -> ToneKey(digit, letters, ink, Modifier.weight(1f)) {
                                ui.typed = (ui.typed + digit).takeLast(64)
                                actions.tone(digit[0])
                            } }
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(top = 4.dp).widthIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val height = if (low) 60.dp else 80.dp
            Box(Modifier.weight(1f).height(height).clip(RoundedCornerShape(10.dp, 10.dp, 10.dp, 36.dp)).background(ink.disc)
                .clickable(role = Role.Button) { ui.keypad = false; ui.typed = "" }, contentAlignment = Alignment.Center) {
                Label("Hide keypad", 18, ink.text, FontWeight.Bold, lines = 1)
            }
            Box(Modifier.width(124.dp).height(height).clip(RoundedCornerShape(10.dp, 10.dp, 36.dp, 10.dp)).background(ink.no)
                .clickable(role = Role.Button, onClick = actions::end).semantics { contentDescription = "End call" },
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.call_phone_down), null, Modifier.size(31.dp), tint = ink.onNo)
            }
        }
    }
}

@Composable
private fun ToneKey(digit: String, letters: String, ink: CallInk, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.fillMaxSize().background(ink.disc).clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = "Tone $digit" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(digit, color = ink.text, fontSize = 34.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            style = MaterialTheme.typography.displayLarge)
        if (letters.isNotEmpty()) Label(letters, 12, ink.soft, FontWeight.Bold, lines = 1)
    }
}

@Composable
private fun SoundSheet(ui: CallUi, view: CallView, dark: Boolean, actions: CallActions) {
    val paint = if (dark) DarkPaint else LightPaint
    val quiet = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f))
            .clickable(interactionSource = quiet, indication = null, onClickLabel = "Close") { ui.soundOpen = false })
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
            .background(paint.back).clickable(interactionSource = quiet, indication = null, onClick = {}).lowerInsets()
            .padding(start = 24.dp, end = 24.dp, top = 30.dp, bottom = 18.dp)) {
            Text("Where to hear\nthe call", color = paint.text, fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-0.045).em, style = MaterialTheme.typography.displayLarge, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                view.sound.forEachIndexed { at, choice ->
                    SoundRow(choice, paint) { actions.sound(choice.id); ui.soundOpen = false }
                    if (at < view.sound.lastIndex) HorizontalDivider(color = paint.line)
                }
            }
        }
    }
}

@Composable
private fun SoundRow(choice: SoundChoice, paint: Paint, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).selectable(choice.selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(painterResource(when (choice.kind) {
            SoundKind.Phone -> R.drawable.call_phone_fill
            SoundKind.Speaker, SoundKind.Other -> R.drawable.call_volume
            SoundKind.Wired, SoundKind.Bluetooth -> R.drawable.call_buds
        }), null, Modifier.size(24.dp), tint = paint.brand)
        Column(Modifier.weight(1f)) {
            Label(choice.title, 17, paint.text, FontWeight.SemiBold, lines = 1)
            if (choice.detail.isNotBlank()) Label(choice.detail, 14, paint.soft, lines = 1)
        }
        Spacer(Modifier.size(24.dp).border(if (choice.selected) 8.dp else 2.dp, if (choice.selected) paint.brand else paint.soft, CircleShape))
    }
}
