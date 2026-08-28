package com.example.productivityapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

data class CompletionDay(val label: String, val fraction: Float)

private val ChartHeight = 80.dp
private val TrackHeight = 4.dp
private const val BAR_WIDTH_FRACTION = 0.5f

/**
 * One bar per day showing the fraction of habits completed that day.
 * Mirrors WeeklyScreenTimeChart's layout so the two charts read as one
 * visual family, but uses the tertiary theme color to stay distinct.
 */
@Composable
fun WeeklyCompletionChart(
    days: List<CompletionDay>,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val barColor = MaterialTheme.colorScheme.tertiary

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(ChartHeight)
        ) {
            val columnWidth = size.width / days.size
            val barWidth = columnWidth * BAR_WIDTH_FRACTION
            val trackHeightPx = TrackHeight.toPx()

            days.forEachIndexed { index, day ->
                val left = columnWidth * index + (columnWidth - barWidth) / 2f

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, size.height - trackHeightPx),
                    size = Size(barWidth, trackHeightPx),
                    cornerRadius = CornerRadius(trackHeightPx / 2f)
                )

                val fraction = day.fraction.coerceIn(0f, 1f)
                if (fraction > 0f) {
                    val barHeight = (size.height * fraction).coerceAtLeast(trackHeightPx)
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            days.forEach { day ->
                Text(
                    text = day.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// ---- Previews ----

@Preview(showBackground = true)
@Composable
private fun WeeklyCompletionChartPreview() {
    WeeklyCompletionChart(
        days = listOf(
            CompletionDay("Mon", 1f),
            CompletionDay("Tue", 0.5f),
            CompletionDay("Wed", 0f),
            CompletionDay("Thu", 0.75f),
            CompletionDay("Fri", 1f),
            CompletionDay("Sat", 0.25f),
            CompletionDay("Sun", 1f)
        )
    )
}

@Preview(showBackground = true)
@Composable
private fun WeeklyCompletionChartEmptyPreview() {
    WeeklyCompletionChart(
        days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            .map { CompletionDay(it, 0f) }
    )
}
