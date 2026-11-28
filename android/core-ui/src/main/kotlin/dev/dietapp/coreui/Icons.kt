package dev.dietapp.coreui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/*
 * Icons are drawn as thin strokes instead of pulling in an icon library:
 * it keeps the APK small and every glyph has the same 1.5dp weight.
 */

private fun DrawScope.stroke() = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

/** A closed padlock: the app is locked. */
@Composable
fun LockIcon(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    val w = size.width
    drawRoundRect(color, Offset(w * 0.2f, w * 0.44f), Size(w * 0.6f, w * 0.4f), CornerRadius(w * 0.08f), style = stroke())
    val shackle = Path().apply {
        moveTo(w * 0.32f, w * 0.44f)
        lineTo(w * 0.32f, w * 0.32f)
        cubicTo(w * 0.32f, w * 0.1f, w * 0.68f, w * 0.1f, w * 0.68f, w * 0.32f)
        lineTo(w * 0.68f, w * 0.44f)
    }
    drawPath(shackle, color, style = stroke())
    drawLine(color, Offset(w * 0.5f, w * 0.57f), Offset(w * 0.5f, w * 0.69f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
}

@Composable
fun CalendarIcon(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    val w = size.width
    drawRoundRect(color, Offset(w * 0.18f, w * 0.23f), Size(w * 0.64f, w * 0.6f), CornerRadius(w * 0.09f), style = stroke())
    val marks = Path().apply {
        moveTo(w * 0.18f, w * 0.43f)
        lineTo(w * 0.82f, w * 0.43f)
        for (x in listOf(0.35f, 0.65f)) {
            moveTo(w * x, w * 0.15f)
            lineTo(w * x, w * 0.31f)
        }
    }
    drawPath(marks, color, style = stroke())
}

@Composable
fun CameraIcon(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    val w = size.width
    drawRoundRect(color, Offset(w * 0.1f, w * 0.26f), Size(w * 0.8f, w * 0.55f), CornerRadius(w * 0.1f), style = stroke())
    drawCircle(color, radius = w * 0.14f, center = Offset(w * 0.5f, w * 0.535f), style = stroke())
    drawLine(color, Offset(w * 0.34f, w * 0.26f), Offset(w * 0.4f, w * 0.17f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.4f, w * 0.17f), Offset(w * 0.6f, w * 0.17f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.6f, w * 0.17f), Offset(w * 0.66f, w * 0.26f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
}

@Composable
fun SendIcon(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    val w = size.width
    drawLine(color, Offset(w * 0.5f, w * 0.84f), Offset(w * 0.5f, w * 0.18f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    val head = Path().apply {
        moveTo(w * 0.24f, w * 0.44f)
        lineTo(w * 0.5f, w * 0.18f)
        lineTo(w * 0.76f, w * 0.44f)
    }
    drawPath(head, color, style = stroke())
}

/** Three dots for additional actions. */
@Composable
fun MoreIcon(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    val w = size.width
    for (i in 0..2) drawCircle(color, radius = 1.6.dp.toPx(), center = Offset(w * 0.5f, w * (0.25f + 0.25f * i)))
}

@Composable
fun BackIcon(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    val w = size.width
    val chevron = Path().apply {
        moveTo(w * 0.62f, w * 0.2f)
        lineTo(w * 0.32f, w * 0.5f)
        lineTo(w * 0.62f, w * 0.8f)
    }
    drawPath(chevron, color, style = stroke())
}

@Composable
fun ForwardIcon(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(20.dp)) {
    val w = size.width
    val path = Path().apply {
        moveTo(w * 0.4f, w * 0.27f)
        lineTo(w * 0.63f, w * 0.5f)
        lineTo(w * 0.4f, w * 0.73f)
    }
    drawPath(path, color, style = stroke())
}

/** A small chevron: down while a list is folded, up while it is open. */
@Composable
fun ChevronIcon(color: Color, up: Boolean, modifier: Modifier = Modifier) = Canvas(modifier.size(20.dp)) {
    val w = size.width
    val near = if (up) 0.62f else 0.38f
    val far = if (up) 0.38f else 0.62f
    val path = Path().apply {
        moveTo(w * 0.25f, w * near)
        lineTo(w * 0.5f, w * far)
        lineTo(w * 0.75f, w * near)
    }
    drawPath(path, color, style = stroke())
}

@Composable
fun CloseIcon(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    val w = size.width
    drawLine(color, Offset(w * 0.25f, w * 0.25f), Offset(w * 0.75f, w * 0.75f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.75f, w * 0.25f), Offset(w * 0.25f, w * 0.75f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
}
