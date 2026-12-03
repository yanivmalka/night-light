package com.yanivmalka.nightlight

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.exp
import kotlin.random.Random
import kotlinx.coroutines.isActive
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        SoundEngine.start()
    }

    override fun onStop() {
        SoundEngine.stop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    NightLightScreen(
                        setScreenBrightness = { b ->
                            val lp = window.attributes
                            lp.screenBrightness = b
                            window.attributes = lp
                        },
                        onSleep = { finishAndRemoveTask() },
                    )
                }
            }
        }
    }
}

private val presetColors = listOf(
    Color(0xFFFF8A2B), // warm orange
    Color(0xFFFFB347), // amber
    Color(0xFFFF3B30), // red
    Color(0xFFFF4F9A), // pink
    Color(0xFFA259FF), // purple
    Color(0xFF3D6BFF), // blue
    Color(0xFF22D3EE), // cyan
    Color(0xFF34C759), // green
    Color(0xFFFFE4B5), // warm white
    Color(0xFFFFFFFF), // white
)

private val sleepOptions = listOf(0, 5, 15, 30, 60, 90)

/** Palettes for the automatic color mode: (hue, saturation). */
private val calmPalette = listOf(
    floatArrayOf(30f, 0.85f), floatArrayOf(40f, 0.7f), floatArrayOf(270f, 0.6f), floatArrayOf(225f, 0.65f),
    floatArrayOf(185f, 0.6f), floatArrayOf(345f, 0.55f), floatArrayOf(20f, 0.9f), floatArrayOf(160f, 0.5f),
)
private val vividPalette = listOf(
    floatArrayOf(0f, 0.95f), floatArrayOf(25f, 1f), floatArrayOf(320f, 0.9f), floatArrayOf(50f, 0.95f),
    floatArrayOf(285f, 0.9f), floatArrayOf(200f, 0.95f), floatArrayOf(130f, 0.85f),
)

private class TapMemo {
    var at = 0L
    var pos = Offset.Zero
    var lastTouch = 0L
}

