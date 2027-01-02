package io.aravind9643.vxplayer.feature.player.engine

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import io.aravind9643.vxplayer.MainActivity
import io.aravind9643.vxplayer.R

/** A small floating player above other apps: drag to move, pinch to resize, tap for buttons. */
class PopupPlayer(private val context: Context, private val controller: PlayerController) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var root: FrameLayout? = null
    private var scope: CoroutineScope? = null

    fun canShow(): Boolean = Settings.canDrawOverlays(context)

    fun show(): Boolean {
        if (root != null) return true
        val state = controller.state.value
        if (!canShow() || state.currentVideo == null || !controller.continueInBackground()) return false
        val density = context.resources.displayMetrics.density
        val screen = context.resources.displayMetrics
        val aspect = if (state.videoWidth > 0 && state.videoHeight > 0) state.videoWidth.toFloat() / state.videoHeight else 16f / 9f
        val startWidth = (minOf(screen.widthPixels, screen.heightPixels) * if (aspect >= 1f) 0.62f else 0.36f).toInt()

        @Suppress("DEPRECATION")
        val params = WindowManager.LayoutParams(
            startWidth, (startWidth / aspect).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (96 * density).toInt()
        }

        val video = PlayerVideoView(context)
        val controls = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(110, 0, 0, 0))
        }
        val view = FrameLayout(context).apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, 20 * density)
            }
            addView(video, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(controls, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var hideJob: Job? = null
        fun revealControls() {
            controls.visibility = View.VISIBLE
            hideJob?.cancel()
            hideJob = main.launch {
                delay(2_500)
                controls.visibility = View.GONE
            }
        }

        fun button(icon: Int, label: String, onClick: () -> Unit) = ImageButton(context).apply {
            setImageResource(icon)
            contentDescription = label
            background = null
            val pad = (12 * density).toInt()
            setPadding(pad, pad, pad, pad)
            setOnClickListener {
                onClick()
                revealControls()
            }
            controls.addView(this, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        button(R.drawable.ic_expand, "Back to full screen") { expand() }
        val playPause = button(R.drawable.ic_pause, "Pause") { controller.togglePlayPause() }
        button(R.drawable.ic_close, "Close") {
            hide()
            controller.close()
        }
        handleTouch(view, params, aspect, density, ::revealControls)

        runCatching { windows.addView(view, params) }.onFailure {
            main.cancel()
            return false
        }
        root = view
        scope = main
        controller.setPopup(true)
        revealControls()
        main.launch { controller.playerFlow.collect(video::attach) }
        main.launch { controller.cues.collect(video::setCues) }
        main.launch {
            controller.state.map { Triple(it.isPlaying, it.videoWidth, it.videoHeight) to it.currentVideo }
                .distinctUntilChanged()
                .collect { (now, current) ->
                    video.setVideoAspect(now.second, now.third)
                    playPause.setImageResource(if (now.first) R.drawable.ic_pause else R.drawable.ic_play)
                    playPause.contentDescription = if (now.first) "Pause" else "Play"
                    if (current == null) hide()
                }
        }
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun handleTouch(
        view: View, params: WindowManager.LayoutParams, aspect: Float, density: Float, onTap: () -> Unit,
    ) {
        val metrics = context.resources.displayMetrics
        var startX = 0
        var startY = 0
        val drag = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean {
                    startX = params.x
                    startY = params.y
                    return true
                }

                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    onTap()
                    return true
                }

                override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
                    if (e1 == null || e2.pointerCount > 1) return false
                    params.x = (startX + (e2.rawX - e1.rawX)).toInt().coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
                    params.y = (startY + (e2.rawY - e1.rawY)).toInt().coerceIn(0, (metrics.heightPixels - params.height).coerceAtLeast(0))
                    windows.updateViewLayout(view, params)
                    return true
                }
            },
        )
        val pinch = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val max = minOf(metrics.widthPixels, (metrics.heightPixels * aspect).toInt())
                    val width = (params.width * detector.scaleFactor).toInt().coerceIn((140 * density).toInt().coerceAtMost(max), max)
                    params.width = width
                    params.height = (width / aspect).toInt()
                    windows.updateViewLayout(view, params)
                    return true
                }
            },
        )
        view.setOnTouchListener { _, event ->
            pinch.onTouchEvent(event)
            drag.onTouchEvent(event)
            true
        }
    }

    private fun expand() {
        hide()
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
        )
    }

    fun hide() {
        val view = root ?: return
        root = null
        (view.getChildAt(0) as? PlayerVideoView)?.detach()
        runCatching { windows.removeView(view) }
        controller.setPopup(false)
        scope?.cancel()
        scope = null
    }
}
