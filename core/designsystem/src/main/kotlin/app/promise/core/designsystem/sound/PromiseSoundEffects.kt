package app.promise.core.designsystem.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.sin

enum class PromiseSoundCue {
    TASK_COMPLETE,
    RANK_UP,
    ACHIEVEMENT_UNLOCKED,
    PROJECT_CLEARED,
    WEEKLY_CHEST,
    TIMER_COMPLETE,
    SUPER_STREAK,
    ROUTINE_MILESTONE,
}

interface PromiseSoundPlayer {
    fun play(cue: PromiseSoundCue)
}

object NoOpPromiseSoundPlayer : PromiseSoundPlayer {
    override fun play(cue: PromiseSoundCue) = Unit
}

/**
 * Pure Android API 26+ PCM chime synthesizer (zero external audio assets, zero crashes in JVM/muted mode).
 * Uses a single process-wide daemon executor and generation token so rapid taps never leak threads
 * or queue up stale chimes.
 */
class AndroidSynthesizedSoundPlayer : PromiseSoundPlayer {
    private val sampleRate = 44_100
    private val playGeneration = AtomicLong(0L)

    override fun play(cue: PromiseSoundCue) {
        val notes = when (cue) {
            PromiseSoundCue.TASK_COMPLETE -> listOf(659.25 to 85, 880.0 to 110)
            PromiseSoundCue.RANK_UP -> listOf(523.25 to 90, 659.25 to 90, 783.99 to 95, 1046.50 to 170)
            PromiseSoundCue.ACHIEVEMENT_UNLOCKED -> listOf(783.99 to 85, 987.77 to 90, 1174.66 to 150)
            PromiseSoundCue.PROJECT_CLEARED -> listOf(659.25 to 85, 830.61 to 85, 987.77 to 90, 1318.51 to 165)
            PromiseSoundCue.WEEKLY_CHEST -> listOf(587.33 to 85, 739.99 to 85, 880.0 to 90, 1174.66 to 170)
            PromiseSoundCue.TIMER_COMPLETE -> listOf(587.33 to 110, 880.0 to 110, 1174.66 to 220)
            PromiseSoundCue.SUPER_STREAK -> listOf(523.25 to 80, 783.99 to 85, 987.77 to 95, 1318.51 to 180)
            PromiseSoundCue.ROUTINE_MILESTONE -> listOf(659.25 to 90, 783.99 to 90, 1046.50 to 165)
        }
        val gen = playGeneration.incrementAndGet()
        runCatching {
            sharedExecutor.execute {
                if (playGeneration.get() != gen) return@execute
                playNotes(notes, gen)
            }
        }
    }

    private fun playNotes(notes: List<Pair<Double, Int>>, generation: Long) {
        runCatching {
            val totalDurationMs = notes.sumOf { it.second }
            val pcm = synthesizePcm16(notes)
            val byteSize = pcm.size * 2
            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteSize)
                .build()

            try {
                audioTrack.write(pcm, 0, pcm.size)
                audioTrack.play()
                val deadline = System.currentTimeMillis() + totalDurationMs.toLong() + 30L
                while (System.currentTimeMillis() < deadline && playGeneration.get() == generation) {
                    Thread.sleep(20L)
                }
            } finally {
                runCatching { audioTrack.stop() }
                runCatching { audioTrack.release() }
            }
        }
    }

    private fun synthesizePcm16(notes: List<Pair<Double, Int>>): ShortArray {
        val totalSamples = notes.sumOf { (_, ms) -> (sampleRate * ms) / 1000 }
        val buffer = ShortArray(totalSamples)
        var offset = 0

        for ((freqHz, durationMs) in notes) {
            val noteSamples = (sampleRate * durationMs) / 1000
            val attackSamples = (sampleRate * 0.008).toInt().coerceAtLeast(1)
            val decayStart = (noteSamples * 0.25).toInt()
            for (i in 0 until noteSamples) {
                if (offset + i >= totalSamples) break
                val t = i.toDouble() / sampleRate
                val envelope = when {
                    i < attackSamples -> i.toDouble() / attackSamples.toDouble()
                    i > decayStart -> {
                        val remaining = (noteSamples - i).toDouble()
                        val span = (noteSamples - decayStart).coerceAtLeast(1).toDouble()
                        (remaining / span).let { it * it }
                    }
                    else -> 1.0
                }
                val fundamental = sin(2.0 * PI * freqHz * t)
                val secondHarmonic = 0.28 * sin(2.0 * PI * (freqHz * 2.0) * t)
                val sample = ((fundamental + secondHarmonic) / 1.28) * 0.26 * envelope
                buffer[offset + i] = (sample * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            offset += noteSamples
        }
        return buffer
    }

    companion object {
        val Shared: AndroidSynthesizedSoundPlayer by lazy { AndroidSynthesizedSoundPlayer() }

        private val sharedExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "promise-sound-fx").apply { isDaemon = true }
        }
    }
}

val LocalPromiseSoundEnabled = staticCompositionLocalOf { true }
val LocalPromiseSoundPlayer = staticCompositionLocalOf<PromiseSoundPlayer> { NoOpPromiseSoundPlayer }
