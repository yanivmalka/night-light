package com.yanivmalka.nightlight

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import kotlin.math.max
import kotlin.math.sin

/**
 * The projector: a family photo or video shone into the dream world. Like a real projector,
 * the picture is only seen where its light falls on something — a cloud, a lava bubble,
 * a shape or a creature — and takes that thing's shape.
 *
 * The child layer decides what is shown and when ([image], [alpha], [videoFile]);
 * the main canvas draws it with [drawProjection].
 */
object Projector {
    /** the picture now (a photo, or the latest frame of the video); null = nothing */
    @Volatile var image: ImageBitmap? = null
    /** 0..1 fade in / out */
    @Volatile var alpha = 0f
    /** a video to play into [image]; null = no video */
    var videoFile by mutableStateOf<File?>(null)
    /** the video reached its end (or could not be played) */
    @Volatile var videoEnded = false

    fun clear() {
        image = null
        alpha = 0f
        videoFile = null
        videoEnded = false
    }
}

/**
 * Plays the projector's video, silently, and copies its frames into [Projector.image].
 * Put it UNDER the main canvas: it is never seen directly.
 */
@Composable
fun ProjectorVideoSurface() {
    val file = Projector.videoFile ?: return
    key(file) {
        AndroidView(
            factory = { ctx -> VideoGrabber(ctx, file) },
            modifier = Modifier.size(200.dp),
        )
    }
}

private class VideoGrabber(context: android.content.Context, private val file: File) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var frame: Bitmap? = null
    private var frameImage: ImageBitmap? = null
    private var lastGrab = 0L
    private var vw = 0
    private var vh = 0

    init {
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
        val s = Surface(st)
        surface = s
        player = runCatching {
            MediaPlayer().apply {
                setDataSource(file.path)
                setSurface(s)
                setVolume(0f, 0f) // a night light: pictures only, no sound
                isLooping = false
                setOnVideoSizeChangedListener { _, w, h ->
                    vw = w
                    vh = h
                }
                setOnPreparedListener { it.start() }
                setOnCompletionListener { Projector.videoEnded = true }
                setOnErrorListener { _, _, _ ->
                    Projector.videoEnded = true
                    true
                }
                prepareAsync()
            }
        }.getOrElse {
            Projector.videoEnded = true
            null
        }
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}

    private var grabPending = false

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
        // this is called while drawing; the copy is made right after (getBitmap must not run inside a draw)
        if (grabPending) return
        val now = SystemClock.uptimeMillis()
        if (now - lastGrab < 40L || vw <= 0 || vh <= 0) return
        lastGrab = now
        grabPending = true
        post {
            grabPending = false
            grab()
        }
    }

    private fun grab() {
        if (player == null) return
        // a small copy is enough (it is drawn soft, on clouds and bubbles)
        val k = 480f / max(vw, vh)
        val bw = (vw * k).toInt().coerceAtLeast(2)
        val bh = (vh * k).toInt().coerceAtLeast(2)
        val old = frame
        val b: Bitmap = if (old != null && old.width == bw && old.height == bh) old else {
            Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).also {
                frame = it
                frameImage = it.asImageBitmap()
            }
        }
        runCatching { getBitmap(b) }
        Projector.image = frameImage
    }

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        runCatching { player?.release() }
        player = null
        surface?.release()
        surface = null
        return true
    }
}

/**
 * Draws the projected picture. The projector's frame covers most of the screen; the picture
 * shows only on the things inside it (soft edges), so it looks painted onto them.
 */
fun DrawScope.drawProjection(lava: LavaSim, world: WorldSim?) {
    val img = Projector.image ?: return
    val alpha = Projector.alpha.coerceIn(0f, 1f)
    if (alpha <= 0.01f || img.width <= 0 || img.height <= 0) return
    val w = size.width
    val h = size.height
    val ar = img.width.toFloat() / img.height
    var fw = w * 0.96f
    var fh = fw / ar
    if (fh > h * 0.8f) {
        fh = h * 0.8f
        fw = fh * ar
    }
    val left = (w - fw) / 2f
    val top = h * 0.45f - fh / 2f

    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, 0f, w, h), Paint())
        // 1. where the light falls: every surface inside the frame (soft round edges)
        fun spot(x: Float, y: Float, r: Float, a: Float = 1f) {
            if (r < 2f || a <= 0.01f) return
            if (x + r < left || x - r > left + fw || y + r < top || y - r > top + fh) return
            val c = Offset(x, y)
            drawCircle(
                Brush.radialGradient(0f to Color.Black.copy(alpha = a), 0.6f to Color.Black.copy(alpha = a), 1f to Color.Transparent, center = c, radius = r),
                radius = r, center = c,
            )
        }
        for (b in lava.blobs) if (b.alive) spot(b.x, b.y, b.r * b.grow * 0.95f)
        for (s in lava.shapes) {
            val a = (s.age / s.formTime).coerceIn(0f, 1f) * ((s.life - s.age) / 1.2f).coerceIn(0f, 1f)
            if (s.lineGap > 0f) continue
            for (p in s.parts) spot(s.partX(p), s.partY(p), p[2] * s.scale * 1.25f, a)
        }
        if (world != null) {
            for (c in world.clouds) {
                if (c.delay > 0f || c.kind == 2) continue
                val a = (c.age / 4f).coerceIn(0f, 1f) * ((c.life - c.age) / 5f).coerceIn(0f, 1f)
                for ((i, pf) in c.puffs.withIndex()) {
                    spot(c.x + pf[0] * c.size, c.y + pf[1] * c.size, pf[2] * c.size * c.holes[i], a)
                }
                if (c.kind == 1) spot(c.x, c.y, c.size * 0.8f, a)
            }
            for (s in world.swimmers) {
                val bobY = sin(s.x / (w * 0.08f) + s.bob) * s.scale * 0.08f
                for (pt in s.t.parts) {
                    if (pt[3] > 0f) continue
                    spot(s.x + pt[0] * s.scale * s.dir, s.y + bobY + pt[1] * s.scale, pt[2] * s.scale * 1.1f)
                }
            }
        }
        // 2. the picture, only where there is something to fall on
        drawImage(
            img,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(img.width, img.height),
            dstOffset = IntOffset(left.toInt(), top.toInt()),
            dstSize = IntSize(fw.toInt().coerceAtLeast(1), fh.toInt().coerceAtLeast(1)),
            alpha = 0.85f * alpha,
            blendMode = BlendMode.SrcIn,
        )
        // a warm wash of projector light over it
        drawRect(Color(0xFFFFF4E6).copy(alpha = 0.12f * alpha), blendMode = BlendMode.SrcAtop)
        canvas.restore()
    }
}
