package com.goreecloud.dialer

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

internal data class SetupView(val step: SetupStep, val steps: List<SetupStep>, val phoneApp: Boolean, val access: List<AccessLine>)

private val SetupSoft = Color(0xFFD6F1F4)

/** Where the two phones stand in a step. They move closer with each one, and end as one. */
private class Stand(val x: Float, val y: Float, val turn: Float, val backX: Float, val backY: Float, val backTurn: Float)
private fun stand(step: SetupStep) = when (step) {
    SetupStep.Hello -> Stand(262f, 250f, 12f, 112f, 218f, -15f)
    SetupStep.PhoneApp -> Stand(200f, 236f, 5f, 20f, 150f, -24f)
    SetupStep.Access -> Stand(330f, 92f, 16f, 158f, 4f, -14f)
    SetupStep.Ready -> Stand(196f, 270f, 0f, 196f, 270f, 0f)
}

/** The first minute with Dialer, in one continuous picture. No step is needed to make a call. */
@Composable
internal fun SetupScreen(view: SetupView, actions: MainActions, darkIcons: (Boolean) -> Unit = {}) {
    LaunchedEffect(Unit) { darkIcons(false) }
    val system = LocalDensity.current
    val above = LocalAbove.current
    val below = LocalBelow.current
    CompositionLocalProvider(LocalDensity provides Density(system.density, system.fontScale.coerceAtMost(1.7f))) {
        Box(Modifier.fillMaxSize().background(Phones.Teal).testTag("setup")) {
            Scene(view.step)
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Phones.Teal.copy(alpha = 0f), 1f to Phones.Teal, endY = with(system) { 40.dp.toPx() }))
                    .padding(start = 24.dp, end = 24.dp, top = 44.dp, bottom = 26.dp + below), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                        when (view.step) {
                            SetupStep.Hello -> { Say("Hello.", "This is Dialer. It makes your calls, remembers who called, and keeps it all on your phone.", 66); Main("Start", actions::setupNext) }
                            SetupStep.PhoneApp -> {
                                Say("Let calls\nring here", if (view.phoneApp) "Dialer is your phone app. You can change it back at any time." else "Android asks you once. You can change it back at any time.", 45)
                                if (view.phoneApp) Main("Continue", actions::setupNext) else {
                                    Main("Make Dialer my phone app", actions::phoneApp)
                                    Box(Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = actions::setupNext),
                                        contentAlignment = Alignment.Center) { Words("Not now", 17, Color.White, FontWeight.SemiBold) }
                                }
                            }
                            SetupStep.Access -> {
                                Say("Who may\nDialer know?", "Each one is your choice. Nothing leaves this phone.", 45)
                                view.access.forEachIndexed { at, line -> Permission(line, at < view.access.lastIndex, actions) }
                                Spacer(Modifier.height(22.dp))
                                Main("Continue", actions::setupNext)
                            }
                            SetupStep.Ready -> { Say("You’re ready", "Dialer shows you two useful things the first time you use the keypad.", 45); Main("Open Dialer", actions::setupNext) }
                        }
                        val at = view.steps.indexOf(view.step)
                        Row(Modifier.fillMaxWidth().padding(top = 26.dp).semantics { contentDescription = "Step ${at + 1} of ${view.steps.size}" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            view.steps.indices.forEach { Spacer(Modifier.weight(1f).height(5.dp).background(if (it <= at) Phones.Amber else Color.White.copy(alpha = .28f), CircleShape)) }
                        }
                    }
                }
            }
            // Keeps the clock readable over the amber phone, and ends without an edge.
            if (above > 0.dp) Box(Modifier.fillMaxWidth().height(above + 28.dp).background(Brush.verticalGradient(
                0f to Phones.Teal.copy(alpha = .7f), above / (above + 28.dp) to Phones.Teal.copy(alpha = .6f), 1f to Phones.Teal.copy(alpha = 0f))))
        }
    }
}

@Composable
private fun Scene(step: SetupStep) {
    val to = stand(step)
    val still = remember { !android.animation.ValueAnimator.areAnimatorsEnabled() }
    @Composable fun go(value: Float) = animateFloatAsState(value, if (still) snap() else tween(620, easing = FastOutSlowInEasing), label = "phones").value
    val x = go(to.x); val y = go(to.y); val turn = go(to.turn)
    val backX = go(to.backX); val backY = go(to.backY); val backTurn = go(to.backTurn)
    val veil = go(if (step == SetupStep.Access) 1f else 0f)
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        // The drawing is 390 wide. On a wide screen it grows a little and stays in the middle.
        val unit = (size.width / 390f).coerceAtMost(size.height / 700f).coerceAtLeast(density * .8f)
        val left = (size.width - 390f * unit) / 2
        fun place(px: Float, py: Float) = Offset(left + px * unit, py * unit)
        with(Phones) {
            back(place(backX, backY), backTurn, 3.5f * unit)
            front(place(x, y), turn, 3.5f * unit, Phones.Teal, if (step == SetupStep.PhoneApp) Phones.Screen else Phones.White) { face(step) }
        }
        // The step with the list needs the room: there the phones sink into the color, as drawn.
        if (veil > 0f) drawRect(Brush.verticalGradient(0f to Phones.Teal.copy(alpha = 0f), 1f to Phones.Teal.copy(alpha = veil), startY = 150f * unit, endY = 240f * unit))
    }
}

private fun DrawScope.face(step: SetupStep) = with(Phones) {
    when (step) {
        SetupStep.Hello, SetupStep.Access -> callButton(6.3f)
        SetupStep.PhoneApp -> ringing()
        SetupStep.Ready -> tick(2.3f)
    }
}

@Composable
private fun Say(title: String, text: String, size: Int) {
    Big(title, size, Color.White, lines = 3)
    Words(text, 18, SetupSoft, modifier = Modifier.padding(top = 14.dp, bottom = 26.dp), lines = 8)
}

@Composable
private fun Main(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(23.dp)).background(Color.White).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { Words(text, 18, Phones.Screen, FontWeight.Bold, lines = 2) }
}

@Composable
private fun Permission(line: AccessLine, divided: Boolean, actions: MainActions) {
    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(painterResource(line.icon), null, Modifier.size(24.dp), tint = Color(0xFF8BE7F1))
        Column(Modifier.weight(1f)) {
            Words(line.title, 18, Color.White, FontWeight.SemiBold, lines = 2)
            Words(line.detail, 15, SetupSoft, lines = 3)
        }
        if (line.allowed) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(R.drawable.ui_check), null, Modifier.size(20.dp), tint = Color(0xFFFFD27A))
            Words("Allowed", 15, Color(0xFFFFD27A), FontWeight.Bold)
        } else Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .17f))
            .clickable(role = Role.Button) { actions.allow(line.id) }.semantics { contentDescription = "Allow ${line.title}" }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Words("Allow", 16, Color.White, FontWeight.Bold, Modifier.clearAndSetSemantics {})
        }
    }
    if (divided) HorizontalDivider(color = Color.White.copy(alpha = .2f))
}
