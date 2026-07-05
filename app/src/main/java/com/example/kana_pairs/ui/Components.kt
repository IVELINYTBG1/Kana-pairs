package com.example.kana_pairs.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kana_pairs.domain.dayLabel
import com.example.kana_pairs.domain.monthLabel
import com.example.kana_pairs.ui.theme.Duo
import com.example.kana_pairs.ui.theme.HeatmapDark
import com.example.kana_pairs.ui.theme.HeatmapLight
import java.time.LocalDate
import kotlin.math.ceil

/**
 * Duolingo-style "3D" button: a flat face resting on a darker bottom edge;
 * pressing sinks the face onto the edge.
 */
@Composable
fun ChunkyButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Duo.Green,
    edgeColor: Color = Duo.GreenEdge,
    textColor: Color = Color.White,
    subLabel: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // D-pad devices (Google TV) need a visible focus ring since we suppress the ripple.
    val focused by interaction.collectIsFocusedAsState()
    val sink by animateDpAsState(if (pressed && enabled) 4.dp else 0.dp, tween(60), label = "press")
    val shape = RoundedCornerShape(14.dp)
    val face = if (enabled) color else MaterialTheme.colorScheme.surfaceVariant
    val edge = if (enabled) edgeColor else MaterialTheme.colorScheme.surfaceVariant
    val label = if (enabled) textColor else MaterialTheme.colorScheme.onSurfaceVariant

    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .padding(top = 4.dp)
                .clip(shape)
                .background(edge),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .offset(y = sink)
                .clip(shape)
                .background(face)
                .then(
                    if (focused) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, shape)
                    else Modifier,
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                )
                .padding(horizontal = 8.dp, vertical = if (subLabel == null) 14.dp else 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = label, maxLines = 1)
            if (subLabel != null) {
                Text(subLabel, fontSize = 11.sp, color = label.copy(alpha = 0.9f), maxLines = 1)
            }
        }
    }
}

/** Rounded, bordered surface — the app's standard content card. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(16.dp),
        content = content,
    )
}

/** Chunky rounded progress bar (Duolingo lesson-bar style). */
@Composable
fun FatProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = Duo.Green,
) {
    Box(
        modifier
            .height(14.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (progress > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(7.dp))
                    .background(color),
            )
        }
    }
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        Spacer(Modifier.size(4.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

/**
 * GitHub-style contribution heatmap of review activity. Weeks are columns
 * (Monday-first); the rightmost column is the current week. Tap a cell to see
 * its count.
 */
@Composable
fun Heatmap(counts: Map<Long, Int>, today: Long, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = if (dark) HeatmapDark else HeatmapLight
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var selected by remember { mutableStateOf<Long?>(null) }
    val maxCount = (counts.values.maxOrNull() ?: 0).coerceAtLeast(1)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cell = 11.dp
        val gap = 3.dp
        val weeks = ((maxWidth + gap) / (cell + gap)).toInt().coerceIn(8, 26)
        val todayRow = LocalDate.ofEpochDay(today).dayOfWeek.value - 1 // Monday = 0
        val startDay = today - todayRow - (weeks - 1) * 7L
        val topPad = 18.dp
        val cellPx = with(density) { cell.toPx() }
        val gapPx = with(density) { gap.toPx() }
        val colPx = cellPx + gapPx
        val topPx = with(density) { topPad.toPx() }
        val labelStyle = TextStyle(fontSize = 10.sp, color = labelColor)

        Column {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(topPad + cell * 7 + gap * 6)
                    .pointerInput(weeks, counts, today) {
                        detectTapGestures { pos ->
                            if (pos.y < topPx) return@detectTapGestures
                            val cIdx = (pos.x / colPx).toInt()
                            val rIdx = ((pos.y - topPx) / colPx).toInt()
                            if (cIdx in 0 until weeks && rIdx in 0..6) {
                                val day = startDay + cIdx * 7L + rIdx
                                if (day <= today) selected = if (selected == day) null else day
                            }
                        }
                    },
            ) {
                var prevMonth = ""
                for (cIdx in 0 until weeks) {
                    val colTopDay = startDay + cIdx * 7L
                    val month = monthLabel(colTopDay)
                    if (month != prevMonth) {
                        val layout = textMeasurer.measure(AnnotatedString(month), labelStyle)
                        val x = cIdx * colPx
                        if (x + layout.size.width <= size.width) {
                            drawText(layout, topLeft = Offset(x, 0f))
                        }
                        prevMonth = month
                    }
                    for (r in 0..6) {
                        val day = colTopDay + r
                        if (day > today) break
                        val n = counts[day] ?: 0
                        val level = if (n == 0) 0 else ceil(n * 4.0 / maxCount).toInt().coerceIn(1, 4)
                        val topLeft = Offset(cIdx * colPx, topPx + r * colPx)
                        drawRoundRect(palette[level], topLeft, Size(cellPx, cellPx), CornerRadius(3.dp.toPx()))
                        if (day == selected) {
                            drawRoundRect(
                                labelColor, topLeft, Size(cellPx, cellPx),
                                CornerRadius(3.dp.toPx()), style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val sel = selected
                Text(
                    if (sel != null) "${counts[sel] ?: 0} reviews · ${dayLabel(sel)}" else "",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                    modifier = Modifier.weight(1f),
                )
                Text("Less ", fontSize = 11.sp, color = labelColor)
                palette.forEach { c ->
                    Box(
                        Modifier
                            .padding(horizontal = 1.5.dp)
                            .size(10.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(c),
                    )
                }
                Text(" More", fontSize = 11.sp, color = labelColor)
            }
        }
    }
}
