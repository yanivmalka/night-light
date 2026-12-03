package com.yanivmalka.nightlight

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Kinds of touch feedback — each one feels different. */
enum class Haptic {
    POP,    // a bubble / sparkle pops: crisp tap with a tiny echo
    SMALL,  // little crackles (chain reaction, popping along a drag)
    SPLASH, // tapping empty lava: soft blip
    CREATE, // something new is born: a gentle swelling hum
    BANG,   // big bang: strong burst that rolls off
    BLOOPS, // a shape / creature pops: a little rising "bloop bloop bloop"
}

class Haptics(context: Context) {
    private val vib: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    var enabled = false
    /** 0..1 */
    var strength = 0.6f
    private var lastAt = 0L

    fun play(h: Haptic) {
        val v = vib ?: return
        if (!enabled || !v.hasVibrator()) return
        val now = SystemClock.uptimeMillis()
        val minGap = if (h == Haptic.SMALL) 70L else 25L
        if (now - lastAt < minGap) return
        lastAt = now

        fun amp(a: Float) = (a * strength * 255f).toInt().coerceIn(1, 255)

        val effect = when (h) {
            Haptic.POP -> VibrationEffect.createWaveform(
                longArrayOf(0, 18, 30, 10), intArrayOf(0, amp(1f), 0, amp(0.4f)), -1
            )
            Haptic.SMALL -> VibrationEffect.createOneShot(9, amp(0.45f))
            Haptic.SPLASH -> VibrationEffect.createOneShot(14, amp(0.3f))
            Haptic.CREATE -> VibrationEffect.createWaveform(
                longArrayOf(0, 45, 45, 45, 45, 45),
                intArrayOf(0, amp(0.12f), amp(0.25f), amp(0.4f), amp(0.55f), amp(0.7f)),
                -1,
            )
            Haptic.BLOOPS -> VibrationEffect.createWaveform(
                longArrayOf(0, 12, 70, 12, 70, 12, 70, 12),
                intArrayOf(0, amp(0.35f), 0, amp(0.45f), 0, amp(0.55f), 0, amp(0.65f)),
                -1,
            )
            Haptic.BANG -> VibrationEffect.createWaveform(
                longArrayOf(0, 35, 25, 60, 30, 40),
                intArrayOf(0, amp(1f), 0, amp(0.7f), 0, amp(0.3f)),
                -1,
            )
        }
        try {
            v.vibrate(effect)
        } catch (_: Exception) {
        }
    }
}
