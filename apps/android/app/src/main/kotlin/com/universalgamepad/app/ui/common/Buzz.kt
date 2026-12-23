package com.universalgamepad.app.ui.common

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator

private const val BUZZ_MS = 30L

/** One short buzz. Phones that cannot change strength get a shorter buzz instead. */
fun buzz(context: Context, strength: Int) {
    val vibrator = context.getSystemService(Vibrator::class.java) ?: return
    val percent = strength.coerceIn(1, 100)
    val effect = if (vibrator.hasAmplitudeControl()) {
        VibrationEffect.createOneShot(BUZZ_MS, (percent * 255 / 100).coerceAtLeast(1))
    } else {
        VibrationEffect.createOneShot((BUZZ_MS * percent / 100).coerceAtLeast(5), VibrationEffect.DEFAULT_AMPLITUDE)
    }
    vibrator.vibrate(effect)
}
