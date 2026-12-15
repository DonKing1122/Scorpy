package com.scorpy.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * The Scorpy mark: a rounded "S" curve whose upper end turns into a scorpion stinger.
 * Drawn in a 100 x 100 virtual canvas so it scales cleanly from 20 dp to 160 dp.
 */
@Composable
fun ScorpyMark(
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    accent: Color = MaterialTheme.colorScheme.tertiary,
    contentDescription: String? = null,
) {
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }

    Canvas(modifier = modifier.then(semanticsModifier)) {
        val side = size.minDimension
        val originX = (size.width - side) / 2f
        val originY = (size.height - side) / 2f

        fun point(x: Float, y: Float) = Offset(originX + x / 100f * side, originY + y / 100f * side)

        val curve = Path().apply {
            moveTo(point(70f, 28f).x, point(70f, 28f).y)
            val c1 = point(62f, 16f)
            val c2 = point(42f, 18f)
            val c3 = point(34f, 33f)
            cubicTo(c1.x, c1.y, c2.x, c2.y, c3.x, c3.y)
            val c4 = point(27f, 47f)
            val c5 = point(40f, 52f)
            val c6 = point(52f, 58f)
            cubicTo(c4.x, c4.y, c5.x, c5.y, c6.x, c6.y)
            val c7 = point(65f, 64f)
            val c8 = point(66f, 78f)
            val c9 = point(50f, 82f)
            cubicTo(c7.x, c7.y, c8.x, c8.y, c9.x, c9.y)
            val c10 = point(40f, 84f)
            val c11 = point(30f, 80f)
            val c12 = point(25f, 72f)
            cubicTo(c10.x, c10.y, c11.x, c11.y, c12.x, c12.y)
        }
        drawPath(
            path = curve,
            color = tint,
            style = Stroke(
                width = 9f / 100f * side,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        val stingerStart = point(70f, 28f)
        val stingerEnd = point(79f, 21.4f)
        drawLine(
            color = accent,
            start = stingerStart,
            end = stingerEnd,
            strokeWidth = 7f / 100f * side,
            cap = StrokeCap.Round,
        )

        val tip = Path().apply {
            val top = point(82.5f, 15.2f)
            val right = point(86.2f, 18.9f)
            val bottom = point(82.5f, 22.6f)
            val left = point(78.8f, 18.9f)
            moveTo(top.x, top.y)
            lineTo(right.x, right.y)
            lineTo(bottom.x, bottom.y)
            lineTo(left.x, left.y)
            close()
        }
        drawPath(path = tip, color = accent)
    }
}
