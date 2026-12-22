package com.universalgamepad.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.universalgamepad.app.layout.KEYBOARD_ROWS
import com.universalgamepad.app.layout.KeyDef

/** A PC-style keyboard. The caller draws each key, so it can type or just pick one. */
@Composable
fun Keyboard(modifier: Modifier = Modifier, key: @Composable (KeyDef, Modifier) -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        KEYBOARD_ROWS.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                row.forEach { def -> key(def, Modifier.weight(def.weight).fillMaxHeight()) }
            }
        }
    }
}
