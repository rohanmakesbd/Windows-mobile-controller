package com.universalgamepad.app.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.universalgamepad.app.layout.ControlStyle

fun ButtonIcon.toImageVector(): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            stroke = SolidColor(Color.Black), // replaced by the Icon tint
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()

/** What a button shows: the chosen picture, otherwise its text. */
@Composable
fun ControlFace(style: ControlStyle, color: Color = Color.White, modifier: Modifier = Modifier) {
    val icon = buttonIcon(style.icon)
    if (icon == null) {
        Text(style.label, color = color, modifier = modifier)
    } else {
        val image = remember(icon.id) { icon.toImageVector() }
        Icon(
            image,
            contentDescription = style.label,
            tint = color,
            modifier = modifier.size((minOf(style.width, style.height) * 0.65f).dp),
        )
    }
}
