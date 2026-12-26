package com.universalgamepad.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.universalgamepad.app.layout.iconCaption

/** What a control shows: its chosen picture, or else its text. */
@Composable
fun ControlFace(style: ControlStyle, modifier: Modifier = Modifier, color: Color = Color.White) {
    val icon = buttonIcon(style.icon)
    if (icon == null) {
        Text(style.label, color = color, modifier = modifier)
    } else {
        val caption = iconCaption(style.label, style.icon)
        if (caption == null) {
            IconDrawing(icon.path, color, modifier.fillMaxSize())
        } else {
            // Round buttons are narrow near the bottom, so the name stays off the edge.
            Column(
                modifier = modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconDrawing(icon.path, color, Modifier.fillMaxWidth().weight(1f), fill = 0.85f)
                Text(
                    caption,
                    color = color,
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    textAlign = TextAlign.Center,
                    maxLines = if (style.height >= 64f) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (style.height >= 56f) Spacer(Modifier.height(4.dp))
            }
        }
    }
}

/** Draws a 24 x 24 path in the middle of the space, at [fill] of its shorter side. */
@Composable
fun IconDrawing(pathData: String, color: Color, modifier: Modifier, fill: Float = 0.6f) {
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier) {
        val side = size.minDimension * fill
        translate((size.width - side) / 2f, (size.height - side) / 2f) {
            scale(side / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(path, color, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
