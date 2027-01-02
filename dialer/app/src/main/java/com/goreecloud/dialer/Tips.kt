package com.goreecloud.dialer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

private val TipBack = Color(0xFFFFB938)
private val TipInk = Color(0xFF2B1C00)

/**
 * One tip, pointing at the real key or field. Everything else is darkened and waits until it is read or left.
 * [target] is where that key or field stands, in the window.
 */
@Composable
internal fun Tip(number: Int, person: String?, target: Rect?, actions: MainActions) {
    if (target == null) return
    val title = when { number == 2 -> "Spell a name"; person != null -> "Hold 2 for $person"; else -> "Hold 2 for someone" }
    val text = when {
        number == 2 -> "Press 6 6 7 for N, O, R. Dialer finds Nora before you finish."
        person != null -> "Their number comes up, ready to call. Keys 2 to 9 can each have someone."
        else -> "Choose who in Settings, under Speed dial. Then holding the key brings up their number, ready to call."
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val hole = target.translate(-origin.x, -origin.y)
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }.pointerInput(Unit) { detectTapGestures { } }.testTag("tip")
        .semantics { paneTitle = title }) {
        val spread = with(LocalDensity.current) { 4.dp.toPx() }
        val clock = LocalAbove.current
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            drawRect(Color(0xFF021418).copy(alpha = .56f))
            val round = CornerRadius(20.dp.toPx())
            drawRoundRect(Color.Black, hole.topLeft, hole.size, round, blendMode = BlendMode.Clear)
            drawRoundRect(TipBack, hole.topLeft - Offset(spread / 2, spread / 2), Size(hole.width + spread, hole.height + spread), round, style = Stroke(spread))
        }
        // Above the key as drawn, below the field. Without room above, it takes the side that has more.
        Layout({
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().testTag("tip-bubble").clip(RoundedCornerShape(28.dp)).background(TipBack).verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 12.dp, top = 20.dp, bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Big(title, 24, TipInk, Modifier.padding(end = 8.dp), 3)
                Words(text, 16, TipInk, FontWeight.Medium, Modifier.padding(top = 8.dp, bottom = 4.dp, end = 8.dp), lines = 9)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Words("$number of 2", 14, TipInk, FontWeight.SemiBold)
                    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = actions::nextTip).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center) { Words(if (number == 1) "Next" else "Got it", 17, TipInk, FontWeight.Bold) }
                }
            }
            Canvas(Modifier.testTag("tip-pointer")) {
                val side = 24.dp.toPx()
                rotate(45f) { drawRoundRect(TipBack, Offset(center.x - side / 2, center.y - side / 2), Size(side, side), CornerRadius(5.dp.toPx())) }
            }
        }, Modifier.fillMaxSize()) { parts, limits ->
            val edge = 20.dp.roundToPx(); val gap = 20.dp.roundToPx(); val arrow = 34.dp.roundToPx()
            val over = hole.top.toInt() - gap - clock.roundToPx(); val under = limits.maxHeight - hole.bottom.toInt() - gap
            val bubble = parts[0].measure(Constraints(maxWidth = limits.maxWidth - 2 * edge, maxHeight = (maxOf(over, under) - 8.dp.roundToPx()).coerceAtLeast(1)))
            val up = bubble.height <= over - 8.dp.roundToPx() || over > under
            val point = parts[1].measure(Constraints.fixed(arrow, arrow))
            val x = (hole.center.x.toInt() - bubble.width / 2).coerceIn(edge, maxOf(edge, limits.maxWidth - edge - bubble.width))
            val y = if (up) hole.top.toInt() - gap - bubble.height else hole.bottom.toInt() + gap
            layout(limits.maxWidth, limits.maxHeight) {
                val aim = hole.center.x.toInt().coerceIn(x + 40.dp.roundToPx(), maxOf(x + 40.dp.roundToPx(), x + bubble.width - 40.dp.roundToPx()))
                point.place(aim - arrow / 2, (if (up) y + bubble.height - 5.dp.roundToPx() else y + 5.dp.roundToPx()) - arrow / 2)
                bubble.place(x, y)
            }
        }
    }
}
