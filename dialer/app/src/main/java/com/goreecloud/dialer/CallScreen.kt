package com.goreecloud.dialer

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    /** The dark color of the photo itself. Everything around the photo takes it. */
    val ground: Long = 0xFF1C2628L,
    val fullPhoto: Boolean = true,
    val hidden: Boolean = false,
    /** Two large buttons in place of the slider. */
    val answerByTap: Boolean = false,
    /** False for a caller whose number is withheld: there is nobody to write to. */
    val canMessage: Boolean = false,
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
    /** Declines and opens the messaging app. Nothing is sent by itself. */
    fun message()
    fun silence()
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
    var silenced by mutableStateOf(false)
    fun closeAll() { keypad = false; typed = ""; soundOpen = false; silenced = false }
}

/** [slot] lies under quiet buttons and the slider, [pill] under the controls, [sheet] under a list. Text on a sheet is white. */
private class CallInk(val back: Color, val text: Color, val soft: Color, val pill: Color, val slot: Color,
    val chosen: Color, val onChosen: Color, val decline: Color, val sheet: Color)

// Answer and End look the same over a photo, over a color, in light and in dark.
internal val AnswerGreen = Color(0xFF147A48)
internal val DeclineRed = Color(0xFFC62D24)
private val Graphite = Color(0xFF2B3436)
private val OnDarkRed = Color(0xFFFFB4A9)

private fun onDark(back: Color, pill: Color, soft: Color = Color(0xFFE6EEEF), sheet: Color = lerp(back, Color.White, .05f)) =
    CallInk(back, Color.White, soft, pill, Color.White.copy(alpha = .17f), Color.White, Color(0xFF0C2024), OnDarkRed, sheet)

private fun ink(view: CallView, dark: Boolean, photo: Boolean, teal: Boolean): CallInk = when {
    // Nobody is named yet, or the call is still on its way: the color of Dialer itself.
    teal -> onDark(Color(0xFF00697A), Color(0xFF064D58).copy(alpha = .8f), Color(0xFFD6F1F4), Color(0xFF064D58))
    photo -> Color(view.ground).let { onDark(it, it.copy(alpha = .84f)) }
    // Nobody the phone knows is gray, by day and by night.
    view.tint == PersonTint.Unknown -> onDark(Graphite, Color.White.copy(alpha = .14f), Color(0xFFDDE5E6))
    dark -> onDark(Color(view.tint.dark), Color.White.copy(alpha = .14f), Color(0xFFF7F7F7), lerp(Color(view.tint.dark), Color.Black, .25f))
    else -> Color(view.tint.ink).let { CallInk(Color(view.tint.light), it, it, it.copy(alpha = .13f), it.copy(alpha = .14f), it, Color.White, Color(0xFF98190F), it) }
}

@Composable
internal fun CallScreen(ui: CallUi, actions: CallActions, darkIcons: (Boolean) -> Unit = {}) {
    val view = ui.view ?: return
    val system = LocalDensity.current
    // Very large text would push Answer and End off a small screen. Buttons here are already large.
    CompositionLocalProvider(LocalDensity provides Density(system.density, system.fontScale.coerceAtMost(1.5f))) {
        val dark = isSystemInDarkTheme()
        val whole = view.photo.takeIf { view.fullPhoto && !view.hidden }
        val photo = whole.takeIf { !ui.keypad }
        val connecting = view.phase == CallPhase.Calling && whole == null && !ui.keypad
        val teal = view.hidden || connecting
        val ink = ink(view, dark, whole != null, teal)
        // The clock and battery stay readable: white over a photo, dark on a light color.
        val light = whole == null && !dark && view.tint != PersonTint.Unknown && !teal
        LaunchedEffect(light) { darkIcons(light) }
        BoxWithConstraints(Modifier.fillMaxSize().background(ink.back).testTag("call-screen")) {
            val low = maxHeight < 560.dp
            val wide = maxWidth > maxHeight
            if (photo != null) FullPhoto(photo, ink.back) else if (!ui.keypad && !teal) Backdrop(view, ink)
            // A call that rings keeps Answer and Decline in reach, so the list of sounds never covers them.
            val choosing = ui.soundOpen && view.sound.isNotEmpty() && view.phase != CallPhase.Ringing
            when {
                view.phase == CallPhase.Ringing -> Ringing(ui, view, ink, photo != null, low, actions)
                ui.keypad -> InCallKeypad(ui, view, ink, low, actions)
                // Behind the list only the picture stays: nothing that a screen reader could land on.
                !choosing -> OnCall(ui, view, ink, photo != null, connecting, low, wide, actions)
            }
            if (choosing) SoundSheet(ui, view, ink, actions)
        }
    }
}

