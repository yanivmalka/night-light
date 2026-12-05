package com.yanivmalka.nightlight.family

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import com.yanivmalka.nightlight.Projector
import com.yanivmalka.nightlight.TextBudget
import java.util.UUID
import kotlin.math.sin
import kotlin.random.Random

/** Family photos and videos chosen by the parent, copied into the app's private storage. */
object Photos {
    private val cache = HashMap<String, ImageBitmap>()
    private val thumbs = HashMap<String, ImageBitmap>()

    private fun dir(context: Context) = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(context: Context, name: String) = File(dir(context), name)

    fun isVideo(name: String) = name.endsWith(".mp4")

    /** copies a picked photo or video into the app; returns the stored file name or null */
    fun importMedia(context: Context, uri: Uri): String? {
        val type = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: ""
        return if (type.startsWith("video")) importVideo(context, uri) else importPhoto(context, uri)
    }

    private fun importVideo(context: Context, uri: Uri): String? = runCatching {
        val len = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        if (len > 300L * 1024 * 1024) return null // very long videos are not copied
        val name = UUID.randomUUID().toString() + ".mp4"
        val f = File(dir(context), name)
        context.contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { inp.copyTo(it) } } ?: return null
        name
    }.getOrNull()

    /** The way the camera held the phone (EXIF), so the picture is stored the right way up. */
    private fun orientation(context: Context, uri: Uri): Int {
        val exif = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        if (exif != ExifInterface.ORIENTATION_NORMAL && exif != ExifInterface.ORIENTATION_UNDEFINED) return exif
        // some galleries keep the rotation in the media database instead
        val deg = runCatching {
            context.contentResolver.query(uri, arrayOf("orientation"), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) else 0
            }
        }.getOrNull() ?: 0
        return when ((deg % 360 + 360) % 360) {
            90 -> ExifInterface.ORIENTATION_ROTATE_90
            180 -> ExifInterface.ORIENTATION_ROTATE_180
            270 -> ExifInterface.ORIENTATION_ROTATE_270
            else -> ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun orient(bmp: Bitmap, o: Int): Bitmap {
        val m = Matrix()
        when (o) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun save(context: Context, bmp: Bitmap): String {
        val name = UUID.randomUUID().toString() + ".jpg"
        File(dir(context), name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return name
    }

    /** copies a picked photo into the app (downscaled, the right way up); returns the stored file name or null */
    fun importPhoto(context: Context, uri: Uri): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 640) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        save(context, orient(bmp, orientation(context, uri)))
    }.getOrNull()

    /** Turns a stored photo a quarter turn clockwise; returns the new file name (or null). */
    fun rotate(context: Context, name: String): String? = runCatching {
        val bmp = BitmapFactory.decodeFile(File(dir(context), name).path) ?: return null
        val out = save(context, orient(bmp, ExifInterface.ORIENTATION_ROTATE_90))
        delete(context, name)
        out
    }.getOrNull()

    fun delete(context: Context, name: String) {
        cache.remove(name)
        thumbs.remove(name)
        File(dir(context), name).delete()
    }

    fun load(context: Context, name: String): ImageBitmap? = cache[name] ?: runCatching {
        BitmapFactory.decodeFile(File(dir(context), name).path)?.asImageBitmap()
    }.getOrNull()?.also { cache[name] = it }

    /** A small picture for the parent's list (a video's first frame). */
    fun thumbnail(context: Context, name: String): ImageBitmap? {
        if (!isVideo(name)) return load(context, name)
        return thumbs[name] ?: runCatching {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(File(dir(context), name).path)
                r.getFrameAtTime(0)?.let { f ->
                    val k = 160f / maxOf(f.width, f.height)
                    Bitmap.createScaledBitmap(f, (f.width * k).toInt().coerceAtLeast(1), (f.height * k).toInt().coerceAtLeast(1), true)
                }
            } finally {
                r.release()
            }
        }.getOrNull()?.asImageBitmap()?.also { thumbs[name] = it }
    }
}

/**
 * Everything the parent layer adds on top of the child's lava world:
 * gentle letters/numbers/exercises, projected family photos and videos, and catchable stars.
 * Touches pass through to the world except on a star or on an exercise.
 *
 * @param calm 0..1 — 1 = awake and playing, 0 = falling asleep (everything fades away)
 * @param sleeping true while the sleep timer runs: no stars then
 */
@Composable
fun ChildLayer(child: ChildProfile, calm: Float, sleeping: Boolean, onStar: () -> Unit) {
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        if (child.featureOn(ChallengesFeature)) ChallengeFloat(child, w, h, calm)
        if (child.featureOn(ProjectionFeature) && child.photos.isNotEmpty()) ProjectionTimeline(context, child, calm)
        if (child.featureOn(StarsFeature) && !sleeping && child.starsPerNight > 0) StarFloat(child, w, h, calm, onStar)
    }
}

/**
 * One item at a time rises slowly through the lava, glows, and fades.
 * An exercise ("2 + 3 = ?") shows its answer when touched, or by itself after a few seconds —
 * enough time for the child to notice it, think, and touch.
 */
