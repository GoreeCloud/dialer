package com.goreecloud.dialer

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Native Compose tiles; editing and call dispatch remain owned by DialerActivity. */
@Composable
internal fun DialerKeypad(assignedSlots: Set<Int>, onSpeedDial: (Int) -> Unit, onDigit: (String) -> Unit) {
    val keys = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to "")
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        keys.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (digit, letters) ->
                    val slot = digit.toIntOrNull()?.takeIf { it in assignedSlots }
                    val description = when {
                        digit == "0" -> "Zero. Long press for plus"
                        slot != null -> "$digit, $letters. Long press to load speed dial"
                        letters.isEmpty() -> digit
                        else -> "$digit, $letters"
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 62.dp)
                                .combinedClickable(
                                    role = Role.Button,
                                    onLongClickLabel = when {
                                        digit == "0" -> "Insert plus"
                                        slot != null -> "Load speed dial"
                                        else -> null
                                    },
                                    onLongClick = when {
                                        digit == "0" -> ({ onDigit("+") })
                                        slot != null -> ({ onSpeedDial(slot) })
                                        else -> null
                                    },
                                    onClick = { onDigit(digit) }
                                )
                                .semantics { contentDescription = description }
                                .padding(vertical = 5.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(digit, style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.clearAndSetSemantics {})
                            Text(letters.ifEmpty { " " }, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clearAndSetSemantics {})
                        }
                    }
                }
            }
        }
    }
}
