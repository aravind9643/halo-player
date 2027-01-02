package io.aravind9643.vxplayer.feature.player.engine

import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import io.aravind9643.vxplayer.data.model.AspectRatioMode
import io.aravind9643.vxplayer.data.model.SubtitleEdge
import io.aravind9643.vxplayer.data.model.SubtitleStyleSettings
import io.aravind9643.vxplayer.data.model.VideoFilterSettings

/** How the picture is placed on screen. */
data class PictureTransform(
    val aspect: AspectRatioMode = AspectRatioMode.FIT,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val mirrored: Boolean = false,
    val rotationDegrees: Int = 0,
    val filter: VideoFilterSettings = VideoFilterSettings(),
)

/**
 * Shows the video and its subtitles.
 *
 * Normally draws into a SurfaceView, which is cheapest and keeps HDR. Colour filters, mirroring and rotation
 * need a TextureView, so the view switches to one only while such an effect is on.
 */
@SuppressLint("ViewConstructor")
@OptIn(UnstableApi::class)
class PlayerVideoView(context: Context) : FrameLayout(context) {
    private val frame = AspectRatioFrameLayout(context)
    private val subtitles = SubtitleView(context)

    /** Subtitles that come as pictures are made for the video's own frame, so they have to lie exactly on it. */
    private val drawn = SubtitleView(context)
    private var textSize = 0f
    private var surface: View? = null
    private var player: Player? = null
    private var transform = PictureTransform()
    private var videoAspect = 0f

    /** Whether the picture glides to a new shape or angle instead of jumping there. */
    var smooth = false

    /** Where the picture was when its shape changed; [glide] starts from there once the new layout is known. */
    private var glideFrom: Pose? = null
    private var glide: ValueAnimator? = null
    private var stretchX = 1f
    private var stretchY = 1f
    private var turn = 0f

    private class Pose(val width: Float, val height: Float, val rotation: Float)

