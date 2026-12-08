package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.example.debug.MozukuLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

enum class UiSfxPreset(
    val id: String,
    val label: String,
    val description: String,
    val defaultFreqHz: Float,
    val defaultDurationMs: Int,
) {
    EXPRESSIVE_POP("pop", "Expressive Pop", "Crisp pill tap", 680f, 70),
    SPRING_SNAP("spring", "Spring Snap", "Bouncy switch & card morph", 520f, 90),
    NAV_WHOOSH("nav", "Nav Glide", "Soft dual-tone tab shift", 420f, 105),
    SUCCESS_CHIME("chime", "Success Chime", "Major triad harmonic bloom", 784f, 240),
    SCALLOP_SPARKLE("sparkle", "Scallop Sparkle", "High crystalline studio sparkle", 1120f, 180),
    WARNING_THUD("error", "Denied Thud", "Double pulse warning alert", 190f, 200),
    SELF_DESTRUCT_SIREN("destruct", "Self-Destruct Alert", "Descending developer lockout sweep", 720f, 360),
}

enum class SynthWaveform(val label: String) {
    SINE("Sine"),
    TRIANGLE("Triangle"),
    SOFT_SQUARE("Soft Square"),
}

/**
 * Zero-asset synthesized UI sound effect engine generating 44.1 kHz 16-bit PCM micro-envelopes.
 *
 * Uses USAGE_MEDIA / CONTENT_TYPE_MUSIC with MODE_STREAM + trailing HAL flush padding so SFX
 * play crisply even when the device ringer/notifications bell is muted (vibrate/silent mode) and
 * never clip on short duration envelopes on Android 16/17 / MagicOS 11 HALs.
 */
object MozukuSfxEngine {
    private const val SAMPLE_RATE = 44100
    private val sfxExecutor = Executors.newFixedThreadPool(2)
    private val sfxScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var masterVolume: Float = 0.78f

    @Volatile
    var pitchScale: Float = 1.0f

    @Volatile
    var lastPlaybackStatus: String = "Ready"
        private set

    fun configure(enabled: Boolean, volume: Float, pitchScale: Float) {
        this.enabled = enabled
        this.masterVolume = volume.coerceIn(0f, 1f)
        this.pitchScale = pitchScale.coerceIn(0.6f, 1.5f)
    }

    fun play(preset: UiSfxPreset, force: Boolean = false) {
        if (!force && (!enabled || masterVolume <= 0.01f)) return
        val vol = if (force) masterVolume.coerceAtLeast(0.65f) else masterVolume.coerceAtLeast(0.1f)
        val pitch = pitchScale
        sfxScope.launch {
            runCatching {
                val samples = synthesizePreset(preset, vol, pitch)
                playPcmStream(samples, preset.id)
            }.onFailure {
                lastPlaybackStatus = "Error: ${it.message}"
                MozukuLog.recordSilentError("SfxEngine", "play(${preset.id})", it)
            }
        }
    }

    fun playCustomSynth(
        waveform: SynthWaveform,
        frequencyHz: Float,
        durationMs: Int,
        volume: Float = masterVolume,
    ) {
        val clampedVol = volume.coerceIn(0.15f, 1f)
        val clampedFreq = frequencyHz.coerceIn(100f, 2400f)
        val clampedDur = durationMs.coerceIn(50, 600)
        sfxScope.launch {
            runCatching {
                val samples = synthesizeTone(
                    waveform = waveform,
                    startFreqHz = clampedFreq,
                    endFreqHz = clampedFreq * 0.94f,
                    durationMs = clampedDur,
                    volume = clampedVol,
                )
                playPcmStream(samples, "custom_${waveform.name}")
                MozukuLog.d(
                    "SfxEngine",
                    "Custom synth ${waveform.label} @ ${clampedFreq.roundToInt()}Hz (${clampedDur}ms)"
                )
            }.onFailure {
                lastPlaybackStatus = "Error: ${it.message}"
                MozukuLog.recordSilentError("SfxEngine", "playCustomSynth", it)
            }
        }
    }

