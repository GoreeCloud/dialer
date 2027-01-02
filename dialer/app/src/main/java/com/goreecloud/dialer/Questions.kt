package com.goreecloud.dialer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One question with its answer, and the place in Dialer where it can be solved. */
internal class Question(val title: String, val answer: String, val button: String? = null, val go: MainActions.() -> Unit = {})

/** Drawn for Dialer, approved January 1, 2027. Every answer names what Dialer really does. */
internal val Questions = listOf(
    Question("Calls do not ring", "Dialer must be your phone app and may show notifications. Do Not Disturb and the volume keys also silence calls. Numbers under Quiet callers never ring.",
        "Check my settings") { page("") },
    Question("Names are missing", "Dialer shows a name when it may read your contacts, or when your family book is connected. A number that is saved in neither stays a number.",
        "What Dialer can see") { page("privacy") },
    Question("A photo looks blurry", "A small photo cannot be made sharper. Save a larger one in your contacts app. Or turn off Full-screen photos, then it stays small and clear.",
        "Open Look") { page("look") },
    Question("Someone is not under Favorites", "Open the person under People and press the star at the top. For someone who is only in your family book, set the star in that book.",
        "Open People") { tab("contacts") },
    Question("The widget shows a number, not a name", "Someone who is only in your family book stays a number there, because Dialer keeps that book encrypted while you do not use it. Names can also be turned off, under Look.",
        "Open Look") { page("look") },
    Question("I hear nothing during a call", "Press Speaker or Sound in the call and choose where to hear it. Earbuds or a car nearby may have taken the sound. The volume keys make it louder."),
    Question("How do I use another phone app?", "Press Change at the top of Settings and choose the other app. Your contacts and call history stay. You can come back at any time.",
        "Open Settings") { page("") },
)

/** The answers stand under their questions. One is open at a time, the most common one first. */
@Composable
internal fun QuestionsAndAnswers(actions: MainActions) {
    val paint = LocalPaint.current
    var open by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.padding(top = 4.dp)) {
        Questions.forEachIndexed { at, question ->
            val shown = at == open
            Row(Modifier.fillMaxWidth().heightIn(min = if (shown) 52.dp else 60.dp).clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button) { open = if (shown) -1 else at }
                .semantics { heading(); stateDescription = if (shown) "Answer shown" else "Answer hidden" }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                if (shown) Big(question.title, 21, paint.text, Modifier.weight(1f), 3)
                else Words(question.title, 17, paint.text, FontWeight.SemiBold, Modifier.weight(1f), lines = 3)
                Icon(painterResource(R.drawable.ui_chevron_down), null, Modifier.size(20.dp).rotate(if (shown) 180f else 0f), tint = if (shown) paint.brand else paint.soft)
            }
            if (shown) {
                Words(question.answer, 16, paint.soft, lines = 14)
                if (question.button != null) Box(Modifier.padding(top = 14.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(17.dp)).background(paint.chosen)
                    .clickable(role = Role.Button) { question.go(actions) }.padding(horizontal = 18.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Words(question.button, 16, paint.onChosen, FontWeight.Bold, lines = 2)
                }
                Box(Modifier.padding(top = 18.dp))
            }
            if (at < Questions.lastIndex) Line()
        }
    }
}
