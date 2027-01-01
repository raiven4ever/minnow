package io.github.raiven4ever.minnow.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.raiven4ever.minnow.review.EvaluationCurve
import io.github.raiven4ever.minnow.review.EvaluationCurve.Knot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Node.Timeline() {
    val points = children("points")
    val active = number("active") - 1
    val accent = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.surface
    val select by rememberUpdatedState<(Int) -> Unit> { send(it + 1) }
    val shape = RoundedCornerShape(8.dp)
    if (points.isEmpty()) return
    if (flag("chart")) {
        val values = points.map { it.fraction("value", Float.NaN).toDouble() }
        val runs = remember(values) { EvaluationCurve.runs(values.toDoubleArray()) }
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(if (flag("strip")) 52.dp else 78.dp).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { contentDescription = text() }
            .pointerInput(points.size) {
                detectTapGestures { hit ->
                    select((hit.x / size.width * points.size).toInt().coerceIn(points.indices))
                }
            }) {
            val width = size.width / points.size
            runs.forEach { drawChances(it, width) }
            drawLine(Color(0x66919a92), Offset(0f, center.y), Offset(size.width, center.y))
            points.forEachIndexed { index, item ->
                if (item.flag("mark") && values[index].isFinite()) {
                    val y = size.height * (1f - values[index].toFloat())
                    val point = Offset((index + .5f) * width, y.coerceIn(5.dp.toPx(), size.height - 5.dp.toPx()))
                    drawCircle(Color.White, 4.dp.toPx(), point)
                    drawCircle(item.tintForGraph(), 3.dp.toPx(), point)
                }
            }
            if (active in points.indices) {
                val x = (active + .5f) * width
                drawLine(Color(0xffcb9120), Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
            }
        }
    }
    if (!flag("strip")) return
    val state = rememberLazyListState()
    LaunchedEffect(active, points.size) {
        if (active in points.indices) state.scrollToItem((active - 1).coerceAtLeast(0))
    }
    LazyRow(Modifier.fillMaxWidth(), state, contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        items(points.size) { index ->
            val item = points[index]
            val current = index == active
            Box(Modifier.clip(shape).background(if (current) accent else Color.Transparent)
                .clickable { select(index) }.semantics { selected = current }
                .heightIn(min = 44.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(item.text(), fontSize = 15.sp, color = if (current) paper else item.tint())
            }
        }
    }
}

private fun Node.tintForGraph() = when (text("color")) {
    "error" -> Color(0xffcc4436)
    "green" -> Color(0xff399263)
    else -> Color(0xffd7891c)
}

private fun DrawScope.drawChances(run: List<Knot>, width: Float) {
    fun y(value: Double) = size.height * (1f - value.toFloat())
    val left = run.first().index() * width
    val right = (run.last().index() + 1) * width
    val black = Color(0xff36433d)
    drawRect(black, Offset(left, 0f), Size(right - left, size.height))
    val curve = Path().apply {
        moveTo(left, y(run.first().value()))
        lineTo(left + width / 2, y(run.first().value()))
        for (i in 1 until run.size) {
            val x = (run[i].index() + .5f) * width
            cubicTo(x - width * 2 / 3, y(run[i - 1].outgoing()),
                x - width / 3, y(run[i].incoming()), x, y(run[i].value()))
        }
        lineTo(right, y(run.last().value()))
    }
    val area = Path().apply {
        addPath(curve)
        lineTo(right, size.height)
        lineTo(left, size.height)
        close()
    }
    drawPath(area, Color(0xfffdfefa))
    drawPath(curve, Color(0xff8a9c90), style = Stroke(1.dp.toPx()))
}