@Composable
fun NightLightScreen(setScreenBrightness: (Float) -> Unit, onSleep: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nightlight", Context.MODE_PRIVATE) }

    var mode by remember {
        mutableStateOf(Mode.values().getOrElse(prefs.getInt("mode", 0)) { Mode.SOLID })
    }
    var color by remember { mutableStateOf(Color(prefs.getInt("color", 0xFFFF8A2B.toInt()))) }
    var brightness by remember { mutableFloatStateOf(prefs.getFloat("brightness", 0.6f)) }
    var bpm by remember { mutableFloatStateOf(prefs.getFloat("bpm", 12f)) }
    var sleepMinutes by remember { mutableStateOf(0) }
    var sleepEndAt by remember { mutableLongStateOf(0L) }
    var remainingSec by remember { mutableLongStateOf(0L) }
    var fade by remember { mutableFloatStateOf(1f) }
    var controlsVisible by remember { mutableStateOf(true) }

    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasMic = granted }

    var musicReact by remember { mutableStateOf(prefs.getBoolean("musicReact", false)) }
    var bands by remember { mutableStateOf(FloatArray(BANDS)) }
    var level by remember { mutableFloatStateOf(0f) }
    var blowLevel by remember { mutableFloatStateOf(0f) }
    var blowFrom by remember { mutableFloatStateOf(1f) }
    var shakeOn by remember { mutableStateOf(prefs.getBoolean("shake", true)) }
    // Drawing: 0 off (dragging pushes), 1 always draw, 2 a ✏️ button on the screen switches drawing on/off
    var drawControl by remember {
        mutableStateOf(prefs.getInt("drawControl", if (prefs.getBoolean("drawMode", false)) 1 else 2))
    }
    var drawActive by remember { mutableStateOf(false) }
    val drawMode = drawControl == 1 || (drawControl == 2 && drawActive)
    var blowOn by remember { mutableStateOf(prefs.getBoolean("blow", true)) }
    val lavaSim = remember { LavaSim() }
    val sparkleSim = remember { SparkleSim() }
    // Smoothed music values used by every mode (0 when music reaction is off)
    var musicLevel by remember { mutableFloatStateOf(0f) }
    var musicBass by remember { mutableFloatStateOf(0f) }
    var musicHue by remember { mutableFloatStateOf(0f) }
    var animT by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableLongStateOf(0L) }
    val interactive = mode == Mode.LAVA || mode == Mode.SPARKLE
    val tapMemo = remember { TapMemo() }

    // Background dream world + creatures + funny shapes appearing by themselves
    val worldSim = remember { WorldSim() }
    var autoCreatures by remember { mutableStateOf(prefs.getBoolean("creatures", true)) }
    var worldOn by remember { mutableStateOf(prefs.getBoolean("world", true)) }

    // Vibration on touch (for kids who like to play before sleep)
    var hapticsOn by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
    var hapticStrength by remember { mutableFloatStateOf(prefs.getFloat("hapticStrength", 0.6f)) }
    val haptics = remember { Haptics(context) }
    haptics.enabled = hapticsOn
    haptics.strength = hapticStrength
    val feedback: (Haptic) -> Unit = remember {
        { h: Haptic ->
            haptics.play(h)
            SoundEngine.play(h)
        }
    }
    lavaSim.listener = feedback
    sparkleSim.listener = feedback

    // Automatic color that wanders through a palette, guided by the music's mood
    var autoColor by remember { mutableStateOf(prefs.getBoolean("autoColor", false)) }
    var autoHue by remember { mutableFloatStateOf(color.toHsv()[0]) }
    var autoSat by remember { mutableFloatStateOf(0.85f) }

    // Auto-update. "Development mode" turns itself on for 2 days after every new version:
    // then the app checks every minute and installs updates silently in the background.
    // Otherwise it checks only when the app starts.
    var updateFile by remember { mutableStateOf<File?>(null) }
    var updateBuild by remember { mutableStateOf(0) }
    var autoPrompted by remember { mutableStateOf(0) }
    val devWindowMs = 48L * 3600_000L
    var devUntil by remember {
        val installedAt = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        }.getOrDefault(System.currentTimeMillis())
        val seen = prefs.getLong("seenInstall", 0L)
        var until = prefs.getLong("devUntil", 0L)
        if (installedAt != seen) {
            // a new version was just installed -> we're developing, turn the flag on
            if (until != 1L) until = installedAt + devWindowMs
            prefs.edit().putLong("seenInstall", installedAt).putLong("devUntil", until).apply()
        }
        mutableLongStateOf(until)
    }
    val devMode = devUntil > System.currentTimeMillis()

    BackHandler(enabled = !controlsVisible) { controlsVisible = true }

    // Shake the phone: lava, clouds and sparkles roll off the screen
    DisposableEffect(shakeOn) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager
        val acc = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        var lastShake = 0L
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val ax = e.values[0]
                val ay = e.values[1]
                val az = e.values[2]
                val g = kotlin.math.sqrt(ax * ax + ay * ay + az * az)
                val extra = g - 9.81f
                val now = android.os.SystemClock.uptimeMillis()
                if (extra > 11f && now - lastShake > 450L) {
                    lastShake = now
                    // content keeps moving the other way (inertia): screen x = -ax, screen y = +ay
                    val len = kotlin.math.sqrt(ax * ax + ay * ay).coerceAtLeast(0.1f)
                    val dir = Offset(-ax / len, ay / len)
                    val strength = (extra / 15f).coerceIn(0.4f, 1.5f)
                    when (mode) {
                        Mode.LAVA -> {
                            lavaSim.shake(dir, strength)
                            worldSim.shake(dir, strength)
                        }
                        Mode.SPARKLE -> sparkleSim.shake(dir, strength)
                        else -> {}
                    }
                }
            }

            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        if (shakeOn && acc != null) sm?.registerListener(listener, acc, android.hardware.SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }

    var checkNonce by remember { mutableStateOf(0) }
    var updLog by remember { mutableStateOf(prefs.getString("updLog", "") ?: "") }
    LaunchedEffect(checkNonce) {
        delay(if (checkNonce == 0) 3_000 else 0)
        var attemptedAt = 0L
        while (isActive) {
            Updater.log(context, "בודק עדכון…")
            updLog = prefs.getString("updLog", "") ?: ""
            val n = withContext(Dispatchers.IO) { runCatching { Updater.latestBuild() }.getOrNull() }
            if (n == null) {
                Updater.log(context, "לא הצלחתי לבדוק: " + Updater.lastError.ifEmpty { "אין רשת?" })
            } else if (n <= BuildConfig.VERSION_CODE) {
                Updater.log(context, "מעודכן — גרסה $n היא האחרונה")
            } else {
                val f = if (updateBuild == n) updateFile else withContext(Dispatchers.IO) {
                    Updater.log(context, "מוריד גרסה $n…")
                    runCatching { Updater.download(context, n) }.getOrNull()
                }
                if (f == null) {
                    Updater.log(context, "הורדת גרסה $n נכשלה")
                } else {
                    updateFile = f
                    updateBuild = n
                    val now = System.currentTimeMillis()
                    // dev mode (or a manual check): install now; retry every 3 minutes if it didn't happen
                    if ((devUntil > now || checkNonce > 0) && now - attemptedAt > 180_000L) {
                        attemptedAt = now
                        autoPrompted = n
                        withContext(Dispatchers.IO) { SilentInstaller.install(context, f) }
                    } else if (devUntil <= now) {
                        Updater.log(context, "גרסה $n מוכנה להתקנה")
                    }
                }
            }
            updLog = prefs.getString("updLog", "") ?: ""
            if (devUntil <= System.currentTimeMillis()) break // outside dev mode: only at startup
            delay(60_000)
            updLog = prefs.getString("updLog", "") ?: ""
        }
    }
    // Outside development mode: offer the install once per version, when the menu is open
    LaunchedEffect(updateBuild, controlsVisible) {
        val f = updateFile
        if (f != null && controlsVisible && autoPrompted != updateBuild) {
            autoPrompted = updateBuild
            withContext(Dispatchers.IO) { SilentInstaller.install(context, f) }
        }
    }

    // Sounds, lullaby, child's name, falling-asleep mode
    var musicOn by remember { mutableStateOf(prefs.getBoolean("musicOn", false)) }
    var musicVol by remember { mutableFloatStateOf(prefs.getFloat("musicVol", 0.35f)) }
    var instrument by remember { mutableStateOf(prefs.getInt("instrument", 0)) }
    var sfxOn by remember { mutableStateOf(prefs.getBoolean("sfxOn", true)) }
    var sfxVol by remember { mutableFloatStateOf(prefs.getFloat("sfxVol", 0.5f)) }
    var childName by remember { mutableStateOf(prefs.getString("childName", "") ?: "") }
    var goodWords by remember { mutableStateOf(prefs.getBoolean("goodWords", true)) }
    var skyWords by remember {
        mutableStateOf(
            prefs.getString("skyWords", null)?.split('\n')?.filter { it.isNotBlank() } ?: DEFAULT_SKY_WORDS
        )
    }
    var windDown by remember { mutableStateOf(prefs.getBoolean("windDown", true)) }
    var sleepStartAt by remember { mutableLongStateOf(0L) }
    var wind by remember { mutableFloatStateOf(0f) } // 0..1 how far into falling asleep
    LaunchedEffect(musicOn, musicVol, instrument, sfxOn, sfxVol, childName, windDown, devUntil, goodWords, skyWords) {
        prefs.edit()
            .putString("skyWords", skyWords.joinToString("\n"))
            .putBoolean("goodWords", goodWords)
            .putBoolean("musicOn", musicOn).putFloat("musicVol", musicVol).putInt("instrument", instrument)
            .putBoolean("sfxOn", sfxOn).putFloat("sfxVol", sfxVol).putString("childName", childName)
            .putBoolean("windDown", windDown).putLong("devUntil", devUntil)
            .apply()
    }
    SoundEngine.musicOn = musicOn
    SoundEngine.musicVol = musicVol
    SoundEngine.instrument = instrument
    SoundEngine.sfxOn = sfxOn
    SoundEngine.sfxVol = sfxVol
    worldSim.childName = childName
    worldSim.goodWords = goodWords
    worldSim.kindWords = skyWords

    // Save settings
    LaunchedEffect(mode, color, brightness, bpm, musicReact, autoColor, hapticsOn, hapticStrength, blowOn, drawControl, autoCreatures, worldOn, shakeOn) {
        prefs.edit()
            .putBoolean("haptics", hapticsOn)
            .putBoolean("blow", blowOn)
            .putBoolean("shake", shakeOn)
            .putInt("drawControl", drawControl)
            .putBoolean("creatures", autoCreatures)
            .putBoolean("world", worldOn)
            .putFloat("hapticStrength", hapticStrength)
            .putBoolean("autoColor", autoColor)
            .putBoolean("musicReact", musicReact)
            .putInt("mode", mode.ordinal)
            .putInt("color", color.toArgb())
            .putFloat("brightness", brightness)
            .putFloat("bpm", bpm)
            .apply()
    }

    // Screen brightness (dimming)
    val windStep = (wind * 20f).toInt()
    LaunchedEffect(brightness, windStep) {
        setScreenBrightness((brightness * (1f - 0.85f * windStep / 20f)).coerceIn(0.01f, 1f))
    }

    // Sleep timer with a 30 second fade-out at the end
    LaunchedEffect(sleepEndAt) {
        if (sleepEndAt == 0L) {
            fade = 1f
            remainingSec = 0L
            return@LaunchedEffect
        }
        while (isActive) {
            val left = sleepEndAt - System.currentTimeMillis()
            remainingSec = if (left > 0) left / 1000 else 0L
            fade = if (left < 30_000L) (left / 30_000f).coerceIn(0f, 1f) else 1f
            if (left <= 0L) {
                onSleep()
                break
            }
            delay(200)
        }
    }

    // Music analyzer runs only in music mode
    val listening = hasMic && (mode == Mode.MUSIC || musicReact || (blowOn && interactive))
    LaunchedEffect(listening) {
        if (listening) {
            runAudioAnalyzer { b, l, bl, from ->
                bands = b
                level = l
                blowLevel = bl
                blowFrom = from
            }
        }
    }

    // Animation + physics loop. Music gently speeds motion and shifts the hue.
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        var hueAcc = 0f
        var beatCooldown = 0f
        var prevBass = 0f
        var autoTimer = 0f
        var shapeTimer = 12f
        var autoTargetHue = autoHue
        var autoTargetSat = autoSat
        while (isActive) {
            withFrameNanos { now ->
                val rawDt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                // falling asleep: during the sleep timer everything gets darker, slower and calmer
                val nowMs = System.currentTimeMillis()
                wind = if (windDown && sleepEndAt != 0L && sleepEndAt > sleepStartAt) {
                    ((nowMs - sleepStartAt).toFloat() / (sleepEndAt - sleepStartAt)).coerceIn(0f, 1f)
                } else 0f
                SoundEngine.tempo = 1f - 0.6f * wind
                SoundEngine.fade = fade * (1f - 0.5f * wind)
                val dt = rawDt * (1f - 0.7f * wind)
                val reacting = hasMic && musicReact && mode != Mode.MUSIC
                val lv = if (reacting) level else 0f
                val b = bands
                val bass = if (reacting && b.size >= 4) (b[0] + b[1] + b[2] + b[3]) / 4f else 0f
                val f = 1f - kotlin.math.exp(-dt * 6f)
                musicLevel += (lv - musicLevel) * f
                musicBass += (bass - musicBass) * f
                hueAcc += dt * musicLevel * 1.2f
                val targetHue = if (reacting) 25f * sin(hueAcc) + 12f * musicBass else 0f
                musicHue += (targetHue - musicHue) * (1f - kotlin.math.exp(-dt * 2f))
                animT += dt * (1f + 0.8f * musicLevel)

                if (autoColor) {
                    autoTimer -= dt * (1f + 3f * musicLevel)
                    if (autoTimer <= 0f) {
                        val pal = if (musicLevel > 0.3f) vividPalette else calmPalette
                        val pick = pal[Random.nextInt(pal.size)]
                        autoTargetHue = pick[0]
                        autoTargetSat = pick[1]
                        autoTimer = 10f + Random.nextFloat() * 10f
                    }
                    val g = 1f - exp(-dt * 0.5f * (1f + 2f * musicLevel))
                    val diff = ((autoTargetHue - autoHue + 540f) % 360f) - 180f
                    autoHue = wrapHue(autoHue + diff * g)
                    autoSat += (autoTargetSat - autoSat) * g
                }

                val speed = bpm / 30f
                when (mode) {
                    Mode.LAVA -> {
                        if (blowOn && hasMic) lavaSim.blow(blowLevel, dt, blowFrom)
                        lavaSim.step(dt, speed, musicLevel)
                        val calm = wind < 0.3f
                        worldSim.step(dt, autoCreatures && calm, worldOn && calm)
                        if (autoCreatures && calm && lavaSim.w > 0f) {
                            shapeTimer -= dt
                            if (shapeTimer <= 0f) {
                                shapeTimer = 18f + Random.nextFloat() * 20f
                                lavaSim.spawnShape(
                                    Offset(lavaSim.w * (0.2f + 0.6f * Random.nextFloat()), lavaSim.h * (0.2f + 0.5f * Random.nextFloat())),
                                    haptic = false,
                                )
                            }
                        }
                    }
                    Mode.SPARKLE -> {
                        if (blowOn && hasMic) sparkleSim.blow(blowLevel, dt, blowFrom)
                        sparkleSim.step(dt, speed, musicLevel)
                        beatCooldown -= dt
                        if (reacting && bass > 0.7f && bass - prevBass > 0.12f && beatCooldown <= 0f) {
                            sparkleSim.beatBurst()
                            beatCooldown = 0.35f
                        }
                    }
                    else -> {}
                }
                prevBass = bass
                // light shields chase creatures away and punch holes in clouds
                if (mode == Mode.LAVA) {
                    for (sh in lavaSim.shapes) if (sh.shield > 0f) worldSim.repel(sh.x, sh.y, sh.shieldR, dt)
                    for (sw in worldSim.swimmers) if (sw.shield > 0f) lavaSim.repelAt(sw.x, sw.y, sw.shieldR, dt)
                    // now and then the wind blows
                    lavaSim.wind(worldSim.windForce, dt)
                }
                frame = now
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(interactive, controlsVisible, drawMode) {
                val menuZone = 72.dp.toPx()
                val doubleDist = 120.dp.toPx()
                fun toWorld(pt: Offset): Offset = pt
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val p0 = down.position
                    // the small menu button in the corner handles its own taps
                    if (!controlsVisible && p0.x < menuZone && p0.y < menuZone) return@awaitEachGesture
                    // ...and so does the ✏️ drawing button in the bottom corner
                    if (!controlsVisible && drawControl == 2 && p0.x < menuZone && p0.y > size.height - menuZone) return@awaitEachGesture
                    if (!interactive || controlsVisible) {
                        if (waitForUpOrCancellation() != null) controlsVisible = !controlsVisible
                        return@awaitEachGesture
                    }
                    tapMemo.lastTouch = down.uptimeMillis
                    worldSim.touched()
                    // tap = pop, double tap = surprise, drag = push/draw/throw, long press = create
                    var result = 0 // 0 long press, 1 tap, 2 drag, 3 pinch
                    var last = p0
                    withTimeoutOrNull(450L) {
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.count { it.pressed } >= 2) {
                                result = 3
                                break
                            }
                            val c = ev.changes.firstOrNull { it.id == down.id }
                            if (c == null || !c.pressed) {
                                result = 1
                                break
                            }
                            if ((c.position - p0).getDistance() > viewConfiguration.touchSlop) {
                                result = 2
                                last = c.position
                                break
                            }
                        }
                    }
                    val lava = mode == Mode.LAVA
                    val w0 = toWorld(p0)
                    val sw = size.width.toFloat()
                    val shh = size.height.toFloat()
                    // grab a glowing shape and throw it (it bounces off the screen edges like a rubber ball)
                    val grabbed = if (lava && (result == 2 || result == 0)) lavaSim.shapeAt(w0) else null
                    if (grabbed != null) {
                        if (grabbed.shield > 0f) {
                            // its light shield chases the finger away
                            lavaSim.scare(grabbed, w0)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                            }
                            return@awaitEachGesture
                        }
                        lavaSim.grab(grabbed, w0)
                        lavaSim.moveGrab(grabbed, toWorld(last))
                        val vel = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        vel.addPosition(down.uptimeMillis, p0)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            vel.addPosition(c.uptimeMillis, c.position)
                            lavaSim.moveGrab(grabbed, toWorld(c.position))
                            tapMemo.lastTouch = c.uptimeMillis
                            worldSim.touched()
                            if (!grabbed.held || grabbed.shield > 0f) break
                        }
                        val v = vel.calculateVelocity()
                        lavaSim.release(grabbed, v.x, v.y)
                        return@awaitEachGesture
                    }
                    // pick up a creature (whale, jellyfish, anglerfish...) and throw it
                    val creature = if (lava && (result == 2 || result == 0)) worldSim.swimmerAt(w0, 12.dp.toPx()) else null
                    if (creature != null) {
                        val vel = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        vel.addPosition(down.uptimeMillis, p0)
                        var prevC = p0
                        worldSim.moveSwimmer(creature, last - prevC)
                        prevC = last
                        feedback(Haptic.SMALL)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            vel.addPosition(c.uptimeMillis, c.position)
                            worldSim.moveSwimmer(creature, c.position - prevC)
                            prevC = c.position
                            tapMemo.lastTouch = c.uptimeMillis
                        }
                        val v = vel.calculateVelocity()
                        worldSim.throwSwimmer(creature, v.x, v.y)
                        return@awaitEachGesture
                    }
                    // dragging the city: it slides sideways for a while, then stops
                    if (lava && result == 2 && !drawMode && worldOn && worldSim.presence > 0.3f && p0.y > shh * 0.6f) {
                        val vel = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        vel.addPosition(down.uptimeMillis, p0)
                        worldSim.dragCity(last.x - p0.x)
                        var prevX = last.x
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            vel.addPosition(c.uptimeMillis, c.position)
                            worldSim.dragCity(c.position.x - prevX)
                            prevX = c.position.x
                            tapMemo.lastTouch = c.uptimeMillis
                        }
                        worldSim.flingCity(vel.calculateVelocity().x)
                        return@awaitEachGesture
                    }
                    when (result) {
                        3 -> {
                            // two fingers: nothing special
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.count { it.pressed } < 1) break
                                ev.changes.forEach { it.consume() }
                            }
                        }
                        1 -> {
                            val now = down.uptimeMillis
                            val isDouble = now - tapMemo.at < 350L && (p0 - tapMemo.pos).getDistance() < doubleDist
                            // creatures first: a bulb lights up strongly; a dark creature lights up / goes dark;
                            // quick taps one after another pop it
                            val creatureTap = if (lava) {
                                if (worldSim.touchGlow(w0, 10.dp.toPx())) 3 else worldSim.tapCreature(w0, 8.dp.toPx())
                            } else 0
                            if (creatureTap != 0) {
                                tapMemo.at = 0L
                                when (creatureTap) {
                                    2 -> lavaSim.burstParts(worldSim.lastPopped)
                                    3 -> feedback(Haptic.CREATE)
                                    else -> feedback(Haptic.SMALL)
                                }
                            } else if (isDouble) {
                                tapMemo.at = 0L
                                if (lava) lavaSim.spawnShape(w0) else sparkleSim.bigBang(w0)
                            } else {
                                tapMemo.at = now
                                tapMemo.pos = p0
                                if (lava) {
                                    // clouds, shapes and bubbles pop; on empty lava a little bubble appears
                                    val popped = worldSim.popAt(w0, 8.dp.toPx())
                                    if (popped != null) lavaSim.burstParts(popped) else lavaSim.tap(w0)
                                } else sparkleSim.tap(w0)
                            }
                        }
                        2 -> if (drawMode) {
                            // Drawing: lava line becomes a cloud; sparkles leave a glitter line
                            if (lava) lavaSim.startDraw(w0) else sparkleSim.drawAt(w0)
                            var pos = toWorld(last)
                            while (true) {
                                if (lava) lavaSim.moveDraw(pos) else sparkleSim.drawAt(pos)
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                                pos = toWorld(c.position)
                                tapMemo.lastTouch = c.uptimeMillis
                                worldSim.touched()
                            }
                            if (lava) lavaSim.endDraw()
                        } else {
                            var prev = w0
                            var pos = toWorld(last)
                            while (true) {
                                val d: Offset = pos - prev
                                if (lava) lavaSim.drag(pos, d) else sparkleSim.drag(pos, d)
                                prev = pos
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                                pos = toWorld(c.position)
                                tapMemo.lastTouch = c.uptimeMillis
                                worldSim.touched()
                            }
                        }
                        else -> if (drawMode) {
                            // drawing slowly (finger held still first) still draws
                            if (lava) lavaSim.startDraw(w0) else sparkleSim.drawAt(w0)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                                val pos = toWorld(c.position)
                                if (lava) lavaSim.moveDraw(pos) else sparkleSim.drawAt(pos)
                                tapMemo.lastTouch = c.uptimeMillis
                                worldSim.touched()
                            }
                            if (lava) lavaSim.endDraw()
                        } else {
                            // press: a big bubble grows; keep pressing (still) and it turns into a special shape
                            if (lava) lavaSim.startHold(w0) else sparkleSim.startHold(w0)
                            var prev = w0
                            var prevT = down.uptimeMillis
                            var vx = 0f
                            var vy = 0f
                            var moved = false
                            var shaped = false
                            while (true) {
                                val left = 1200L - (android.os.SystemClock.uptimeMillis() - down.uptimeMillis)
                                val ev = if (lava && !shaped && !moved && left > 0) {
                                    withTimeoutOrNull(left) { awaitPointerEvent() }
                                } else awaitPointerEvent()
                                if (ev == null) {
                                    shaped = true
                                    lavaSim.holdToShape(prev)
                                    feedback(Haptic.CREATE)
                                    continue
                                }
                                if (shaped) {
                                    ev.changes.forEach { it.consume() }
                                    if (ev.changes.none { it.pressed }) break
                                    continue
                                }
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if ((c.position - p0).getDistance() > viewConfiguration.touchSlop * 2f) moved = true
                                if (!c.pressed) break
                                c.consume()
                                val cp = toWorld(c.position)
                                val dtMs = (c.uptimeMillis - prevT).coerceAtLeast(1L)
                                vx = (cp.x - prev.x) * 1000f / dtMs
                                vy = (cp.y - prev.y) * 1000f / dtMs
                                prev = cp
                                prevT = c.uptimeMillis
                                tapMemo.lastTouch = c.uptimeMillis
                                if (lava) lavaSim.moveHold(cp) else sparkleSim.moveHold(cp)
                            }
                            if (!shaped) {
                                if (lava) lavaSim.endHold(vx * 0.6f, vy * 0.6f) else sparkleSim.endHold()
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE") val tick = frame // redraw every frame
            val t = animT
            val base = if (autoColor) Color.hsv(autoHue, autoSat.coerceIn(0f, 1f), 1f) else color
            val c = base.shiftHue(musicHue)
            when (mode) {
                Mode.SOLID -> drawSolid(c)
                Mode.BREATHE -> drawBreathe(t, c, bpm)
                Mode.RAINBOW -> drawRainbow(t, bpm, musicHue)
                Mode.LAVA -> {
                    lavaSim.ensure(size.width, size.height, density)
                    worldSim.ensure(size.width, size.height, density)
                    drawLava(lavaSim, c, musicBass, worldSim, 0f)
                }
                Mode.SPARKLE -> {
                    sparkleSim.ensure(size.width, size.height, density)
                    drawSparkles(sparkleSim, c)
                }
                Mode.MUSIC -> drawMusic(bands, level, base)
            }
            // Extra dimming below the screen's minimum brightness + sleep fade-out.
            // With music, the light breathes slightly brighter on the bass.
            val dim = (1f - (1f - ((1f - brightness) * 0.85f - 0.15f * musicBass).coerceIn(0f, 1f)) * (1f - 0.8f * wind)).coerceIn(0f, 1f)
            val alpha = 1f - (1f - dim) * fade
            drawRect(Color.Black.copy(alpha = alpha.coerceIn(0f, 1f)))
        }

        if (!controlsVisible) {
            Box(
                Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .padding(14.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0x26FFFFFF))
                    .clickable { controlsVisible = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "☰",
                    color = if (updateFile != null) Color(0xFFFFC46B) else Color.White.copy(alpha = 0.55f),
                    fontSize = 20.sp,
                )
            }
        }

        if (!controlsVisible && interactive && drawControl == 2) {
            Box(
                Modifier
                    .align(AbsoluteAlignment.BottomLeft)
                    .padding(14.dp)
                    .navigationBarsPadding()
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (drawActive) Color(0xFFFFC46B) else Color(0x33FFFFFF))
                    .clickable {
                        drawActive = !drawActive
                        feedback(Haptic.SMALL)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("✏️", fontSize = 22.sp)
            }
        }

        if (!controlsVisible && sleepEndAt != 0L) {
            Text(
                text = formatRemaining(remainingSec),
                color = Color.White.copy(alpha = 0.35f),
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp),
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color(0xE6101018))
                    .pointerInput(Unit) { detectTapGestures { /* swallow taps */ } }
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("מנורת לילה", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if (sleepEndAt != 0L) {
                        Text("כיבוי בעוד " + formatRemaining(remainingSec), color = Color(0xFFFFC46B), fontSize = 14.sp)
                    }
                }

                val uf = updateFile
                if (uf != null) {
                    Text(
                        "⬇ גרסה חדשה ($updateBuild) מוכנה — הקש להתקנה",
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFFFC46B))
                            .clickable { SilentInstaller.install(context, uf) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }

                SectionTitle("מצב")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Mode.values().forEach { m ->
                        Chip(m.label, selected = m == mode) {
                            mode = m
                            if (m == Mode.MUSIC && !hasMic) {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                }
                if (mode != Mode.MUSIC) {
                    Row(Modifier.padding(top = 10.dp)) {
                        Chip(if (musicReact) "♪ מגיב למוזיקה: פועל" else "♪ מגיב למוזיקה: כבוי", selected = musicReact) {
                            musicReact = !musicReact
                            if (musicReact && !hasMic) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }
                if ((mode == Mode.MUSIC || musicReact) && !hasMic) {
                    Text(
                        "תגובה למוזיקה צריכה הרשאת מיקרופון כדי לשמוע את המוזיקה בחדר. הקש כאן לאישור.",
                        color = Color(0xFFFFC46B),
                        fontSize = 13.sp,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .clickable { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    )
                }

                if (mode != Mode.RAINBOW) {
                    SectionTitle("צבע")
                    Row(Modifier.padding(bottom = 10.dp)) {
                        Chip("🎲 אקראי לפי אווירה", selected = autoColor) { autoColor = !autoColor }
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        presetColors.forEach { c ->
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (!autoColor && c.toArgb() == color.toArgb()) 3.dp else 1.dp,
                                        color = if (!autoColor && c.toArgb() == color.toArgb()) Color.White else Color(0x55FFFFFF),
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        color = c
                                        autoColor = false
                                    }
                            )
                        }
                    }
                    val hsv = color.toHsv()
                    if (!autoColor) LabeledSlider(
                        label = "גוון",
                        value = hsv[0],
                        range = 0f..359f,
                        valueText = "",
                    ) { h -> color = Color.hsv(h, if (hsv[1] < 0.3f) 0.85f else hsv[1], 1f) }
                    if (!autoColor) LabeledSlider(
                        label = "רוויה",
                        value = hsv[1],
                        range = 0f..1f,
                        valueText = "",
                    ) { s -> color = Color.hsv(hsv[0], s, 1f) }
                }

                LabeledSlider(
                    label = "עוצמת אור",
                    value = brightness,
                    range = 0f..1f,
                    valueText = "${(brightness * 100).toInt()}%",
                ) { brightness = it }

                if (mode != Mode.SOLID && mode != Mode.MUSIC) {
                    LabeledSlider(
                        label = "קצב",
                        value = bpm,
                        range = 2f..120f,
                        valueText = "${bpm.toInt()} לדקה",
                    ) { bpm = it }
                }

                if (mode == Mode.LAVA) {
                    SectionTitle("עולם")
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Chip("🐋 צורות וחיות", selected = autoCreatures) { autoCreatures = !autoCreatures }
                        Chip("🏗 עולם חלומי", selected = worldOn) { worldOn = !worldOn }
                    }
                    Text(
                        "נגיעה קטנה — בועה קטנה. לחיצה — בועה גדולה. לחיצה ארוכה — צורה מיוחדת (כוכב, נר, מפתח, לב). חיה כהה נדלקת בנגיעה ונכבית בנגיעה נוספת; כמה נגיעות מהירות מפצפצות אותה. נגיעה בנורה של חיה מאירה אותה ופורשת מגן אור. צורות וחיות אפשר לזרוק — הן קופצות מקצות המסך. העיר על אופק אינסופי: גרירה מזיזה אותה, וכשהמבט עוצר צומחים צמחים ומגיעות משאיות לבנות.",
                        color = Color(0x99FFFFFF),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (interactive) {
                    SectionTitle("ציור")
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("כבוי", "✏️ תמיד ציור", "✏️ כפתור על המסך").forEachIndexed { i, label ->
                            Chip(label, selected = drawControl == i) {
                                drawControl = i
                                drawActive = false
                            }
                        }
                    }
                    if (drawControl == 2) {
                        Text(
                            "כפתור ✏️ יופיע בפינה התחתונה של המסך — לחיצה עליו מפעילה ומכבה ציור.",
                            color = Color(0x99FFFFFF),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (drawControl != 0) {
                        Text(
                            if (mode == Mode.LAVA) "ציירו באצבע — כשעוזבים, יש שנייה להוסיף עוד קו, ואז הציור הופך לענן לבה שמרחף ומתפרק לבועות (עד 10 שניות ציור)"
                            else "ציירו באצבע קו של נצנצים שנופל לאט ונעלם",
                            color = Color(0x99FFFFFF),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    SectionTitle("נשיפה")
                    Row {
                        Chip(if (blowOn) "🌬 נשיפה מעיפה: פועל" else "🌬 נשיפה מעיפה: כבוי", selected = blowOn) {
                            blowOn = !blowOn
                            if (blowOn && !hasMic) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                    if (blowOn) {
                        Text(
                            if (hasMic) "נשפו על הטלפון — מה שקרוב לנשיפה עף לצד השני, גם ציורים וצורות (בטלפונים עם שני מיקרופונים מזהה אם נושפים מלמטה או מלמעלה)"
                            else "צריך הרשאת מיקרופון — הקש כאן לאישור",
                            color = Color(0x99FFFFFF),
                            fontSize = 12.sp,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .clickable(enabled = !hasMic) { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        )
                    }
                    Row(Modifier.padding(top = 8.dp)) {
                        Chip(if (shakeOn) "📳 ניעור מגלגל החוצה: פועל" else "📳 ניעור מגלגל החוצה: כבוי", selected = shakeOn) { shakeOn = !shakeOn }
                    }
                    SectionTitle("רטט במגע")
                    Row {
                        Chip(if (hapticsOn) "📳 רטט: פועל" else "📳 רטט: כבוי", selected = hapticsOn) {
                            hapticsOn = !hapticsOn
                            if (hapticsOn) haptics.play(Haptic.POP)
                        }
                    }
                    if (hapticsOn) {
                        LabeledSlider(
                            label = "עוצמת רטט",
                            value = hapticStrength,
                            range = 0.1f..1f,
                            valueText = "${(hapticStrength * 100).toInt()}%",
                        ) {
                            hapticStrength = it
                            haptics.strength = it
                            haptics.play(Haptic.SMALL)
                        }
                    }
                }

                SectionTitle("צלילים")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(if (musicOn) "🎵 מוזיקה: פועל" else "🎵 מוזיקה: כבוי", selected = musicOn) { musicOn = !musicOn }
                    Chip(if (sfxOn) "🔊 פצפוצים: פועל" else "🔊 פצפוצים: כבוי", selected = sfxOn) {
                        sfxOn = !sfxOn
                        if (sfxOn) SoundEngine.play(Haptic.POP)
                    }
                }
                if (musicOn) {
                    Row(
                        Modifier
                            .padding(top = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("🎁 תיבת נגינה", "🎼 קסילופון", "🎋 חליל פאן").forEachIndexed { i, label ->
                            Chip(label, selected = instrument == i) { instrument = i }
                        }
                    }
                    LabeledSlider("עוצמת מוזיקה", musicVol, 0f..1f, "${(musicVol * 100).toInt()}%") { musicVol = it }
                }
                if (sfxOn) {
                    LabeledSlider("עוצמת פצפוצים", sfxVol, 0f..1f, "${(sfxVol * 100).toInt()}%") {
                        sfxVol = it
                    }
                }

                if (mode == Mode.LAVA) {
                    SectionTitle("שמות בעננים")
                    TagEditor(
                        tags = childName.split(',', '،', '\n').map { it.trim() }.filter { it.isNotEmpty() },
                        addLabel = "+ שם",
                    ) { childName = it.joinToString(", ") }
                    Row(Modifier.padding(top = 10.dp)) {
                        Chip("💬 מילים טובות בשמיים", selected = goodWords) { goodWords = !goodWords }
                    }
                    if (goodWords) {
                        TagEditor(tags = skyWords, addLabel = "+ מילים") { skyWords = it }
                    }
                    Text(
                        "השמות והמילים נכתבים בעננים אות אחרי אות. נגיעה בתגית — עריכה, ✕ — מחיקה.",
                        color = Color(0x99FFFFFF),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                SectionTitle("כיבוי אוטומטי")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sleepOptions.forEach { m ->
                        Chip(if (m == 0) "ללא" else "$m דק׳", selected = m == sleepMinutes) {
                            sleepMinutes = m
                            sleepStartAt = System.currentTimeMillis()
                            sleepEndAt = if (m == 0) 0L else sleepStartAt + m * 60_000L
                        }
                    }
                }

                Row(Modifier.padding(top = 8.dp)) {
                    Chip(if (windDown) "😴 הירדמות הדרגתית: פועל" else "😴 הירדמות הדרגתית: כבוי", selected = windDown) { windDown = !windDown }
                }
                Text(
                    "עם טיימר: האור מתעמעם לאט, התנועה והמוזיקה מאטות, והעולם נרגע — עד שהמנורה כבה.",
                    color = Color(0x99FFFFFF),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )

                SectionTitle("עדכונים")
                val hoursLeft = ((devUntil - System.currentTimeMillis()) / 3600_000L).coerceAtLeast(0L)
                Row {
                    Chip(
                        if (devMode) "🛠 מצב פיתוח: פעיל עוד $hoursLeft ש׳" else "🛠 מצב פיתוח: כבוי",
                        selected = devMode,
                    ) {
                        devUntil = if (devMode) 1L else System.currentTimeMillis() + devWindowMs
                    }
                }
                Row(Modifier.padding(top = 8.dp)) {
                    Chip("⬇ בדוק ועדכן עכשיו", selected = false) {
                        checkNonce++
                        updLog = "בודק…"
                    }
                }
                if (updLog.isNotBlank()) {
                    Text(
                        "סטטוס: $updLog",
                        color = Color(0xFFFFC46B),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Text(
                    if (devMode) "בודק עדכון כל דקה ומתקין אוטומטית ברקע. גרסה ${BuildConfig.VERSION_CODE}."
                    else "בודק עדכון רק בפתיחת האפליקציה. גרסה ${BuildConfig.VERSION_CODE}.",
                    color = Color(0x99FFFFFF),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )

                Spacer(Modifier.height(10.dp))
                Text(
                    if (mode == Mode.LAVA) "בלבה: נגיעה מפוצצת בועה, נגיעה כפולה יוצרת צורה מצחיקה, גרירה דוחפת, לחיצה ארוכה יוצרת בועה חדשה. לחזרה לתפריט: כפתור ☰ או 'חזור'."
                    else if (mode == Mode.SPARKLE) "בנצנצים: נגיעה מפוצצת, נגיעה כפולה = מפץ גדול, גרירה משאירה שובל, לחיצה ארוכה = מזרקה. לחזרה לתפריט: כפתור ☰ או 'חזור'."
                    else "הקש על המסך כדי להסתיר או להציג את הפקדים",
                    color = Color(0x99FFFFFF),
                    fontSize = 12.sp,
                )
            }
        }
    }
}

private fun formatRemaining(sec: Long): String {
    val m = sec / 60
    val s = sec % 60
    return "%d:%02d".format(m, s)
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = Color(0xCCFFFFFF),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color(0xFFFFC46B) else Color(0x22FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            color = if (selected) Color.Black else Color.White,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** Texts shown as tags: tap a tag to edit it, ✕ deletes it, "+" adds a new one. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TagEditor(tags: List<String>, addLabel: String, onChange: (List<String>) -> Unit) {
    var editing by remember { mutableStateOf(-1) } // index being edited, tags.size = a new one
    var text by remember { mutableStateOf("") }
    fun commit() {
        val t = text.trim().take(30)
        val out = tags.toMutableList()
        if (editing in out.indices) {
            if (t.isEmpty()) out.removeAt(editing) else out[editing] = t
        } else if (t.isNotEmpty()) out += t
        editing = -1
        text = ""
        onChange(out)
    }
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        tags.forEachIndexed { i, tag ->
            if (i == editing) return@forEachIndexed
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x33FFC46B))
                    .border(1.dp, Color(0x66FFC46B), RoundedCornerShape(50))
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tag,
                    color = Color.White,
                    fontSize = 15.sp,
                    modifier = Modifier.clickable {
                        if (editing >= 0) commit()
                        editing = i
                        text = tag
                    },
                )
                Box(
                    Modifier
                        .padding(start = 6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable {
                            editing = -1
                            onChange(tags.filterIndexed { j, _ -> j != i })
                        },
                    contentAlignment = Alignment.Center,
                ) { Text("✕", color = Color(0xCCFFFFFF), fontSize = 13.sp) }
            }
        }
        if (editing < 0) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x22FFFFFF))
                    .clickable {
                        editing = tags.size
                        text = ""
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) { Text(addLabel, color = Color.White, fontSize = 15.sp) }
        }
    }
    if (editing >= 0) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.replace("\n", "").take(30) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFFFFC46B),
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { commit() }),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFC46B))
                    .clickable { commit() },
                contentAlignment = Alignment.Center,
            ) { Text("✓", color = Color.Black, fontSize = 18.sp) }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(top = 10.dp)) {
        Row {
            Text(label, color = Color(0xCCFFFFFF), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (valueText.isNotEmpty()) Text(valueText, color = Color(0x99FFFFFF), fontSize = 13.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFFFFC46B),
                activeTrackColor = Color(0xFFFFC46B),
            ),
        )
    }
}
