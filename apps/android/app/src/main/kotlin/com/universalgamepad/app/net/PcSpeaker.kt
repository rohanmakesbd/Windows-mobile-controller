package com.universalgamepad.app.net

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64

/** Plays pieces of the PC's sound. Never blocks: sound that does not fit is dropped. */
class PcSpeaker {
    private var track: AudioTrack? = null
    private var format = 0 to 0

    @Synchronized
    fun play(sound: ServerMsg.Audio) {
        runCatching {
            if (track == null || format != (sound.rate to sound.channels)) {
                stop()
                track = newTrack(sound.rate, sound.channels).also { it.play() }
                format = sound.rate to sound.channels
            }
            val pcm = Base64.decode(sound.pcm, Base64.DEFAULT)
            track?.write(pcm, 0, pcm.size, AudioTrack.WRITE_NON_BLOCKING)
        }
    }

    @Synchronized
    fun stop() {
        track?.release()
        track = null
    }

    private fun newTrack(rate: Int, channels: Int): AudioTrack {
        val mask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val minimum = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setChannelMask(mask)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            // About 200 ms, to ride out Wi-Fi hiccups.
            .setBufferSizeInBytes(maxOf(minimum, rate * channels * 2 / 5))
            .build()
    }
}