@Composable
private fun FullPhoto(photo: ImageBitmap, ground: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val place = PhotoFit.place(photo.width, photo.height, size.width, size.height)
        drawImage(photo, dstOffset = IntOffset(place.left.roundToInt(), 0),
            dstSize = IntSize(place.width.roundToInt(), place.height.roundToInt()), filterQuality = FilterQuality.High)
        if (place.height < size.height - 1f) {
            // The photo ends above the bottom: let it sink into its own color instead of showing an edge.
            drawRect(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 1f to ground, startY = place.height * .62f, endY = place.height))
        }
    }
}

/** Without a photo: the first letter, very large, in the person's color. Nobody known: a figure in gray. */
@Composable
private fun Backdrop(view: CallView, ink: CallInk) {
    val small = view.photo
    if (small != null) {
        // Full-screen photos are off: the photo stays small and sharp.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = minOf(maxHeight * .26f, maxWidth * .52f)
            if (side >= 110.dp) Image(small, null, Modifier.align(Alignment.TopCenter).offset(y = maxHeight * .34f - side / 2).size(side).clip(CircleShape), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        }
        return
    }
    val letter = view.initials?.take(1).orEmpty()
    val figure = Color(0xFF3A474A)
    val measurer = rememberTextMeasurer(2)
    val style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    // On a call the name stands at the top, so the letter moves down a little.
    val middle = if (view.phase == CallPhase.Ringing) .325f else .42f
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = constraints.maxHeight.toFloat()
        val wide = constraints.maxWidth.toFloat()
        val shown = if (letter.isEmpty()) null else remember(letter, high, wide, density, style) {
            fun measure(height: Float) = with(density) { measurer.measure(letter, style.copy(fontSize = height.toSp(), lineHeight = height.toSp()), softWrap = false, maxLines = 1) }
            val first = measure(high * .71f)
            // An M or a W is wider than the screen at that height.
            if (first.size.width <= wide * .94f) first to high * .71f else (high * .71f * wide * .94f / first.size.width).let { measure(it) to it }
        }
        Canvas(Modifier.fillMaxSize()) {
            if (shown != null) {
                val (text, height) = shown
                drawText(text, ink.text.copy(alpha = .13f), Offset((size.width - text.size.width) / 2, size.height * middle + height * .35f - text.firstBaseline))
            } else if (view.tint == PersonTint.Unknown) {
                val unit = minOf(size.width / 390f, size.height / 844f)
                val center = Offset(size.width / 2, size.height * .256f)
                drawCircle(figure, 92f * unit, center)
                val shoulders = 210f * unit
                drawCircle(figure, shoulders, Offset(center.x, center.y + 128f * unit + shoulders))
                drawRect(Brush.verticalGradient(.48f to Graphite.copy(alpha = 0f), .66f to Graphite))
            }
        }
    }
}

/** Words on a photo stand on the photo's own dark color: at least 80 percent of it under the name, more under smaller text. */
private fun Modifier.photoShade(ground: Color, lead: Dp): Modifier = drawBehind {
    val start = (lead.toPx() / size.height).coerceIn(.02f, .6f)
    drawRect(Brush.verticalGradient(0f to ground.copy(alpha = 0f), start to ground.copy(alpha = .8f), (start + .14f) to ground.copy(alpha = .93f), 1f to ground))
}

/** For parts that end at the bottom edge: the space behind the status bar is not theirs. */
@Composable
private fun Modifier.lowerInsets(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))

@Composable
private fun Label(text: String, size: Int, color: Color, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    align: TextAlign? = null, lines: Int = 2) {
    Text(text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = weight, textAlign = align,
        maxLines = lines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum", letterSpacing = 0.em))
}

/** The largest size at which the name fits into [lines] without a broken word. */
@Composable
private fun FittedName(name: String, largest: Int, color: Color, modifier: Modifier = Modifier, lines: Int = 2, align: TextAlign = TextAlign.Center) {
    val measurer = rememberTextMeasurer()
    val base = MaterialTheme.typography.displayLarge
    BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        fun style(size: Int): TextStyle = base.copy(color = color, fontSize = size.sp, lineHeight = (size * 1.05f).sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-0.035).em, textAlign = align)
        val shown = name.trim()
        val density = LocalDensity.current
        val smallest = if (largest > 30) 26 else 20
        val size = remember(shown, largest, room, density.fontScale, base, lines) {
            (largest downTo smallest step 2).firstOrNull { candidate ->
                shown.split(Regex("\\s+")).all { measurer.measure(it, style(candidate), maxLines = 1).size.width <= room } &&
                    measurer.measure(shown, style(candidate), constraints = Constraints(maxWidth = room)).lineCount <= lines
            } ?: smallest
        }
        Text(shown, style = style(size), maxLines = lines, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading(); contentDescription = name }.then(if (align == TextAlign.Center) Modifier.fillMaxWidth() else Modifier))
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

