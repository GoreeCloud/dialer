package com.goreecloud.dialer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Settings, When someone calls. The picture is a drawing made for this page, not a real person. */
@Composable
internal fun CallLookPage(look: CallLook, onChange: () -> Unit) {
    var full by remember { mutableStateOf(look.fullPhoto) }
    var locked by remember { mutableStateOf(look.showWhenLocked) }
    Column(Modifier.fillMaxWidth()) {
        Text("When someone calls", Modifier.semantics { heading() }, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold,
            letterSpacing = (-0.03).em, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.displayLarge)
        Box(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), contentAlignment = Alignment.Center) { Preview(full) }
        Choice("Full-screen photo", "No photo? Their color fills it", full) { full = it; look.fullPhoto = it; onChange() }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Choice("Show who it is when locked", "Anyone near your phone can see it", locked) { locked = it; look.showWhenLocked = it; onChange() }
    }
}

@Composable
private fun Preview(full: Boolean) {
    val dark = isSystemInDarkTheme()
    val plum = PersonTint.Plum
    Box(Modifier.width(150.dp).height(300.dp).clip(RoundedCornerShape(26.dp)).background(Color(if (dark) plum.dark else plum.light))) {
        if (full) {
            Image(painterResource(R.drawable.call_preview), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp).background(Brush.verticalGradient(
                0f to Color.Transparent, .4f to Color.Black.copy(alpha = .66f), 1f to Color.Black.copy(alpha = .84f))))
        } else {
            Image(painterResource(R.drawable.call_preview), null, Modifier.align(Alignment.Center).size(72.dp).clip(CircleShape),
                contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        }
        val text = if (full || dark) Color.White else Color(0xFF202020)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp)) {
            Text("June", fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = text, maxLines = 1,
                style = MaterialTheme.typography.displayLarge)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.size(32.dp).background(Color(0xFFC62D24), CircleShape))
                Box(Modifier.size(32.dp).background(Color(0xFF16794F), CircleShape))
            }
        }
    }
}

@Composable
private fun Choice(title: String, detail: String, on: Boolean, change: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).toggleable(on, role = Role.Switch, onValueChange = change).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            Text(detail, fontSize = 14.sp, lineHeight = 19.sp, color = colors.onSurfaceVariant)
        }
        Box(Modifier.width(58.dp).height(34.dp).background(if (on) colors.primary else colors.onSurfaceVariant, RoundedCornerShape(17.dp)).padding(4.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Spacer(Modifier.size(26.dp).background(if (on) colors.onPrimary else colors.background, CircleShape))
        }
    }
}
