package com.yanivmalka.nightlight.family

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.runtime.LaunchedEffect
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
import java.util.UUID
import kotlin.math.sin
import kotlin.random.Random

/** Family photos chosen by the parent, copied (downscaled) into the app's private storage. */
object Photos {
    private val cache = HashMap<String, ImageBitmap>()

    private fun dir(context: Context) = File(context.filesDir, "photos").apply { mkdirs() }

    /** copies a picked photo into the app; returns the stored file name or null */
    fun importPhoto(context: Context, uri: Uri): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 640) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val name = UUID.randomUUID().toString() + ".jpg"
        File(dir(context), name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        name
    }.getOrNull()

    fun delete(context: Context, name: String) {
        cache.remove(name)
        File(dir(context), name).delete()
    }

    fun load(context: Context, name: String): ImageBitmap? = cache[name] ?: runCatching {
        BitmapFactory.decodeFile(File(dir(context), name).path)?.asImageBitmap()
    }.getOrNull()?.also { cache[name] = it }
}

/**
 * Everything the parent layer adds on top of the child's lava world:
 * gentle letters/numbers/objects, projected family photos, and catchable stars.
 * Touches pass through to the world except on a star.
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
        if (child.featureOn(ProjectionFeature) && child.photos.isNotEmpty()) ProjectionFloat(context, child, w, h, calm)
        if (child.featureOn(StarsFeature) && !sleeping && child.starsPerNight > 0) StarFloat(child, w, h, calm, onStar)
    }
}

/** One item at a time rises slowly through the lava, glows, and fades. */
@Composable
private fun ChallengeFloat(child: ChildProfile, w: Dp, h: Dp, calm: Float) {
    var item by remember { mutableStateOf<Pair<String, String>?>(null) }
    var p by remember { mutableFloatStateOf(0f) } // 0..1 life of the item
    var x by remember { mutableFloatStateOf(0.5f) }
    LaunchedEffect(child.id, child.challenges, child.birthYear, child.birthMonth, child.ageYears) {
        delay(6_000)
        while (isActive) {
            item = ChallengeContent.next(child)
            x = 0.2f + Random.nextFloat() * 0.6f
            val life = 11f
            var t = 0f
            var last = withFrameNanos { it }
            while (t < life && isActive) {
                withFrameNanos { now ->
                    t += ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    last = now
                    p = t / life
                }
            }
            item = null
            delay((9_000 + Random.nextInt(8_000)).toLong())
        }
    }
    val cur = item ?: return
    val alpha = (sin(Math.PI * p).toFloat() * 0.85f * calm).coerceIn(0f, 1f)
    if (alpha <= 0.01f) return
    Column(
        Modifier
            .offset(x = w * x - 70.dp, y = h * (0.75f - 0.35f * p) - 60.dp)
            .size(140.dp, 120.dp)
            .graphicsLayer { this.alpha = alpha },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            cur.first,
            color = Color(0xFFFFF3D6),
            fontSize = if (cur.first.length <= 2) 64.sp else if (cur.first.length <= 6) 40.sp else 30.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        if (cur.second.isNotEmpty()) Text(cur.second, color = Color(0xCCFFE6B0), fontSize = 20.sp, maxLines = 1)
    }
}