// Somebody calls

@Composable
private fun BoxScope.Ringing(ui: CallUi, view: CallView, ink: CallInk, photo: Boolean, low: Boolean, actions: CallActions) {
    if (view.hidden && !low) BoxWithConstraints(Modifier.fillMaxSize()) {
        ConnectingPhones(Modifier.align(Alignment.TopCenter).offset(y = maxHeight * .22f).fillMaxWidth().height(maxHeight * .36f).clearAndSetSemantics {})
    }
    val lead = when { !photo -> 0.dp; low -> 40.dp; else -> 130.dp }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(if (photo) Modifier.photoShade(ink.back, lead) else Modifier).padding(top = lead)
        .lowerInsets().padding(bottom = if (low) 6.dp else 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FittedName(view.name, if (low) 32 else 48, ink.text, Modifier.fillMaxWidth().padding(horizontal = 20.dp))
        if (view.line.isNotBlank()) Label(view.line, if (low) 16 else 18, ink.soft, align = TextAlign.Center, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = if (low) 2.dp else 8.dp))
        Spacer(Modifier.height(if (low) 10.dp else 30.dp))
        if (view.answerByTap) Row(Modifier.padding(horizontal = 20.dp).widthIn(max = 480.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Large(R.drawable.call_phone_down, "Decline", DeclineRed, low, Modifier.weight(1f), actions::decline)
            Large(R.drawable.call_phone_fill, "Answer", AnswerGreen, low, Modifier.weight(1f), actions::answer)
        } else SlideToAnswer(ink, if (low) 66.dp else 80.dp, actions::answer)
        Spacer(Modifier.height(if (low) 4.dp else 12.dp))
        Row(Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp).fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            val beside = view.answerByTap || low
            if (!view.answerByTap) Under(R.drawable.call_phone_down, "Decline", "Decline", ink.decline, beside, true, actions::decline)
            if (view.canMessage) Under(R.drawable.ui_message, "Message", "Decline and write a message", ink.text, beside, true, actions::message)
            Under(R.drawable.ui_bell_off, if (ui.silenced) "Silenced" else "Silence", if (ui.silenced) "Silenced" else "Silence", ink.text, beside, !ui.silenced) { ui.silenced = true; actions.silence() }
        }
    }
}

@Composable
private fun RowScope.Under(@DrawableRes icon: Int, label: String, spoken: String, color: Color, beside: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val press = Modifier.weight(1f).heightIn(min = if (beside) 52.dp else 68.dp).clip(RoundedCornerShape(26.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = spoken }.alpha(if (enabled) 1f else .7f)
    val text: @Composable () -> Unit = { Label(label, 15, color, FontWeight.SemiBold, Modifier.clearAndSetSemantics {}, lines = 1) }
    if (beside) Row(press, horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(23.dp), tint = color); text()
    } else Column(press, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(26.dp), tint = color); text()
    }
}

@Composable
private fun Large(@DrawableRes icon: Int, label: String, back: Color, low: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.heightIn(min = if (low) 68.dp else 104.dp).clip(RoundedCornerShape(if (low) 28.dp else 40.dp)).background(back).clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) {}.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (low) 2.dp else 7.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(if (low) 24.dp else 32.dp), tint = Color.White)
        Label(label, 19, Color.White, FontWeight.Bold, lines = 1)
    }
}

/**
 * The green part is pulled to the right, so a pocket or a passing thumb does not answer. A tap only shows where to pull.
 * A screen reader, and a switch or keyboard, get a plain button.
 */
