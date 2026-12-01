package com.goreecloud.dialer

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun RecentInsightsPanel(insights: RecentInsights) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Call overview", style = MaterialTheme.typography.titleMedium)
            Text("Latest ${insights.total} accessible records, up to 150. Not lifetime totals.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Missed" to insights.missed, "Incoming" to insights.incoming, "Outgoing" to insights.outgoing).forEach { (label, count) ->
                    Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                            Text(count.toString(), style = MaterialTheme.typography.headlineSmall)
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
