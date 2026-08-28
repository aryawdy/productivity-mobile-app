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

data class ScreenTimeDay(val label: String, val totalMs: Long, val limitReached: Boolean)

private val ChartHeight = 80.dp
private val TrackHeight = 4.dp
private const val BAR_WIDTH_FRACTION = 0.5f

/**
 * One bar per day of screen time, auto-scaled to the tallest day in the
 * window. A thin track is always drawn so every day stays visible even
 * when there's no usage recorded for it yet.
 */
@Composable
fun WeeklyScreenTimeChart(
    days: List<ScreenTimeDay>,
    modifier: Modifier = Modifier
) {
    val maxMs = (days.maxOfOrNull { it.totalMs } ?: 0L).coerceAtLeast(1L)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val barColor = MaterialTheme.colorScheme.primary
    val overLimitColor = MaterialTheme.colorScheme.error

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

                if (day.totalMs > 0L) {
                    val barHeight = (size.height * (day.totalMs.toFloat() / maxMs))
                        .coerceAtLeast(trackHeightPx)
                    drawRoundRect(
                        color = if (day.limitReached) overLimitColor else barColor,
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
private fun WeeklyScreenTimeChartPreview() {
    WeeklyScreenTimeChart(
        days = listOf(
            ScreenTimeDay("Mon", 45 * 60_000L, false),
            ScreenTimeDay("Tue", 90 * 60_000L, false),
            ScreenTimeDay("Wed", 0L, false),
            ScreenTimeDay("Thu", 130 * 60_000L, true),
            ScreenTimeDay("Fri", 60 * 60_000L, false),
            ScreenTimeDay("Sat", 20 * 60_000L, false),
            ScreenTimeDay("Sun", 75 * 60_000L, false)
        )
    )
}

@Preview(showBackground = true)
@Composable
private fun WeeklyScreenTimeChartEmptyPreview() {
    WeeklyScreenTimeChart(
        days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            .map { ScreenTimeDay(it, 0L, false) }
    )
}