    fun inspectAudioSystem(context: Context): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "AudioManager unavailable"
        val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val musicMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val ringer = when (am.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Normal"
        }
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        return "Media=$musicVol/$musicMax • Ringer=$ringer • MinBuf=${minBuf}B • State=$lastPlaybackStatus"
    }

    fun synthesizePreset(
        preset: UiSfxPreset,
        volume: Float,
        pitchScale: Float = 1f,
    ): ShortArray {
        return when (preset) {
            UiSfxPreset.EXPRESSIVE_POP -> synthesizeTone(
                waveform = SynthWaveform.SINE,
                startFreqHz = 520f * pitchScale,
                endFreqHz = 960f * pitchScale,
                durationMs = 70,
                volume = volume,
            )
            UiSfxPreset.SPRING_SNAP -> synthesizeTone(
                waveform = SynthWaveform.TRIANGLE,
                startFreqHz = 360f * pitchScale,
                endFreqHz = 720f * pitchScale,
                durationMs = 90,
                volume = volume,
            )
            UiSfxPreset.NAV_WHOOSH -> synthesizeTone(
                waveform = SynthWaveform.SINE,
                startFreqHz = 340f * pitchScale,
                endFreqHz = 540f * pitchScale,
                durationMs = 105,
                volume = volume * 0.9f,
            )
            UiSfxPreset.SUCCESS_CHIME -> synthesizeArpeggio(
                notesHz = listOf(523.25f * pitchScale, 659.25f * pitchScale, 783.99f * pitchScale),
                noteDurationMs = 82,
                volume = volume,
            )
            UiSfxPreset.SCALLOP_SPARKLE -> synthesizeArpeggio(
                notesHz = listOf(880f * pitchScale, 1174.66f * pitchScale, 1567.98f * pitchScale),
                noteDurationMs = 64,
                volume = volume * 0.92f,
            )
            UiSfxPreset.WARNING_THUD -> synthesizeArpeggio(
                notesHz = listOf(220f * pitchScale, 155f * pitchScale),
                noteDurationMs = 95,
                volume = volume,
                waveform = SynthWaveform.SOFT_SQUARE,
            )
            UiSfxPreset.SELF_DESTRUCT_SIREN -> synthesizeTone(
                waveform = SynthWaveform.SOFT_SQUARE,
                startFreqHz = 840f * pitchScale,
                endFreqHz = 140f * pitchScale,
                durationMs = 360,
                volume = volume,
            )
        }
    }

    fun synthesizeTone(
        waveform: SynthWaveform,
        startFreqHz: Float,
        endFreqHz: Float,
        durationMs: Int,
        volume: Float,
    ): ShortArray {
        val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(256)
        val buffer = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val freq = startFreqHz + (endFreqHz - startFreqHz) * t
            phase += (2.0 * PI * freq) / SAMPLE_RATE
            val raw = sampleWave(waveform, phase)
            val attack = (i / (SAMPLE_RATE * 0.004f)).coerceIn(0f, 1f)
            val decay = exp((-3.6f * t).toDouble()).toFloat()
            val env = attack * decay
            val amp = (raw * env * volume * Short.MAX_VALUE * 0.85f).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[i] = amp.toShort()
        }
        return buffer
    }

    private fun synthesizeArpeggio(
        notesHz: List<Float>,
        noteDurationMs: Int,
        volume: Float,
        waveform: SynthWaveform = SynthWaveform.SINE,
    ): ShortArray {
        val chunks = notesHz.map { hz ->
            synthesizeTone(
                waveform = waveform,
                startFreqHz = hz,
                endFreqHz = hz * 1.02f,
                durationMs = noteDurationMs,
                volume = volume,
            )
        }
        val total = chunks.sumOf { it.size }
        val out = ShortArray(total)
        var offset = 0
        chunks.forEach { chunk ->
            chunk.copyInto(out, destinationOffset = offset)
            offset += chunk.size
        }
        return out
    }

    private fun sampleWave(waveform: SynthWaveform, phase: Double): Double {
        return when (waveform) {
            SynthWaveform.SINE -> sin(phase)
            SynthWaveform.TRIANGLE -> (2.0 / PI) * kotlin.math.asin(sin(phase))
            SynthWaveform.SOFT_SQUARE -> {
                val s = sin(phase)
                (s + 0.35 * sin(phase * 3.0)) / 1.2
            }
        }
    }

    private fun playPcmStream(samples: ShortArray, label: String) {
        if (samples.isEmpty()) return
        sfxExecutor.execute {
            var track: AudioTrack? = null
            try {
                // Append 140ms of silence so hardware audio HAL drains every sample cleanly
                val padSamples = ShortArray(samples.size + (SAMPLE_RATE * 140) / 1000)
                samples.copyInto(padSamples)

                val minBufBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(4096)

                val totalBytes = padSamples.size * 2
                val bufferBytes = maxOf(minBufBytes * 2, totalBytes)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(bufferBytes)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    lastPlaybackStatus = "AudioTrack init failed (state=${track.state})"
                    MozukuLog.w("SfxEngine", lastPlaybackStatus)
                    return@execute
                }

                track.setVolume(AudioTrack.getMaxVolume())
                track.play()

                var offset = 0
                while (offset < padSamples.size) {
                    val written = track.write(padSamples, offset, padSamples.size - offset, AudioTrack.WRITE_BLOCKING)
                    if (written <= 0) break
                    offset += written
                }

                val durationMs = ((padSamples.size * 1000L) / SAMPLE_RATE) + 40L
                Thread.sleep(durationMs)
                lastPlaybackStatus = "Played '$label' (${samples.size} frames)"
            } catch (t: Throwable) {
                lastPlaybackStatus = "Playback error: ${t.message}"
                MozukuLog.recordSilentError("SfxEngine", "playPcmStream($label)", t)
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
            }
        }
    }
}
