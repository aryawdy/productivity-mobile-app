package com.example.productivityapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

private val RingDiameter = 180.dp
private val RingStrokeWidth = 14.dp

/**
 * Circular ring showing today's usage against the daily limit, with the
 * elapsed / limit time centered inside the ring itself.
 */
@Composable
fun UsageProgressBar(
    currentMs: Long,
    limitMs: Long,
    modifier: Modifier = Modifier
) {
    val fraction = if (limitMs > 0) {
        (currentMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val progressColor = if (fraction >= 1f) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = modifier.size(RingDiameter),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(RingDiameter)) {
            val strokeWidthPx = RingStrokeWidth.toPx()
            val diameter = size.minDimension - strokeWidthPx
            val topLeft = Offset(
                x = (size.width - diameter) / 2f,
                y = (size.height - diameter) / 2f
            )
            val arcSize = Size(diameter, diameter)

            // Background track (full circle)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
            )

            // Filled portion representing progress toward the limit
            if (fraction > 0f) {
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )
            }
        }

        // Timer text, centered inside the ring
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatDuration(currentMs),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "of ${formatDuration(limitMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalMinutes = ms / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return "${hours}h ${minutes.toString().padStart(2, '0')}m"
}

// ---- Previews ----

@Preview(showBackground = true)
@Composable
private fun UsageProgressBarEmptyPreview() {
    UsageProgressBar(currentMs = 0L, limitMs = 15 * 60_000L)
}

@Preview(showBackground = true)
@Composable
private fun UsageProgressBarPartialPreview() {
    UsageProgressBar(currentMs = 40 * 60_000L, limitMs = 60 * 60_000L)
}

@Preview(showBackground = true)
@Composable
private fun UsageProgressBarAtLimitPreview() {
    UsageProgressBar(currentMs = 60 * 60_000L, limitMs = 60 * 60_000L)
}