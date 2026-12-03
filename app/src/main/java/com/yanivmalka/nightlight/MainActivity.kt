package com.yanivmalka.nightlight

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.sin

class MainActivity : ComponentActivity() {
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
    val lavaSim = remember { LavaSim() }
    val sparkleSim = remember { SparkleSim() }
    // Smoothed music values used by every mode (0 when music reaction is off)
    var musicLevel by remember { mutableFloatStateOf(0f) }
    var musicBass by remember { mutableFloatStateOf(0f) }
    var musicHue by remember { mutableFloatStateOf(0f) }
    var animT by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableLongStateOf(0L) }
    val interactive = mode == Mode.LAVA || mode == Mode.SPARKLE

    // Save settings
    LaunchedEffect(mode, color, brightness, bpm, musicReact) {
        prefs.edit()
            .putBoolean("musicReact", musicReact)
            .putInt("mode", mode.ordinal)
            .putInt("color", color.toArgb())
            .putFloat("brightness", brightness)
            .putFloat("bpm", bpm)
            .apply()
    }

    // Screen brightness (dimming)
    LaunchedEffect(brightness) { setScreenBrightness(brightness.coerceIn(0.01f, 1f)) }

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
    val listening = hasMic && (mode == Mode.MUSIC || musicReact)
    LaunchedEffect(listening) {
        if (listening) {
            runAudioAnalyzer { b, l ->
                bands = b
                level = l
            }
        }
    }

    // Animation + physics loop. Music gently speeds motion and shifts the hue.
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        var hueAcc = 0f
        var beatCooldown = 0f
        var prevBass = 0f
        while (isActive) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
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

                val speed = bpm / 30f
                when (mode) {
                    Mode.LAVA -> lavaSim.step(dt, speed, musicLevel)
                    Mode.SPARKLE -> {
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
                frame = now
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(interactive, controlsVisible) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!interactive || controlsVisible) {
                        if (waitForUpOrCancellation() != null) controlsVisible = !controlsVisible
                        return@awaitEachGesture
                    }
                    // Interactive modes: tap = pop, drag = push, long press = show controls
                    var result = 0 // 0 long press, 1 tap, 2 drag
                    var last = down.position
                    withTimeoutOrNull(550L) {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id }
                            if (c == null || !c.pressed) {
                                result = 1
                                break
                            }
                            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                result = 2
                                last = c.position
                                break
                            }
                        }
                    }
                    when (result) {
                        0 -> {
                            controlsVisible = true
                            waitForUpOrCancellation()
                        }
                        1 -> if (mode == Mode.LAVA) lavaSim.tap(down.position) else sparkleSim.tap(down.position)
                        else -> {
                            var prev = down.position
                            var pos = last
                            while (true) {
                                val d: Offset = pos - prev
                                if (mode == Mode.LAVA) lavaSim.drag(pos, d) else sparkleSim.drag(pos, d)
                                prev = pos
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                                pos = c.position
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE") val tick = frame // redraw every frame
            val t = animT
            val c = color.shiftHue(musicHue)
            when (mode) {
                Mode.SOLID -> drawSolid(c)
                Mode.BREATHE -> drawBreathe(t, c, bpm)
                Mode.RAINBOW -> drawRainbow(t, bpm, musicHue)
                Mode.LAVA -> {
                    lavaSim.ensure(size.width, size.height, density)
                    drawLava(lavaSim, c, musicBass)
                }
                Mode.SPARKLE -> {
                    sparkleSim.ensure(size.width, size.height, density)
                    drawSparkles(sparkleSim, c)
                }
                Mode.MUSIC -> drawMusic(bands, level, color)
            }
            // Extra dimming below the screen's minimum brightness + sleep fade-out.
            // With music, the light breathes slightly brighter on the bass.
            val dim = ((1f - brightness) * 0.85f - 0.15f * musicBass).coerceIn(0f, 1f)
            val alpha = 1f - (1f - dim) * fade
            drawRect(Color.Black.copy(alpha = alpha.coerceIn(0f, 1f)))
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
                                        width = if (c.toArgb() == color.toArgb()) 3.dp else 1.dp,
                                        color = if (c.toArgb() == color.toArgb()) Color.White else Color(0x55FFFFFF),
                                        shape = CircleShape,
                                    )
                                    .clickable { color = c }
                            )
                        }
                    }
                    val hsv = color.toHsv()
                    LabeledSlider(
                        label = "גוון",
                        value = hsv[0],
                        range = 0f..359f,
                        valueText = "",
                    ) { h -> color = Color.hsv(h, if (hsv[1] < 0.3f) 0.85f else hsv[1], 1f) }
                    LabeledSlider(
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

                SectionTitle("כיבוי אוטומטי")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sleepOptions.forEach { m ->
                        Chip(if (m == 0) "ללא" else "$m דק׳", selected = m == sleepMinutes) {
                            sleepMinutes = m
                            sleepEndAt = if (m == 0) 0L else System.currentTimeMillis() + m * 60_000L
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    if (interactive) "הקש על המסך להסתרת הפקדים. אחר כך: נגיעה מפוצצת, גרירה דוחפת, לחיצה ארוכה מחזירה את הפקדים"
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