@Composable
private fun SlideToAnswer(ink: CallInk, height: Dp, onAnswer: () -> Unit) {
    val answer by rememberUpdatedState(onAnswer)
    val scope = rememberCoroutineScope()
    // Follows the finger at once. Going through an animation here could lose a part of a fast pull.
    var at by remember { mutableFloatStateOf(0f) }
    val thumb = 108.dp
    val edge = 5.dp
    val shape = RoundedCornerShape(height / 2)
    BoxWithConstraints(Modifier.padding(horizontal = 24.dp).widthIn(max = 460.dp).fillMaxWidth().height(height).clip(shape).background(ink.slot)
        .semantics(mergeDescendants = true) { contentDescription = "Answer"; role = Role.Button; onClick("Answer") { answer(); true } }.testTag("slide-to-answer")) {
        val room = with(LocalDensity.current) { (maxWidth - thumb - edge * 2).toPx() }.coerceAtLeast(1f)
        val large = LocalDensity.current.fontScale >= 1.3f
        Box(Modifier.fillMaxSize().pointerInput(room) { detectTapGestures { scope.launch { if (at == 0f) { animate(0f, room * .16f, animationSpec = tween(140)) { to, _ -> at = to }; animate(at, 0f, animationSpec = tween(260)) { to, _ -> at = to } } } } })
        Row(Modifier.fillMaxSize().padding(start = thumb + 20.dp, end = 22.dp).graphicsLayer { alpha = (1f - at / room * 1.7f).coerceIn(0f, 1f) }.clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically) {
            Label(if (large) "Slide" else "Slide to answer", 20, ink.text, FontWeight.SemiBold, Modifier.weight(1f), lines = 1)
            Icon(painterResource(R.drawable.ui_chevron_right), null, Modifier.size(24.dp), tint = ink.text)
        }
        Box(Modifier.align(Alignment.CenterStart).offset { IntOffset((edge.toPx() + at).roundToInt(), 0) }.size(thumb, height - edge * 2).clip(shape).background(AnswerGreen)
            .draggable(rememberDraggableState { by -> at = (at + by).coerceIn(0f, room) }, Orientation.Horizontal, onDragStopped = { speed ->
                if (at >= room * .6f || (speed > 1800f && at > room * .3f)) {
                    // Answer first: nobody should wait for a movement to end.
                    answer()
                    animate(at, room, animationSpec = tween(90)) { to, _ -> at = to }
                    // If Android could not answer, the slider comes back.
                    delay(1800)
                }
                animate(at, 0f, animationSpec = tween(220)) { to, _ -> at = to }
            }), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.call_phone_fill), null, Modifier.size(30.dp), tint = Color.White)
        }
    }
}

// On a call

@Composable
private fun BoxScope.OnCall(ui: CallUi, view: CallView, ink: CallInk, photo: Boolean, connecting: Boolean, low: Boolean, wide: Boolean, actions: CallActions) {
    if (photo) {
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(if (low) 110.dp else 190.dp).background(Brush.verticalGradient(
            0f to ink.back.copy(alpha = .86f), .55f to ink.back.copy(alpha = .62f), 1f to ink.back.copy(alpha = 0f))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(if (view.held != null) .42f else .34f).background(Brush.verticalGradient(
            0f to ink.back.copy(alpha = 0f), .4f to ink.back.copy(alpha = .62f), 1f to ink.back)))
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(top = if (low) 6.dp else 14.dp, bottom = if (low) 8.dp else 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val name: @Composable () -> Unit = { NameAndTime(view, ink) }
        when {
            view.held != null -> Box(Modifier.padding(horizontal = 16.dp)) { HeldBar(view.held, ink, actions) }
            connecting -> {
                Spacer(Modifier.height(if (low) 0.dp else 34.dp))
                FittedName(view.name, if (low) 30 else 44, ink.text, Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                Label("Calling…", 18, ink.soft, modifier = Modifier.padding(top = 6.dp))
            }
            else -> name()
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            if (connecting && maxHeight >= 120.dp) ConnectingPhones(Modifier.padding(top = maxHeight * .07f).fillMaxWidth().height((maxHeight * .8f).coerceAtMost(300.dp)).clearAndSetSemantics {})
        }
        if (view.held != null) { name(); Spacer(Modifier.height(if (low) 8.dp else 18.dp)) }
        if (wide) Row(Modifier.padding(horizontal = 16.dp).widthIn(max = 720.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Controls(ui, view, ink, 74.dp, Modifier.weight(1f), actions)
            EndCall(Modifier.width(180.dp).height(74.dp), actions::end)
        } else {
            Controls(ui, view, ink, if (low) 76.dp else 86.dp, Modifier.padding(horizontal = 16.dp).widthIn(max = 520.dp).fillMaxWidth(), actions)
            Spacer(Modifier.height(if (low) 8.dp else 18.dp))
            EndCall(Modifier.width(if (LocalDensity.current.fontScale > 1.2f) 250.dp else 200.dp).height(if (low) 62.dp else 72.dp), actions::end)
        }
    }
}

@Composable
private fun NameAndTime(view: CallView, ink: CallInk) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            FittedName(view.name, 30, ink.text, Modifier, 1, TextAlign.Start)
            if (view.phase == CallPhase.Held) Label("On hold", 16, ink.soft, FontWeight.Medium, lines = 1)
        }
        Spacer(Modifier.width(14.dp))
        when (view.phase) {
            CallPhase.Active, CallPhase.Held -> Elapsed(view.connectedAt, 24, ink.text)
            CallPhase.Ending -> Label("Ending…", 18, ink.text, FontWeight.SemiBold, lines = 1)
            else -> Label("Calling…", 18, ink.text, FontWeight.SemiBold, lines = 1)
        }
    }
}