@Composable
private fun ChallengeFloat(child: ChildProfile, w: Dp, h: Dp, calm: Float) {
    var item by remember { mutableStateOf<ChallengeItem?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var p by remember { mutableFloatStateOf(0f) } // 0..1 life of the item
    var x by remember { mutableFloatStateOf(0.5f) }
    LaunchedEffect(child.id, child.challenges, child.birthYear, child.birthMonth, child.ageYears) {
        delay(6_000)
        while (isActive) {
            // one text on the screen at a time (sometimes two): wait while the sky has a message
            if (TextBudget.sky >= 2 || (TextBudget.sky == 1 && Random.nextFloat() > 0.3f)) {
                delay(4_000)
                continue
            }
            val next = ChallengeContent.next(child)
            if (next == null) {
                delay(10_000)
                continue
            }
            item = next
            revealed = false
            TextBudget.challenge = true
            x = 0.2f + Random.nextFloat() * 0.6f
            val life = if (next.answer != null) 16f else 11f
            val revealAt = 7f
            var t = 0f
            var last = withFrameNanos { it }
            while (t < life && isActive) {
                withFrameNanos { now ->
                    t += ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    last = now
                    p = t / life
                    if (next.answer != null && !revealed && t >= revealAt) revealed = true
                }
            }
            item = null
            TextBudget.challenge = false
            delay((9_000 + Random.nextInt(8_000)).toLong())
        }
    }
    DisposableEffect(Unit) { onDispose { TextBudget.challenge = false } }
    val cur = item ?: return
    val alpha = (sin(Math.PI * p).toFloat() * 0.85f * calm).coerceIn(0f, 1f)
    if (alpha <= 0.01f) return
    val text = if (revealed && cur.answer != null) cur.answer else cur.text
    Column(
        Modifier
            .offset(x = w * x - 90.dp, y = h * (0.75f - 0.35f * p) - 60.dp)
            .size(180.dp, 120.dp)
            .graphicsLayer { this.alpha = alpha }
            .then(
                if (cur.answer != null && !revealed) Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { revealed = true } else Modifier
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text,
            color = if (revealed && cur.answer != null) Color(0xFFFFE08A) else Color(0xFFFFF3D6),
            fontSize = if (text.length <= 2) 64.sp else if (text.length <= 6) 40.sp else 30.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        if (cur.caption.isNotEmpty()) Text(cur.caption, color = Color(0xCCFFE6B0), fontSize = 20.sp, maxLines = 1)
    }
}

/**
 * The order and timing of the projected photos and videos. It only decides WHAT the projector
 * shows and how strongly; the main canvas paints it onto the clouds and bubbles ([Projector]).
 */
@Composable
private fun ProjectionTimeline(context: Context, child: ChildProfile, calm: Float) {
    val calmNow by rememberUpdatedState(calm)
    DisposableEffect(Unit) { onDispose { Projector.clear() } }
    LaunchedEffect(child.id, child.photos) {
        delay(15_000)
        var index = 0
        while (isActive) {
            if (child.photos.isEmpty()) break
            val name = child.photos[index % child.photos.size]
            index++
            val video = Photos.isVideo(name)
            Projector.videoEnded = false
            if (video) {
                Projector.image = null
                Projector.videoFile = Photos.file(context, name)
            } else {
                Projector.image = withContext(Dispatchers.IO) { Photos.load(context, name) }
            }
            // a photo stays 16 seconds; a video plays to its end (at most a minute)
            var life = if (video) 60f else 16f
            var t = 0f
            var last = withFrameNanos { it }
            while (t < life && isActive) {
                withFrameNanos { now ->
                    t += ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    last = now
                    if (video && Projector.videoEnded && life > t + 2.5f) life = t + 2.5f
                    val fade = minOf(1f, t / 2.5f, (life - t) / 2.5f).coerceIn(0f, 1f)
                    Projector.alpha = fade * calmNow
                }
            }
            Projector.clear()
            delay((25_000 + Random.nextInt(20_000)).toLong())
        }
    }
}

/** Now and then (only before sleep) a star glides across the sky; catching it gives a reward. */
@Composable
private fun StarFloat(child: ChildProfile, w: Dp, h: Dp, calm: Float, onStar: () -> Unit) {
    var shownTonight by remember(child.id) { mutableStateOf(0) }
    var active by remember { mutableStateOf(false) }
    var p by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0.2f) }
    var reward by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(child.id, child.starsPerNight) {
        delay(40_000)
        while (isActive && shownTonight < child.starsPerNight) {
            y = 0.1f + Random.nextFloat() * 0.3f
            active = true
            shownTonight++
            val life = 9f
            var t = 0f
            var last = withFrameNanos { it }
            while (t < life && active && isActive) {
                withFrameNanos { now ->
                    t += ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    last = now
                    p = t / life
                }
            }
            active = false
            delay((70_000 + Random.nextInt(80_000)).toLong())
        }
    }
    LaunchedEffect(reward) {
        if (reward != null) {
            delay(3_500)
            reward = null
        }
    }
    if (active && calm > 0.5f) {
        val tw = 1f + 0.15f * sin(p * 40f)
        Box(
            Modifier
                .offset(x = w * (1.05f - 1.1f * p) - 36.dp, y = h * y + (sin(p * 7f) * 30f).dp)
                .size(72.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    active = false
                    reward = child.favorites.ifEmpty { listOf("🌟") }.random()
                    onStar()
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("⭐", fontSize = 44.sp, modifier = Modifier.graphicsLayer { scaleX = tw; scaleY = tw })
        }
    }
    reward?.let { r ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(200.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0x66FFE08A), Color.Transparent))),
                contentAlignment = Alignment.Center,
            ) {
                Text(r, fontSize = if (r.length <= 2) 96.sp else 36.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
