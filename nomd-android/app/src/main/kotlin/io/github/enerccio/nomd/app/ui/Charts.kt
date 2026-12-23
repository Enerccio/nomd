package io.github.enerccio.nomd.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.core.Format
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** A day's value on a chart; [flagged]: outside its range. */
data class ChartPoint(val day: LocalDate, val value: Double, val flagged: Boolean = false)

/** The round steps of an axis over the values: about five of them. */
internal fun ticks(low: Double, high: Double): List<Double> {
    val span = (high - low).takeIf { it > 0 } ?: maxOf(abs(high), 1.0)
    val raw = span / 5
    val power = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * power >= raw * 0.999 } * power
    val first = floor(low / step)
    val last = ceil(high / step)
    return (first.toLong()..maxOf(last, first + 1).toLong()).map { it * step }
}

/**
 * Values by day: [bars] from zero, a [line] and [dots], with dashed [limits]. A finger on it reads a day: [describe] says its values over
 * the chart.
 */
@Composable
fun DayChart(
    bars: List<ChartPoint> = emptyList(),
    line: List<ChartPoint> = emptyList(),
    dots: List<ChartPoint> = emptyList(),
    limits: List<Double> = emptyList(),
    color: Color = MaterialTheme.colorScheme.primary,
    dotColor: Color = color,
    height: Dp = 200.dp,
    describe: (LocalDate) -> String,
) {
    val all = remember(bars, line, dots) { (bars + line + dots).sortedBy { it.day } }
    if (all.isEmpty()) return
    val first = all.first().day.toEpochDay()
    val days = all.last().day.toEpochDay() - first
    val steps = remember(all, limits) {
        val values = all.map { it.value } + limits
        ticks(if (bars.isNotEmpty()) 0.0 else values.min(), values.max())
    }
    var read by remember(all) { mutableStateOf<LocalDate?>(null) }
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.digits.copy(color = secondary)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = LocalMeaning.current.tile
    val wrong = MaterialTheme.colorScheme.error
    val dateFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), if (days > 200) "MMMyyyy" else "dMMM"), Locale.getDefault()) }
    val summary = describe(all.last().day)
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(read?.let(describe) ?: " ", style = MaterialTheme.typography.labelLarge.digits, maxLines = 1)
        Canvas(
            Modifier.fillMaxWidth().height(height).semantics { contentDescription = summary }.pointerInput(all) {
                awaitEachGesture {
                    val down = awaitFirstDown()

                    fun at(x: Float) {
                        val left = CHART_LEFT.toPx()
                        val day = first + ((x - left) / (size.width - left) * (days + 1) - 0.5f)
                        read = all.minBy { abs(it.day.toEpochDay() - day) }.day
                    }
                    at(down.position.x)
                    horizontalDrag(down.id) {
                        at(it.position.x)
                        it.consume()
                    }
                }
            },
        ) {
            val left = CHART_LEFT.toPx()
            val bottom = size.height - 20.dp.toPx()
            val top = 6.dp.toPx()
            val slot = (size.width - left) / (days + 1)
            fun x(day: LocalDate) = left + (day.toEpochDay() - first + 0.5f) * slot
            fun y(value: Double) = (bottom - (value - steps.first()) / (steps.last() - steps.first()) * (bottom - top)).toFloat()
            steps.forEach { step ->
                drawLine(grid, Offset(left, y(step)), Offset(size.width, y(step)), 1.dp.toPx())
                val text = measurer.measure(Format.number(step, if (steps.last() - steps.first() < 4) 2 else 0), label)
                drawText(text, topLeft = Offset(left - 6.dp.toPx() - text.size.width, y(step) - text.size.height / 2))
            }
            val marks = if (days == 0L) 1 else minOf(4, days.toInt() + 1)
            repeat(marks) { index ->
                val day = LocalDate.ofEpochDay(first + if (marks == 1) 0 else days * index / (marks - 1))
                val text = measurer.measure(day.format(dateFormat), label)
                drawText(text, topLeft = Offset((x(day) - text.size.width / 2).coerceIn(left, size.width - text.size.width), bottom + 4.dp.toPx()))
            }
            val width = (slot - minOf(2.dp.toPx(), slot / 4)).coerceIn(1f, 28.dp.toPx())
            val round = CornerRadius(minOf(4.dp.toPx(), width / 2))
            bars.filter { it.value > 0 }.forEach { point ->
                val shape = Path().apply {
                    addRoundRect(RoundRect(Rect(x(point.day) - width / 2, y(point.value), x(point.day) + width / 2, bottom), topLeft = round, topRight = round))
                }
                drawPath(shape, color.copy(alpha = if (read == null || read == point.day) 1f else 0.45f))
            }
            limits.forEach { drawLine(label.color, Offset(left, y(it)), Offset(size.width, y(it)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))) }
            if (bars.isEmpty()) read?.let { drawLine(label.color, Offset(x(it), top), Offset(x(it), bottom), 1.dp.toPx()) }
            if (line.size > 1) drawPath(Path().apply {
                line.forEachIndexed { index, point -> if (index == 0) moveTo(x(point.day), y(point.value)) else lineTo(x(point.day), y(point.value)) }
            }, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            dots.forEach {
                drawCircle(surface, 5.5.dp.toPx(), Offset(x(it.day), y(it.value)))
                drawCircle(if (it.flagged) wrong else dotColor, 4.dp.toPx(), Offset(x(it.day), y(it.value)))
            }
        }
    }
}

private val CHART_LEFT = 44.dp

/** What a color of a chart stands for. */
@Composable
fun Legend(vararg names: Pair<Color, String>) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), Arrangement.spacedBy(16.dp)) {
        names.forEach { (color, name) ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Text(name, style = MaterialTheme.typography.labelMedium, color = secondary)
            }
        }
    }
}

/** One of a few choices in a row. */
@Composable
fun <V> Segments(options: List<Pair<V, String>>, value: V, modifier: Modifier = Modifier, onPick: (V) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (option, name) ->
            SegmentedButton(option == value, { onPick(option) }, SegmentedButtonDefaults.itemShape(index, options.size), icon = {}) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