@Composable
private fun EndCall(modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.clip(CircleShape).background(DeclineRed).clickable(role = Role.Button, onClick = onClick), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.call_phone_down), null, Modifier.size(28.dp), tint = Color.White)
        Label("End call", 20, Color.White, FontWeight.Bold, lines = 1)
    }
}

/** What can be done during a call, in one pill. What is on is filled. */
@Composable
private fun Controls(ui: CallUi, view: CallView, ink: CallInk, height: Dp, modifier: Modifier, actions: CallActions) {
    val picked = view.sound.firstOrNull { it.selected }
    val simple = view.sound.size == 2 && view.sound.all { it.kind == SoundKind.Phone || it.kind == SoundKind.Speaker }
    val held = view.phase == CallPhase.Held
    val density = LocalDensity.current
    // Five words share the width of a phone. Their icons grow with the text instead.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
        val symbol = if (density.fontScale > 1.15f) 30.dp else 24.dp
        Row(modifier.height(height).clip(RoundedCornerShape(height / 2)).background(ink.pill).padding(6.dp)) {
            Control(if (view.muted) R.drawable.call_mic_off else R.drawable.call_mic, if (view.muted) "Muted" else "Mute", view.muted, true, ink, symbol, actions::mute)
            Control(if (picked?.kind == SoundKind.Bluetooth || picked?.kind == SoundKind.Wired) R.drawable.call_buds else R.drawable.call_volume,
                if (simple || view.sound.isEmpty()) "Speaker" else "Sound", if (simple) picked?.kind == SoundKind.Speaker else null, view.sound.isNotEmpty(), ink, symbol) {
                if (simple) view.sound.firstOrNull { !it.selected }?.let { actions.sound(it.id) } else ui.soundOpen = true
            }
            Control(R.drawable.call_keypad, "Keypad", null, view.canType, ink, symbol) { ui.typed = ""; ui.keypad = true }
            Control(R.drawable.call_pause, if (held) "Resume" else "Hold", held, view.canHold, ink, symbol, actions::hold)
            Control(R.drawable.call_user_plus, "Add", null, view.canAdd, ink, symbol, actions::addCall)
        }
    }
}

@Composable
private fun RowScope.Control(@DrawableRes icon: Int, label: String, on: Boolean?, enabled: Boolean, ink: CallInk, symbol: Dp, onClick: () -> Unit) {
    val front = if (on == true) ink.onChosen else ink.text
    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(30.dp)).background(if (on == true) ink.chosen else Color.Transparent).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { if (on != null) stateDescription = if (on) "On" else "Off" }.alpha(if (enabled) 1f else .5f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(symbol), tint = front)
        Label(label, 13, front, FontWeight.SemiBold, align = TextAlign.Center, lines = 1)
    }
}

/** The other call, at the very top, with what can be done about it. */
@Composable
private fun HeldBar(row: HeldRow, ink: CallInk, actions: CallActions) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 76.dp).background(ink.pill, RoundedCornerShape(38.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(row.initials, row.tint, row.photo, 60.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
                Label(row.name, 18, ink.text, FontWeight.Bold, lines = 1)
                Label("On hold", 15, ink.soft, lines = 1)
            }
            if (row.canMerge) SmallAction("Merge", Color.Transparent, ink.text, actions::merge)
            if (row.canSwap) SmallAction("Swap", ink.chosen, ink.onChosen, actions::swap)
        }
    }
}

