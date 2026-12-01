package com.betterguests.app.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val RATE = 44_100
private const val SAND_VOLUME = 0.1f
private const val GRAINS_PER_SECOND = 360
private const val GRAIN_MIN_MS = 0.8f
private const val GRAIN_MAX_MS = 3.5f
private const val GRAIN_LOUDNESS = 0.45f
private const val HISS_LEVEL = 0.24f
private const val BANDPASS_HZ = 5200f
private const val BANDPASS_Q = 0.35f
private const val BANDPASS_DRIFT = 1.25f
private const val HIGHPASS_HZ = 1600f
private const val LOWPASS_HZ = 9000f
private const val EDGE_Q_DB = 1f
private const val ATTACK_SECONDS = 0.2f
private const val RELEASE_SECONDS = 0.75f
private const val SILENCE = 0.0001f
private const val DRIFT_BLOCK = 128
private const val RELEASE_AFTER_MS = 200L

private class Biquad {
    private var b0 = 0f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var x1 = 0f
    private var x2 = 0f
    private var y1 = 0f
    private var y2 = 0f

    private fun set(n0: Float, n1: Float, n2: Float, d0: Float, d1: Float, d2: Float) {
        b0 = n0 / d0
        b1 = n1 / d0
        b2 = n2 / d0
        a1 = d1 / d0
        a2 = d2 / d0
    }

    private fun angle(hz: Float): Float = 2 * PI.toFloat() * hz / RATE

    fun highpass(hz: Float) {
        val w = angle(hz)
        val alpha = sin(w) / (2 * 10f.pow(EDGE_Q_DB / 20))
        val c = cos(w)
        set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
    }

    fun lowpass(hz: Float) {
        val w = angle(hz)
        val alpha = sin(w) / (2 * 10f.pow(EDGE_Q_DB / 20))
        val c = cos(w)
        set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
    }

    fun bandpass(hz: Float, q: Float) {
        val w = angle(hz)
        val alpha = sin(w) / (2 * q)
        set(alpha, 0f, -alpha, 1 + alpha, -2 * cos(w), 1 - alpha)
    }

    fun step(x: Float): Float {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y
    }
}

private fun grains(seconds: Float): FloatArray {
    val length = ceil(seconds * RATE).toInt()
    val samples = FloatArray(length) { (Random.nextFloat() * 2 - 1) * HISS_LEVEL }
    repeat((GRAINS_PER_SECOND * seconds).roundToInt()) {
        val start = Random.nextInt(length)
        val span = ((GRAIN_MIN_MS + Random.nextFloat() * (GRAIN_MAX_MS - GRAIN_MIN_MS)) / 1000 * RATE).toInt()
        val loudness = GRAIN_LOUDNESS * Random.nextFloat().pow(3)
        var offset = 0
        while (offset < span && start + offset < length) {
            val shape = sin(PI.toFloat() * offset / span)
            samples[start + offset] += (Random.nextFloat() * 2 - 1) * loudness * shape
            offset++
        }
    }
    return samples
}

private fun envelope(at: Float, seconds: Float): Float {
    val releaseFrom = maxOf(ATTACK_SECONDS, seconds - RELEASE_SECONDS)
    return when {
        at < ATTACK_SECONDS -> SAND_VOLUME * at / ATTACK_SECONDS
        at < releaseFrom -> SAND_VOLUME
        else -> SAND_VOLUME * (SILENCE / SAND_VOLUME).pow((at - releaseFrom) / (seconds - releaseFrom))
    }
}

private fun render(seconds: Float): ShortArray {
    val source = grains(seconds)
    val high = Biquad().apply { highpass(HIGHPASS_HZ) }
    val band = Biquad()
    val low = Biquad().apply { lowpass(LOWPASS_HZ) }
    return ShortArray(source.size) { index ->
        if (index % DRIFT_BLOCK == 0) {
            val drift = 1 + (BANDPASS_DRIFT - 1) * index / source.size
            band.bandpass(BANDPASS_HZ * drift, BANDPASS_Q)
        }
        val shaped = low.step(band.step(high.step(source[index]))) * envelope(index.toFloat() / RATE, seconds)
        (shaped.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
    }
}

class SandTrack(val track: AudioTrack, val millis: Long)

class SandSound {
    fun prepare(seconds: Float): SandTrack? = runCatching {
        val samples = render(seconds)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .build()
        track.write(samples, 0, samples.size)
        SandTrack(track, (seconds * 1000).toLong())
    }.getOrNull()

    fun play(sand: SandTrack?) {
        if (sand == null) return
        runCatching { sand.track.play() }
        Handler(Looper.getMainLooper()).postDelayed({ sand.track.release() }, sand.millis + RELEASE_AFTER_MS)
    }
}
