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
    EXPRESSIVE_POP("pop", "Expressive Pop", "Crisp Orion pill tap", 680f, 55),
    SPRING_SNAP("spring", "Spring Snap", "Bouncy switch & card morph", 520f, 80),
    NAV_WHOOSH("nav", "Nav Glide", "Soft dual-tone tab shift", 420f, 95),
    SUCCESS_CHIME("chime", "Success Chime", "Major triad harmonic bloom", 784f, 220),
    SCALLOP_SPARKLE("sparkle", "Scallop Sparkle", "High crystalline studio sparkle", 1120f, 160),
    WARNING_THUD("error", "Denied Thud", "Double pulse warning alert", 190f, 180),
    SELF_DESTRUCT_SIREN("destruct", "Self-Destruct Alert", "Descending developer lockout sweep", 720f, 340),
}

enum class SynthWaveform(val label: String) {
    SINE("Sine"),
    TRIANGLE("Triangle"),
    SOFT_SQUARE("Soft Square"),
}

/**
 * Zero-asset synthesized UI sound effect engine inspired by romainsimon/uisfx & Orion Store.
 * Generates 44.1 kHz 16-bit PCM micro-envelopes on a background dispatcher with minimal latency.
 */
object MozukuSfxEngine {
    private const val SAMPLE_RATE = 44100
    private val sfxScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var masterVolume: Float = 0.72f

    @Volatile
    var pitchScale: Float = 1.0f

    fun configure(enabled: Boolean, volume: Float, pitchScale: Float) {
        this.enabled = enabled
        this.masterVolume = volume.coerceIn(0f, 1f)
        this.pitchScale = pitchScale.coerceIn(0.6f, 1.5f)
    }

    fun play(preset: UiSfxPreset, force: Boolean = false) {
        if (!force && (!enabled || masterVolume <= 0.01f)) return
        val vol = if (force) masterVolume.coerceAtLeast(0.55f) else masterVolume
        val pitch = pitchScale
        sfxScope.launch {
            runCatching {
                val samples = synthesizePreset(preset, vol, pitch)
                playPcmStatic(samples)
            }.onFailure {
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
        val clampedVol = volume.coerceIn(0.05f, 1f)
        val clampedFreq = frequencyHz.coerceIn(100f, 2400f)
        val clampedDur = durationMs.coerceIn(30, 600)
        sfxScope.launch {
            runCatching {
                val samples = synthesizeTone(
                    waveform = waveform,
                    startFreqHz = clampedFreq,
                    endFreqHz = clampedFreq * 0.94f,
                    durationMs = clampedDur,
                    volume = clampedVol,
                )
                playPcmStatic(samples)
                MozukuLog.d(
                    "SfxEngine",
                    "Custom synth ${waveform.label} @ ${clampedFreq.roundToInt()}Hz (${clampedDur}ms)"
                )
            }.onFailure {
                MozukuLog.recordSilentError("SfxEngine", "playCustomSynth", it)
            }
        }
    }

    fun inspectAudioSystem(context: Context): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "AudioManager unavailable"
        val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val musicMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        return "SampleRate=${SAMPLE_RATE}Hz • MusicStream=$musicVol/$musicMax • MinBuf=${minBuf}B • Mode=${am.mode}"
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
                endFreqHz = 920f * pitchScale,
                durationMs = 55,
                volume = volume,
            )
            UiSfxPreset.SPRING_SNAP -> synthesizeTone(
                waveform = SynthWaveform.TRIANGLE,
                startFreqHz = 360f * pitchScale,
                endFreqHz = 680f * pitchScale,
                durationMs = 78,
                volume = volume,
            )
            UiSfxPreset.NAV_WHOOSH -> synthesizeTone(
                waveform = SynthWaveform.SINE,
                startFreqHz = 330f * pitchScale,
                endFreqHz = 520f * pitchScale,
                durationMs = 90,
                volume = volume * 0.85f,
            )
            UiSfxPreset.SUCCESS_CHIME -> synthesizeArpeggio(
                notesHz = listOf(523.25f * pitchScale, 659.25f * pitchScale, 783.99f * pitchScale),
                noteDurationMs = 75,
                volume = volume,
            )
            UiSfxPreset.SCALLOP_SPARKLE -> synthesizeArpeggio(
                notesHz = listOf(880f * pitchScale, 1174.66f * pitchScale, 1567.98f * pitchScale),
                noteDurationMs = 55,
                volume = volume * 0.9f,
            )
            UiSfxPreset.WARNING_THUD -> synthesizeArpeggio(
                notesHz = listOf(220f * pitchScale, 155f * pitchScale),
                noteDurationMs = 88,
                volume = volume,
                waveform = SynthWaveform.SOFT_SQUARE,
            )
            UiSfxPreset.SELF_DESTRUCT_SIREN -> synthesizeTone(
                waveform = SynthWaveform.SOFT_SQUARE,
                startFreqHz = 840f * pitchScale,
                endFreqHz = 140f * pitchScale,
                durationMs = 340,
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
            val attack = (i / (SAMPLE_RATE * 0.005f)).coerceIn(0f, 1f)
            val decay = exp((-4.5f * t).toDouble()).toFloat()
            val env = attack * decay
            val amp = (raw * env * volume * Short.MAX_VALUE * 0.72f).toInt()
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

    private fun playPcmStatic(samples: ShortArray) {
        val byteLen = samples.size * 2
        if (byteLen <= 0) return
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(byteLen)
            .build()

        track.write(samples, 0, samples.size)
        track.play()
        val waitMs = ((samples.size * 1000L) / SAMPLE_RATE) + 60L
        Thread.sleep(waitMs)
        track.stop()
        track.release()
    }
}
