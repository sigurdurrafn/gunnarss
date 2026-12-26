package com.gunnarss.kaleidoscope

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import com.gunnarss.kaleidoscope.Renderer as SceneRenderer

@SuppressLint("ViewConstructor")
class KaleidoscopeView(
    context: Context,
    private val scene: Scene,
    private val sound: () -> Sound,
    private val onTap: () -> Unit,
) : GLSurfaceView(context) {
    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            onTap()
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            scene.stir(-distanceX / width, distanceY / width)
            return true
        }
    }).apply {
        // A slow tap is still a tap.
        setIsLongpressEnabled(false)
    }

    /** A square bitmap with a 2x2 grid of photos. */
    @Volatile
    var photos: Bitmap? = null

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        preserveEGLContextOnPause = true
        setRenderer(FrameLoop())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // More pixels than this cost battery without looking any sharper. The display scales the result up.
        val scale = minOf(1f, MAX_SHORT_SIDE / minOf(w, h).coerceAtLeast(1))
        holder.setFixedSize((w * scale).toInt(), (h * scale).toInt())
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = gestures.onTouchEvent(event)

    private inner class FrameLoop : GLSurfaceView.Renderer {
        private lateinit var gpu: GlesGpu
        private lateinit var renderer: SceneRenderer
        private var photoTexture: Int? = null
        private var uploaded: Bitmap? = null
        private var lastFrame = 0L

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            // Everything from an earlier context is gone.
            gpu = GlesGpu()
            renderer = SceneRenderer(gpu)
            photoTexture = null
            uploaded = null
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = renderer.resize(width, height)

        override fun onDrawFrame(gl: GL10?) {
            uploadPhotos()
            val now = System.nanoTime()
            val elapsed = (now - lastFrame) / 1e9f
            lastFrame = now
            scene.update(elapsed, sound(), hasPhotos = photoTexture != null)
            renderer.draw(scene, photoTexture)
        }

        private fun uploadPhotos() {
            val bitmap = photos
            if (bitmap === uploaded) return
            photoTexture?.let(gpu::deleteTexture)
            photoTexture = bitmap?.let(gpu::createTexture)
            uploaded = bitmap
        }
    }

    private companion object {
        const val MAX_SHORT_SIDE = 1080f
    }
}
