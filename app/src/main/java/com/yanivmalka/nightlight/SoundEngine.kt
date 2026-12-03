package com.yanivmalka.nightlight

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Tiny synthesizer: gentle generative lullaby (music box / xylophone / pan flute)
 * plus bubble-pop sound effects. Everything is generated, no audio files.
 */
object SoundEngine {
    private const val SR = 22050

    @Volatile var musicOn = false
    @Volatile var musicVol = 0.3f
    @Volatile var instrument = 0 // 0 music box, 1 xylophone, 2 pan flute
    @Volatile var sfxOn = true
    @Volatile var sfxVol = 0.5f
    /** 0..1 extra fade (sleep timer). */
    @Volatile var fade = 1f
    /** 1 = normal tempo, smaller = slower (falling asleep). */
    @Volatile var tempo = 1f

    private val pending = ConcurrentLinkedQueue<Haptic>()
    private var thread: Thread? = null
    @Volatile private var running = false

    fun play(h: Haptic) {
        if (sfxOn && sfxVol > 0f && running) pending.add(h)
    }

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "night-light-sound").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        try {
            thread?.join(400)
        } catch (_: InterruptedException) {
        }
        thread = null
    }

    // kind: 0 music box, 1 xylophone, 2 pan flute, 3 pop, 4 noise burst
    private class Voice(
        val kind: Int,
        val f0: Float,
        val f1: Float,
        val amp: Float,
        val len: Int,
        var wait: Int = 0,
    ) {
        var n = 0
        var ph = 0.0
        var lp = 0f
    }

    // C major pentatonic — every combination sounds calm
    private val notes = floatArrayOf(
        261.63f, 293.66f, 329.63f, 392.0f, 440.0f,
        523.25f, 587.33f, 659.25f, 783.99f, 880.0f,
        1046.5f, 1174.66f, 1318.51f,
    )

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SR)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(max(minBuf, 8192))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            running = false
            return
        }
        try {
            track.play()
        } catch (e: Exception) {
            track.release()
            running = false
            return
        }

        val block = 512
        val out = ShortArray(block)
        val mix = FloatArray(block)
        val voices = ArrayList<Voice>()
        var untilNote = SR / 2
        var deg = 7
        var beat = 0

        while (running) {
            while (true) {
                val h = pending.poll() ?: break
                addSfx(voices, h)
            }

            if (musicOn && musicVol > 0f) {
                untilNote -= block
                if (untilNote <= 0) {
                    beat++
                    // gentle random walk on the pentatonic scale, sometimes resting
                    if (Random.nextFloat() > 0.15f) {
                        deg = (deg + Random.nextInt(-2, 3)).coerceIn(4, notes.size - 1)
                        voices += note(instrument, notes[deg], 0.5f)
                        if (beat % 4 == 0) voices += note(instrument, notes[(deg - 5).coerceAtLeast(0)] / 2f, 0.3f)
                    }
                    val base = floatArrayOf(0.5f, 0.75f, 0.75f, 1.0f, 1.5f)[Random.nextInt(5)]
                    val slow = if (instrument == 2) 1.6f else 1f
                    untilNote = (SR * base * slow / tempo.coerceIn(0.3f, 1f)).toInt()
                }
            }

            java.util.Arrays.fill(mix, 0f)
            val mv = musicVol * fade
            val sv = sfxVol * fade
            val it = voices.iterator()
            while (it.hasNext()) {
                val v = it.next()
                render(v, mix, block, if (v.kind <= 2) mv else sv)
                if (v.n >= v.len) it.remove()
            }
            if (voices.size > 48) voices.subList(0, voices.size - 48).clear()

            for (i in 0 until block) {
                out[i] = (tanh(mix[i].toDouble()) * 0.85 * 32767).toInt().toShort()
            }
            track.write(out, 0, block)
        }
        try {
            track.stop()
        } catch (_: Exception) {
        }
        track.release()
    }

    private fun note(inst: Int, f: Float, amp: Float): Voice = when (inst) {
        1 -> Voice(1, f / 2f, 0f, amp, (SR * 1.2f).toInt())
        2 -> Voice(2, f / 2f, 0f, amp * 0.8f, (SR * 1.6f).toInt())
        else -> Voice(0, f, 0f, amp * 0.7f, (SR * 2.2f).toInt())
    }

    private fun addSfx(voices: ArrayList<Voice>, h: Haptic) {
        val vary = 0.85f + Random.nextFloat() * 0.3f
        when (h) {
            Haptic.POP -> voices += Voice(3, 320f * vary, 1150f * vary, 0.55f, (SR * 0.07f).toInt())
            Haptic.SMALL -> voices += Voice(3, 900f * vary, 2100f * vary, 0.25f, (SR * 0.035f).toInt())
            Haptic.SPLASH -> voices += Voice(3, 240f * vary, 520f * vary, 0.35f, (SR * 0.09f).toInt())
            Haptic.CREATE -> {
                voices += Voice(0, 1046.5f, 0f, 0.35f, (SR * 1.2f).toInt())
                voices += Voice(0, 1318.5f, 0f, 0.3f, (SR * 1.2f).toInt(), wait = (SR * 0.12f).toInt())
                voices += Voice(0, 1568f, 0f, 0.25f, (SR * 1.2f).toInt(), wait = (SR * 0.24f).toInt())
            }
            Haptic.BANG -> {
                voices += Voice(4, 0f, 0f, 0.5f, (SR * 0.35f).toInt())
                for (i in 0 until 5) {
                    voices += Voice(3, (400f + i * 160f) * vary, (1400f + i * 200f) * vary, 0.3f, (SR * 0.05f).toInt(), wait = (SR * (0.05f + i * 0.06f)).toInt())
                }
            }
        }
    }

    private fun render(v: Voice, mix: FloatArray, block: Int, vol: Float) {
        val twoPi = 2.0 * PI
        for (i in 0 until block) {
            if (v.wait > 0) {
                v.wait--
                continue
            }
            if (v.n >= v.len) return
            val t = v.n.toFloat() / SR
            val s: Float = when (v.kind) {
                0 -> { // music box: bright bell with inharmonic partial
                    v.ph += twoPi * v.f0 / SR
                    val env = exp(-t * 2.2f) * minOf(1f, t * 400f)
                    ((sin(v.ph) + 0.3 * sin(v.ph * 2.0) + 0.12 * sin(v.ph * 4.17)) * env).toFloat()
                }
                1 -> { // xylophone / marimba: warm, quick decay
                    v.ph += twoPi * v.f0 / SR
                    val env = exp(-t * 4.5f) * minOf(1f, t * 600f)
                    val bright = exp(-t * 25f)
                    ((sin(v.ph) + 0.35 * bright * sin(v.ph * 3.9)) * env).toFloat()
                }
                2 -> { // pan flute: soft attack, breathy, slight vibrato
                    val vib = 1.0 + 0.004 * sin(t * 2.0 * PI * 5.0)
                    v.ph += twoPi * v.f0 * vib / SR
                    val att = minOf(1f, t / 0.12f)
                    val rel = exp(-maxOf(0f, t - 0.5f) * 3f)
                    val breath = (Random.nextFloat() * 2f - 1f) * 0.08f * att * rel
                    ((sin(v.ph) * 0.9 + 0.1 * sin(v.ph * 2.0)) * att * rel).toFloat() + breath
                }
                3 -> { // bubble pop: quick upward chirp
                    val p = v.n.toFloat() / v.len
                    val f = v.f0 * Math.pow((v.f1 / v.f0).toDouble(), p.toDouble()).toFloat()
                    v.ph += twoPi * f / SR
                    val env = minOf(1f, t * 1500f) * exp(-p * 4f)
                    (sin(v.ph) * env).toFloat()
                }
                else -> { // soft noise burst
                    val noise = Random.nextFloat() * 2f - 1f
                    v.lp += (noise - v.lp) * 0.08f
                    v.lp * 3f * exp(-t * 9f)
                }
            }
            mix[i] += s * v.amp * vol
            v.n++
        }
    }
}
