package app.buzzy.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.SubdirectoryArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.buzzy.PatternCatalog
import app.buzzy.PatternId

/**
 * A tiny waveform of a vibration pattern. The shape of each pattern is the fastest way for
 * someone to recognise it, so it replaces generic icons at the end of rule rows.
 */
@Composable
internal fun PatternWaveform(
    pattern: PatternId,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val samples = remember(pattern) {
        if (pattern == PatternId.OFF) emptyList() else PatternCatalog.samples(pattern)
    }
    Canvas(modifier) {
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f),
        )

        val horizontalPadding = 4.dp.toPx()
        val verticalPadding = 5.dp.toPx()
        if (samples.isEmpty()) {
            drawLine(
                color = color.copy(alpha = 0.45f),
                start = Offset(size.width * 0.22f, size.height / 2f),
                end = Offset(size.width * 0.78f, size.height / 2f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            return@Canvas
        }

        val width = (size.width - horizontalPadding * 2).coerceAtLeast(1f)
        val height = (size.height - verticalPadding * 2).coerceAtLeast(1f)
        val totalMillis = samples.last().atMillis.toFloat().coerceAtLeast(1f)
        val path = Path()
        samples.forEachIndexed { index, sample ->
            val x = horizontalPadding + width * (sample.atMillis / totalMillis)
            val y = verticalPadding +
                height * (1f - (sample.position / 100f).coerceIn(0f, 1f))
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

/** Waveform preview for a rule, with explicit visuals for "Off" and "Use app rule". */
@Composable
internal fun PatternPreview(
    pattern: PatternId?,
    modifier: Modifier = Modifier,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    when (pattern) {
        null -> {
            Box(
                modifier = modifier
                    .clip(CircleShape)
                    .background(trackColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.SubdirectoryArrowLeft,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        PatternId.OFF -> {
            Box(
                modifier = modifier
                    .clip(CircleShape)
                    .background(trackColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        else -> PatternWaveform(
            pattern = pattern,
            modifier = modifier,
            trackColor = trackColor,
        )
    }
}
