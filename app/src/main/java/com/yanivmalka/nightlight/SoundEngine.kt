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
 * Tiny synthesizer: gentle generative lullaby (music box / xylophone / pan flute / harp / ocarina)
 * plus bubble-pop sound effects. Everything is generated, no audio files.
 */
object SoundEngine {
    private const val SR = 22050

    @Volatile var musicOn = false
    @Volatile var musicVol = 0.3f
    @Volatile var instrument = 0 // 0 music box, 1 xylophone, 2 pan flute, 3 harp, 4 ocarina
    @Volatile var sfxOn = true
    @Volatile var sfxVol = 0.5f
    /** 0..1 extra fade (sleep timer). */
    @Volatile var fade = 1f
    /** 1 = normal tempo, smaller = slower (falling asleep). */
    @Volatile var tempo = 1f
    /** a known melody as (MIDI note, eighths) pairs; null = gentle improvisation */
    @Volatile var melody: IntArray? = null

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

    // kind: 0 music box, 1 xylophone, 2 pan flute, 3 pop, 4 noise burst, 5 soft bloop note, 6 harp, 7 ocarina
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
        val music get() = kind <= 2 || kind >= 6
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
        var melodyPos = 0
        var lastMelody: IntArray? = null

        while (running) {
            while (true) {
                val h = pending.poll() ?: break
                addSfx(voices, h)
            }

            if (musicOn && musicVol > 0f) {
                untilNote -= block
                val mel = melody
                if (mel != lastMelody) {
                    lastMelody = mel
                    melodyPos = 0
                }
                if (untilNote <= 0 && mel != null && mel.size >= 2) {
                    // a known tune, played from its notes, one octave up (soft and bell-like)
                    if (melodyPos + 1 >= mel.size) melodyPos = 0
                    val midi = mel[melodyPos]
                    val eighths = mel[melodyPos + 1].coerceAtLeast(1)
                    melodyPos += 2
                    if (midi > 0) {
                        val f = (440.0 * Math.pow(2.0, (midi + 12 - 69) / 12.0)).toFloat()
                        voices += note(instrument, f, 0.5f)
                    }
                    untilNote = (SR * 0.27f * eighths / tempo.coerceIn(0.3f, 1f)).toInt()
                } else if (untilNote <= 0) {
                    beat++
                    // gentle random walk on the pentatonic scale, sometimes resting
                    if (Random.nextFloat() > 0.15f) {
                        deg = (deg + Random.nextInt(-2, 3)).coerceIn(4, notes.size - 1)
                        voices += note(instrument, notes[deg], 0.5f)
                        if (beat % 4 == 0) voices += note(instrument, notes[(deg - 5).coerceAtLeast(0)] / 2f, 0.3f)
                    }
                    val base = floatArrayOf(0.5f, 0.75f, 0.75f, 1.0f, 1.5f)[Random.nextInt(5)]
                    val slow = if (instrument == 2 || instrument == 4) 1.6f else 1f
                    untilNote = (SR * base * slow / tempo.coerceIn(0.3f, 1f)).toInt()
                }
            }

            java.util.Arrays.fill(mix, 0f)
            val mv = musicVol * fade
            val sv = sfxVol * fade
            val it = voices.iterator()
            while (it.hasNext()) {
                val v = it.next()
                render(v, mix, block, if (v.music) mv else sv)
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
        3 -> Voice(6, f / 2f, 0f, amp * 0.8f, (SR * 2.6f).toInt())
        4 -> Voice(7, f / 2f, 0f, amp * 0.85f, (SR * 1.5f).toInt())
        else -> Voice(0, f, 0f, amp * 0.7f, (SR * 2.2f).toInt())
    }

    private fun addSfx(voices: ArrayList<Voice>, h: Haptic) {
        val vary = 0.85f + Random.nextFloat() * 0.3f
        when (h) {
            // soft, round "bloop" instead of a sharp click
            Haptic.POP -> voices += Voice(3, 220f * vary, 520f * vary, 0.3f, (SR * 0.12f).toInt())
            Haptic.SMALL -> voices += Voice(3, 500f * vary, 1100f * vary, 0.2f, (SR * 0.05f).toInt())
            Haptic.SPLASH -> voices += Voice(3, 170f * vary, 380f * vary, 0.25f, (SR * 0.12f).toInt())
            // a new bubble: a few notes climbing a random pentatonic scale
            Haptic.CREATE -> risingBloops(voices, Random.nextInt(3, 5), 0.13f, 0.32f)
            // a shape / creature pops: a soft "bloop bloop" going up (gentle, not dramatic)
            Haptic.BLOOPS -> risingBloops(voices, 3, 0.11f, 0.2f)
            Haptic.BANG -> {
                voices += Voice(4, 0f, 0f, 0.18f, (SR * 0.3f).toInt())
                for (i in 0 until 3) {
                    voices += Voice(5, notes[3 + i * 2] * 0.8f, notes[3 + i * 2], 0.18f, (SR * 0.28f).toInt(), wait = (SR * (0.06f + i * 0.1f)).toInt())
                }
            }
        }
    }

    private fun risingBloops(voices: ArrayList<Voice>, count: Int, gap: Float, amp: Float) {
        var deg = Random.nextInt(0, 5)
        for (i in 0 until count) {
            val f = notes[deg.coerceIn(0, notes.size - 1)]
            voices += Voice(5, f * 0.8f, f, amp * (1f - i * 0.08f), (SR * 0.28f).toInt(), wait = (SR * gap * i).toInt())
            deg += Random.nextInt(1, 3)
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
                2 -> { // flute: clear round tone, a tiny soft "chiff" only at the start, gentle late vibrato
                    val vibDepth = 0.0035 * ((t - 0.3) / 0.4).coerceIn(0.0, 1.0)
                    val vib = 1.0 + vibDepth * sin(t * 2.0 * PI * 5.0)
                    v.ph += twoPi * v.f0 * vib / SR
                    val a = minOf(1f, t / 0.07f)
                    val att = a * a * (3f - 2f * a) // smooth S-curve swell
                    val rel = exp(-maxOf(0f, t - 0.45f) * 2.2f)
                    val tail = minOf(1f, (v.len - v.n) / (SR * 0.06f)) // no click at the end
                    // breath: low-passed (warm, not hissy) and only during the first ~0.1s
                    val noise = Random.nextFloat() * 2f - 1f
                    v.lp += (noise - v.lp) * 0.12f
                    val chiff = v.lp * 0.35f * exp(-t * 30f)
                    val tone = sin(v.ph) + 0.22 * sin(v.ph * 2.0) + 0.07 * sin(v.ph * 3.0)
                    (tone * 0.85 * att * rel * tail).toFloat() + chiff * tail
                }
                6 -> { // harp: plucked string, warm and round, rings softly
                    v.ph += twoPi * v.f0 / SR
                    val env = exp(-t * 1.6f) * minOf(1f, t * 250f)
                    val bright = exp(-t * 6f) // the pluck's brightness fades first
                    val tail = minOf(1f, (v.len - v.n) / (SR * 0.08f))
                    ((sin(v.ph) + 0.45 * bright * sin(v.ph * 2.0) + 0.18 * bright * sin(v.ph * 3.0) + 0.06 * bright * sin(v.ph * 4.0)) * 0.75 * env * tail).toFloat()
                }
                7 -> { // ocarina: almost a pure tone, soft swell, gentle vibrato (a little clay flute)
                    val vibDepth = 0.004 * ((t - 0.25) / 0.35).coerceIn(0.0, 1.0)
                    v.ph += twoPi * v.f0 * (1.0 + vibDepth * sin(t * 2.0 * PI * 4.5)) / SR
                    val a = minOf(1f, t / 0.09f)
                    val att = a * a * (3f - 2f * a)
                    val rel = exp(-maxOf(0f, t - 0.5f) * 2.5f)
                    val tail = minOf(1f, (v.len - v.n) / (SR * 0.06f))
                    ((sin(v.ph) + 0.08 * sin(v.ph * 3.0)) * 0.95 * att * rel * tail).toFloat()
                }
                3 -> { // bubble pop: quick upward chirp
                    val p = v.n.toFloat() / v.len
                    val f = v.f0 * Math.pow((v.f1 / v.f0).toDouble(), p.toDouble()).toFloat()
                    v.ph += twoPi * f / SR
                    val env = minOf(1f, t * 1500f) * exp(-p * 4f)
                    (sin(v.ph) * env).toFloat()
                }
                5 -> { // bloop note: glides up into the pitch, round and soft
                    val p = (v.n.toFloat() / (SR * 0.04f)).coerceAtMost(1f)
                    val f = v.f0 + (v.f1 - v.f0) * p
                    v.ph += twoPi * f / SR
                    val env = minOf(1f, t * 300f) * exp(-t * 11f)
                    ((sin(v.ph) + 0.15 * sin(v.ph * 2.0)) * env).toFloat()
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