/** A family photo appears softly inside a bubble / on a cloud / in the moon and drifts. */
@Composable
private fun ProjectionFloat(context: Context, child: ChildProfile, w: Dp, h: Dp, calm: Float) {
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    var p by remember { mutableFloatStateOf(0f) }
    var x by remember { mutableFloatStateOf(0.5f) }
    LaunchedEffect(child.id, child.photos) {
        delay(15_000)
        var index = 0
        while (isActive) {
            if (child.photos.isEmpty()) break
            val name = child.photos[index % child.photos.size]
            index++
            photo = withContext(Dispatchers.IO) { Photos.load(context, name) }
            x = 0.25f + Random.nextFloat() * 0.5f
            val life = 16f
            var t = 0f
            var last = withFrameNanos { it }
            while (t < life && isActive) {
                withFrameNanos { now ->
                    t += ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    last = now
                    p = t / life
                }
            }
            photo = null
            delay((25_000 + Random.nextInt(20_000)).toLong())
        }
    }
    val img = photo ?: return
    val alpha = (sin(Math.PI * p).toFloat() * calm).coerceIn(0f, 1f)
    if (alpha <= 0.01f) return
    val style = child.projection
    val px = x + sin(p * 6f) * 0.03f
    val py = when (style) {
        ProjectionStyle.CLOUD -> 0.16f + 0.04f * p
        ProjectionStyle.MOON -> 0.13f
        ProjectionStyle.BUBBLE -> 0.62f - 0.3f * p
    }
    val wobble = sin(p * 5f) * 7f
    // Like a projector: a faint beam of light rises from below, and the photo is painted
    // ONTO the shape (cloud / bubble / moon) — soft edges, no frame, part of the world.
    Canvas(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
        val unit = minOf(size.width, size.height) * 0.42f
        val cx = size.width * px
        val cy = size.height * py
        val sw = if (style == ProjectionStyle.CLOUD) unit * 1.45f else unit
        val sh = unit
        val left = cx - sw / 2f
        val top = cy - sh / 2f
        val tint = when (style) {
            ProjectionStyle.CLOUD -> Color(0xFFFFF4E6)
            ProjectionStyle.MOON -> Color(0xFFFFE6A0)
            ProjectionStyle.BUBBLE -> Color(0xFFCDEBFF)
        }
        // puffs that make the shape: (x, y, r) as fractions of the shape box
        val puffs: List<FloatArray> = when (style) {
            ProjectionStyle.CLOUD -> listOf(
                floatArrayOf(0.30f, 0.58f, 0.25f), floatArrayOf(0.50f, 0.42f, 0.30f), floatArrayOf(0.70f, 0.55f, 0.25f),
                floatArrayOf(0.50f, 0.66f, 0.26f), floatArrayOf(0.15f, 0.68f, 0.16f), floatArrayOf(0.86f, 0.68f, 0.15f),
            )
            else -> listOf(floatArrayOf(0.5f, 0.5f, 0.5f))
        }
        fun puffCenter(f: FloatArray) = Offset(left + f[0] * sw, top + f[1] * sh)
        fun puffR(f: FloatArray) = f[2] * sw.coerceAtMost(sh * 1.45f) * (if (style == ProjectionStyle.CLOUD) 0.72f else 1f)

        // 1. the projector's beam, from the bottom of the screen to the shape
        val beam = Path().apply {
            moveTo(size.width * 0.5f - 12f, size.height)
            lineTo(size.width * 0.5f + 12f, size.height)
            lineTo(cx + sw * 0.45f, cy + sh * 0.2f)
            lineTo(cx - sw * 0.45f, cy + sh * 0.2f)
            close()
        }
        drawPath(beam, Brush.verticalGradient(listOf(tint.copy(alpha = 0.10f), tint.copy(alpha = 0.0f)), startY = cy, endY = size.height))

        // 2. the surface the light falls on
        puffs.forEach { f ->
            val r = puffR(f) * 1.08f
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.22f), Color.Transparent), puffCenter(f), r), r, puffCenter(f))
        }

        // 3. the photo, masked by the shape with soft edges
        val layer = Rect(0f, 0f, size.width, size.height)
        drawIntoCanvas { canvas ->
            canvas.saveLayer(layer, Paint())
            puffs.forEach { f ->
                val r = puffR(f)
                drawCircle(Brush.radialGradient(0.55f to Color.Black, 1f to Color.Transparent, center = puffCenter(f), radius = r), r, puffCenter(f))
            }
            // center-crop the photo into the shape box
            val ar = sw / sh
            val iw = img.width.toFloat()
            val ih = img.height.toFloat()
            val (srcW, srcH) = if (iw / ih > ar) (ih * ar) to ih else iw to (iw / ar)
            withTransform({ rotate(wobble * 0.3f, Offset(cx, cy)) }) {
                drawImage(
                    img,
                    srcOffset = IntOffset(((iw - srcW) / 2f).toInt(), ((ih - srcH) / 2f).toInt()),
                    srcSize = IntSize(srcW.toInt().coerceAtLeast(1), srcH.toInt().coerceAtLeast(1)),
                    dstOffset = IntOffset(left.toInt(), top.toInt()),
                    dstSize = IntSize(sw.toInt(), sh.toInt()),
                    alpha = 0.85f,
                    blendMode = BlendMode.SrcIn,
                )
            }
            // a warm wash of projector light over the picture
            drawRect(tint.copy(alpha = 0.18f), Offset(left, top), Size(sw, sh), blendMode = BlendMode.SrcAtop)
            canvas.restore()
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