@Composable
private fun SmallAction(label: String, back: Color, text: Color, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 60.dp).clip(CircleShape).background(back).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Label(label, 17, text, FontWeight.Bold, lines = 1) }
}

@Composable
private fun InCallKeypad(ui: CallUi, view: CallView, ink: CallInk, low: Boolean, actions: CallActions) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 20.dp, end = 20.dp, top = if (low) 4.dp else 10.dp, bottom = if (low) 8.dp else 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(view.initials, view.tint, view.photo, if (low) 40.dp else 56.dp)
            Column(Modifier.weight(1f)) {
                Label(view.name, if (low) 19 else 23, ink.text, FontWeight.Bold, lines = 1, modifier = Modifier.semantics { heading() })
                Elapsed(view.connectedAt, 16, ink.text)
            }
        }
        // The newest tones stay in sight: long rows get smaller, then lose their beginning.
        val shown = ui.typed.takeLast(16)
        val size = when { low -> 28; shown.length <= 7 -> 56; shown.length <= 10 -> 44; else -> 30 }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            // Room for the largest tones, so that the keys keep their place while somebody types.
            val row = if (low) 34.dp else 110.dp
            val key = ((maxHeight - row) / 4).coerceIn(30.dp, 90.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(row), contentAlignment = Alignment.Center) {
                    Text(shown.ifEmpty { " " }, color = ink.text, fontSize = with(LocalDensity.current) { size.dp.toSp() }, lineHeight = with(LocalDensity.current) { (size * 1.1f).dp.toSp() },
                        fontWeight = FontWeight.Medium, maxLines = 1, style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"))
                }
                Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().testTag("tone-keys")) {
                    PhoneKeys.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(key)) {
                            row.forEach { (digit, letters) ->
                                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(key / 2)).clickable(role = Role.Button) {
                                    ui.typed = (ui.typed + digit).takeLast(64)
                                    actions.tone(digit[0])
                                }.semantics(mergeDescendants = true) { contentDescription = "Tone $digit" }, contentAlignment = Alignment.Center) { KeyFace(digit, letters, key, ink.text, ink.soft) }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(top = 4.dp).widthIn(max = 480.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val height = if (low) 58.dp else 72.dp
            Box(Modifier.weight(1f).height(height).clip(CircleShape).background(ink.slot).clickable(role = Role.Button) { ui.keypad = false; ui.typed = "" }, contentAlignment = Alignment.Center) {
                Label("Hide keypad", 18, ink.text, FontWeight.Bold, lines = 1)
            }
            EndCall(Modifier.weight(1f).height(height), actions::end)
        }
    }
}

@Composable
private fun SoundSheet(ui: CallUi, view: CallView, ink: CallInk, actions: CallActions) {
    val quiet = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .32f))
            .clickable(interactionSource = quiet, indication = null, onClickLabel = "Close") { ui.soundOpen = false })
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
            .background(ink.sheet).clickable(interactionSource = quiet, indication = null, onClick = {}).lowerInsets()
            .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 26.dp)) {
            Text("Where to hear the call", color = Color.White, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-0.03).em, style = MaterialTheme.typography.displayLarge, modifier = Modifier.padding(start = 20.dp, end = 12.dp, bottom = 16.dp).semantics { heading() })
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                view.sound.forEach { choice -> SoundRow(choice) { actions.sound(choice.id); ui.soundOpen = false } }
            }
        }
    }
}

@Composable
private fun SoundRow(choice: SoundChoice, onClick: () -> Unit) {
    val text = if (choice.selected) Color(0xFF0C2024) else Color.White
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(36.dp)).background(if (choice.selected) Color.White else Color.Transparent)
        .selectable(choice.selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Icon(painterResource(when (choice.kind) {
            SoundKind.Phone -> R.drawable.call_phone_fill
            SoundKind.Speaker, SoundKind.Other -> R.drawable.call_volume
            SoundKind.Wired, SoundKind.Bluetooth -> R.drawable.call_buds
        }), null, Modifier.size(25.dp), tint = text)
        Column(Modifier.weight(1f)) {
            Label(choice.title, 18, text, FontWeight.Bold, lines = 1)
            if (choice.detail.isNotBlank()) Label(choice.detail, 15, if (choice.selected) Color(0xFF4C6266) else Color(0xFFE6EEEF), lines = 1)
        }
    }
}