    init {
        setBackgroundColor(Color.BLACK)
        clipChildren = true
        addView(frame, LayoutParams(MATCH_PARENT, MATCH_PARENT, android.view.Gravity.CENTER))
        frame.addView(drawn, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(subtitles, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            applyScale()
            startGlide()
        }
        useSurface(texture = false)
    }

    fun attach(newPlayer: Player?) {
        if (player === newPlayer) return
        detach()
        player = newPlayer
        connect()
    }

    /** Lets go of the player without disturbing a surface another view has set meanwhile. */
    fun detach() {
        when (val s = surface) {
            is SurfaceView -> player?.clearVideoSurfaceView(s)
            is TextureView -> player?.clearVideoTextureView(s)
        }
        player = null
    }

    private fun connect() {
        when (val s = surface) {
            is SurfaceView -> player?.setVideoSurfaceView(s)
            is TextureView -> player?.setVideoTextureView(s)
        }
    }

    private fun useSurface(texture: Boolean) {
        if (surface != null && (surface is TextureView) == texture) return
        val current = player
        detach()
        surface?.let(frame::removeView)
        surface = if (texture) TextureView(context) else SurfaceView(context)
        frame.addView(surface, 0, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        player = current
        connect()
    }

    fun setVideoAspect(width: Int, height: Int) {
        videoAspect = if (width > 0 && height > 0) width.toFloat() / height else 0f
        applyAspect()
    }

    fun setTransform(next: PictureTransform) {
        if (next == transform) return
        if (smooth && frame.width > 0 && (next.aspect != transform.aspect || next.rotationDegrees != transform.rotationDegrees)) {
            glideFrom = Pose(frame.width * abs(frame.scaleX), frame.height * abs(frame.scaleY), frame.rotation)
        }
        transform = next
        useSurface(texture = !next.filter.isDefault || next.mirrored || next.rotationDegrees != 0)
        (surface as? TextureView)?.setLayerType(
            LAYER_TYPE_HARDWARE,
            if (next.filter.isDefault) null
            else Paint().apply { colorFilter = ColorMatrixColorFilter(next.filter.toColorMatrix()) },
        )
        applyAspect()
        applyScale()
        if (!frame.isLayoutRequested) startGlide()
    }

    /** The layout is already the new one, so the picture is drawn in its old shape first and then let go. */
    private fun startGlide() {
        val from = glideFrom ?: return
        glideFrom = null
        glide?.cancel()
        stretchX = 1f
        stretchY = 1f
        turn = 0f
        applyScale()
        val wide = frame.width * abs(frame.scaleX)
        val tall = frame.height * abs(frame.scaleY)
        if (wide <= 0f || tall <= 0f) return
        val startX = from.width / wide
        val startY = from.height / tall
        // The short way round: from 270° on to 0° is a quarter turn, not three back.
        val startTurn = ((from.rotation - transform.rotationDegrees) % 360f + 540f) % 360f - 180f
        glide = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 280
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                val left = it.animatedValue as Float
                stretchX = 1f + (startX - 1f) * left
                stretchY = 1f + (startY - 1f) * left
                turn = startTurn * left
                applyScale()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        glide?.end()
        super.onDetachedFromWindow()
    }

    private fun applyAspect() {
        frame.resizeMode = when (transform.aspect) {
            AspectRatioMode.FILL_CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        frame.setAspectRatio(transform.aspect.ratio ?: videoAspect)
    }

    private fun applyScale() {
        val sideways = transform.rotationDegrees % 180 != 0
        // The frame was laid out for an upright picture. Turned on its side it has to fit, fill or stretch anew.
        var scaleX = transform.zoom
        var scaleY = transform.zoom
        if (sideways && frame.width > 0 && frame.height > 0) {
            val across = width.toFloat() / frame.height
            val down = height.toFloat() / frame.width
            scaleX *= when (transform.aspect) {
                AspectRatioMode.STRETCH -> down
                AspectRatioMode.FILL_CROP -> maxOf(across, down)
                else -> minOf(across, down)
            }
            scaleY *= when (transform.aspect) {
                AspectRatioMode.STRETCH -> across
                AspectRatioMode.FILL_CROP -> maxOf(across, down)
                else -> minOf(across, down)
            }
        }
        // Keep the picture's edge from being dragged past the screen's edge.
        val shownWidth = if (sideways) frame.height * scaleY else frame.width * scaleX
        val shownHeight = if (sideways) frame.width * scaleX else frame.height * scaleY
        val maxX = ((shownWidth - width) / 2f).coerceAtLeast(0f)
        val maxY = ((shownHeight - height) / 2f).coerceAtLeast(0f)
        frame.rotation = transform.rotationDegrees + turn
        frame.scaleX = (if (transform.mirrored && !sideways) -scaleX else scaleX) * stretchX
        frame.scaleY = (if (transform.mirrored && sideways) -scaleY else scaleY) * stretchY
        frame.translationX = transform.panX.coerceIn(-maxX, maxX)
        frame.translationY = transform.panY.coerceIn(-maxY, maxY)
        placeDrawn(shownWidth, shownHeight, sideways)
    }

    /** Where the picture runs off the screen its subtitles would too, so they shrink to the part that can be seen. They never mirror. */
    private fun placeDrawn(shownWidth: Float, shownHeight: Float, sideways: Boolean) {
        val fit = if (shownWidth <= 0f || shownHeight <= 0f) 1f else minOf(1f, width / shownWidth, height / shownHeight)
        drawn.scaleX = if (transform.mirrored && !sideways) -fit else fit
        drawn.scaleY = if (transform.mirrored && sideways) -fit else fit
        if (fit < 1f && frame.scaleX != 0f && frame.scaleY != 0f) {
            // Back to the middle of the screen, seen from inside a picture that may be turned.
            val angle = Math.toRadians(-frame.rotation.toDouble())
            val x = -frame.translationX
            val y = -frame.translationY
            drawn.translationX = ((x * cos(angle) - y * sin(angle)) / frame.scaleX).toFloat()
            drawn.translationY = ((x * sin(angle) + y * cos(angle)) / frame.scaleY).toFloat()
        } else {
            drawn.translationX = 0f
            drawn.translationY = 0f
        }
    }

    private var shownText: List<Cue> = emptyList()
    private var shownSecond = ""

    /** [second] goes to the top of the screen, out of the way of the others. */
    fun setCues(cues: List<Cue>, second: String = "") {
        val (pictures, text) = cues.partition { it.bitmap != null }
        drawn.setCues(pictures)
        if (text == shownText && second == shownSecond) return
        shownText = text
        shownSecond = second
        val above = if (second.isEmpty()) emptyList() else listOf(
            Cue.Builder().setText(second).setLine(0f, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_START).build(),
        )
        subtitles.setCues(text + above)
    }

    /** About where the text at the bottom is, in window coordinates, with room for a finger. Null while there is none to move. */
    fun textBounds(): RectF? {
        val cues = shownText.filter { it.line == Cue.DIMEN_UNSET && !it.text.isNullOrBlank() }
        if (cues.isEmpty() || width == 0 || subtitles.visibility != View.VISIBLE) return null
        val paint = TextPaint().apply { textSize = this@PlayerVideoView.textSize }
        val text = cues.joinToString("\n") { it.text.toString() }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).build()
        val wide = (0 until layout.lineCount).maxOf { layout.getLineWidth(it) }
        val room = 24 * resources.displayMetrics.density
        val bottom = (height - subtitles.paddingBottom).toFloat()
        val at = IntArray(2).also(::getLocationInWindow)
        return RectF((width - wide) / 2 - room, bottom - layout.height - room, (width + wide) / 2 + room, bottom + room).apply { offset(at[0].toFloat(), at[1].toFloat()) }
    }

    fun setSubtitlesVisible(visible: Boolean) {
        subtitles.visibility = if (visible) View.VISIBLE else View.GONE
        drawn.visibility = subtitles.visibility
    }

    fun setSubtitleStyle(style: SubtitleStyleSettings, liftDp: Float) {
        val box = if (style.edge == SubtitleEdge.BOX) {
            Color.argb((style.backgroundOpacity * 255).toInt().coerceIn(0, 255), 0, 0, 0)
        } else {
            Color.TRANSPARENT
        }
        subtitles.setApplyEmbeddedStyles(style.keepEmbeddedStyle)
        subtitles.setApplyEmbeddedFontSizes(false)
        subtitles.setStyle(
            CaptionStyleCompat(
                style.colorArgb.toInt(),
                box,
                Color.TRANSPARENT,
                when (style.edge) {
                    SubtitleEdge.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
                    SubtitleEdge.SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
                    else -> CaptionStyleCompat.EDGE_TYPE_NONE
                },
                Color.BLACK,
                if (style.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT,
            ),
        )
        subtitles.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, style.fontSizeSp)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, style.fontSizeSp, resources.displayMetrics)
        val density = resources.displayMetrics.density
        // A height chosen on a tall screen must not leave a wide one.
        val bottomPx = (style.bottomPaddingDp * density).coerceAtMost((if (height > 0) height else resources.displayMetrics.heightPixels) * 0.8f) + liftDp * density
        // The bar at the top is lower than the one at the bottom.
        subtitles.setPadding(0, ((16 + liftDp * 0.8f) * density).toInt(), 0, bottomPx.toInt())
        subtitles.setBottomPaddingFraction(0f)
    }

    /** Takes a picture of the current frame at the video's own size. Must be called on the main thread. */
    fun capture(videoWidth: Int, videoHeight: Int, onResult: (Bitmap?) -> Unit) {
        if (videoWidth <= 0 || videoHeight <= 0) return onResult(null)
        when (val s = surface) {
            is TextureView -> onResult(s.getBitmap(videoWidth, videoHeight)?.let(::withEffects))
            is SurfaceView -> {
                if (!s.holder.surface.isValid) return onResult(null)
                val bitmap = Bitmap.createBitmap(videoWidth, videoHeight, Bitmap.Config.ARGB_8888)
                PixelCopy.request(
                    s, bitmap,
                    { result -> onResult(bitmap.takeIf { result == PixelCopy.SUCCESS }) },
                    Handler(Looper.getMainLooper()),
                )
            }
            else -> onResult(null)
        }
    }

    private fun withEffects(source: Bitmap): Bitmap {
        val matrix = Matrix().apply {
            if (transform.mirrored) postScale(-1f, 1f)
            postRotate(transform.rotationDegrees.toFloat())
        }
        val turned = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        val out = Bitmap.createBitmap(turned.width, turned.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(transform.filter.toColorMatrix()) }
        Canvas(out).drawBitmap(turned, 0f, 0f, paint)
        return out
    }
}
