package com.universalgamepad.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.universalgamepad.app.layout.ControlStyle
import com.universalgamepad.app.layout.buttonIcon

/** What a control shows: its chosen picture, or else its text. */
@Composable
fun ControlFace(style: ControlStyle, modifier: Modifier = Modifier, color: Color = Color.White) {
    val icon = buttonIcon(style.icon)
    if (icon == null) {
        Text(style.label, color = color, modifier = modifier)
    } else {
        IconDrawing(icon.path, color, modifier.fillMaxSize())
    }
}

/** Draws a 24 x 24 path in the middle of the space, at 60% of its shorter side. */
@Composable
fun IconDrawing(pathData: String, color: Color, modifier: Modifier) {
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier) {
        val side = size.minDimension * 0.6f
        translate((size.width - side) / 2f, (size.height - side) / 2f) {
            scale(side / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(path, color, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
