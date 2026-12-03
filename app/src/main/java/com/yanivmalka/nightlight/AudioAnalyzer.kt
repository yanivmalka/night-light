package com.yanivmalka.nightlight

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val BANDS = 16

/**
 * Listens to the microphone and reports [BANDS] normalized frequency bands (0..1)
 * plus an overall loudness level (0..1). Runs until the calling coroutine is cancelled.
 */
@SuppressLint("MissingPermission")
suspend fun runAudioAnalyzer(onData: (bands: FloatArray, level: Float, blow: Float, blowFromBottom: Float) -> Unit) = withContext(Dispatchers.Default) {
    val rate = 44100
    val n = 1024
    val minBuf = AudioRecord.getMinBufferSize(
        rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
    )
    // Stereo (two microphones, top and bottom) when the phone supports it — used to tell
    // which end of the phone you're blowing at. Falls back to mono.
    fun open(mask: Int): AudioRecord? = try {
        val mb = AudioRecord.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord(MediaRecorder.AudioSource.MIC, rate, mask, AudioFormat.ENCODING_PCM_16BIT, max(mb, n * 8))
        if (r.state == AudioRecord.STATE_INITIALIZED) r else {
            r.release()
            null
        }
    } catch (e: Exception) {
        null
    }
    var channels = 2
    val rec = open(AudioFormat.CHANNEL_IN_STEREO) ?: open(AudioFormat.CHANNEL_IN_MONO).also { channels = 1 }
        ?: return@withContext

    val buf = ShortArray(n * channels)
    var balance = 0f
    val re = FloatArray(n)
    val im = FloatArray(n)
    val smooth = FloatArray(BANDS)
    var smoothLevel = 0f
    var peak = 2f
    var blow = 0f
    val maxBin = n / 2

    rec.startRecording()
    try {
        while (isActive) {
            val total = n * channels
            var read = 0
            while (read < total && isActive) {
                val r = rec.read(buf, read, total - read)
                if (r <= 0) break
                read += r
            }
            if (read < total) {
                delay(20)
                continue
            }

            var sum = 0f
            var sumA = 0f
            var sumB = 0f
            for (i in 0 until n) {
                val s = if (channels == 2) {
                    val a = buf[2 * i] / 32768f
                    val b = buf[2 * i + 1] / 32768f
                    sumA += a * a
                    sumB += b * b
                    (a + b) * 0.5f
                } else buf[i] / 32768f
                sum += s * s
                val w = 0.5f - 0.5f * cos(2f * PI.toFloat() * i / (n - 1))
                re[i] = s * w
                im[i] = 0f
            }
            fft(re, im)

            val raw = FloatArray(BANDS)
            for (b in 0 until BANDS) {
                val lo = (2.0 * (maxBin / 2.0).pow(b.toDouble() / BANDS)).toInt().coerceIn(1, maxBin - 1)
                val hi = (2.0 * (maxBin / 2.0).pow((b + 1).toDouble() / BANDS)).toInt().coerceIn(lo + 1, maxBin)
                var m = 0f
                for (k in lo until hi) {
                    val mag = sqrt(re[k] * re[k] + im[k] * im[k])
                    if (mag > m) m = mag
                }
                raw[b] = m
            }
            var frameMax = 0f
            for (v in raw) if (v > frameMax) frameMax = v
            // automatic gain: follow the loudest recent peak, decay slowly
            peak = max(peak * 0.995f, frameMax).coerceAtLeast(2f)

            for (b in 0 until BANDS) {
                val v = (raw[b] / peak).coerceIn(0f, 1f)
                smooth[b] = if (v > smooth[b]) v else smooth[b] * 0.85f + v * 0.15f
            }
            val rms = sqrt(sum / n)
            smoothLevel = smoothLevel * 0.8f + (rms * 6f).coerceIn(0f, 1f) * 0.2f

            // Blowing on the mic = loud rumble concentrated in the lowest frequencies
            var low = 0f
            var total = 0f
            for (k in 1 until maxBin) {
                val mag = sqrt(re[k] * re[k] + im[k] * im[k])
                total += mag
                if (k <= 12) low += mag
            }
            val lowRatio = if (total > 0f) low / total else 0f
            val blowRaw = if (rms > 0.06f && lowRatio > 0.35f) ((rms - 0.06f) / 0.2f).coerceIn(0f, 1f) else 0f
            blow = if (blowRaw > blow) blow * 0.4f + blowRaw * 0.6f else blow * 0.85f
            // which microphone hears the wind louder (channel 0 = bottom mic on most phones)
            if (channels == 2 && blowRaw > 0.1f) {
                val ra = sqrt(sumA)
                val rb = sqrt(sumB)
                val bal = (ra - rb) / (ra + rb + 1e-6f)
                balance = balance * 0.8f + bal * 0.2f
            }
            val fromBottom = ((balance + 0.25f) / 0.25f).coerceIn(0f, 1f)

            onData(smooth.copyOf(), smoothLevel, blow, fromBottom)
        }
    } finally {
        try {
            rec.stop()
        } catch (_: Exception) {
        }
        rec.release()
    }
}

/** In-place iterative radix-2 FFT. Size must be a power of two. */
fun fft(re: FloatArray, im: FloatArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while ((j and bit) != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            var t = re[i]; re[i] = re[j]; re[j] = t
            t = im[i]; im[i] = im[j]; im[j] = t
        }
    }
    var len = 2
    while (len <= n) {
        val ang = -2.0 * PI / len
        val wr = cos(ang).toFloat()
        val wi = sin(ang).toFloat()
        val half = len / 2
        var i = 0
        while (i < n) {
            var cr = 1f
            var ci = 0f
            for (k in 0 until half) {
                val a = i + k
                val b = a + half
                val vr = re[b] * cr - im[b] * ci
                val vi = re[b] * ci + im[b] * cr
                val ur = re[a]
                val ui = im[a]
                re[a] = ur + vr; im[a] = ui + vi
                re[b] = ur - vr; im[b] = ui - vi
                val ncr = cr * wr - ci * wi
                ci = cr * wi + ci * wr
                cr = ncr
            }
            i += len
        }
        len = len shl 1
    }
}
