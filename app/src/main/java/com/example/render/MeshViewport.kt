package com.example.render

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.math.Vec3
import com.example.core.model.SceneState
import kotlin.math.cos
import kotlin.math.sin

class MeshGLSurfaceView(
    context: Context,
    val renderer: MeshGLRenderer,
    private val onTapVertexPick: ((String, Int) -> Unit)? = null,
) : GLSurfaceView(context) {

    private var lastX = 0f
    private var lastY = 0f
    private var isScaling = false
    private var tapCallback: ((String, Int) -> Unit)? = onTapVertexPick

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val next = (renderer.orbitDistance / detector.scaleFactor).coerceIn(1.3f, 20f)
                renderer.orbitDistance = next
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val cb = tapCallback ?: return false
                val picked = renderer.pickNearestVertex(e.x, e.y, width.toFloat(), height.toFloat())
                if (picked != null) {
                    cb(picked.first, picked.second)
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                resetCamera()
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    fun updateTapCallback(cb: ((String, Int) -> Unit)?) {
        tapCallback = cb
    }

    fun resetCamera() {
        renderer.orbitYawDeg = 38f
        renderer.orbitPitchDeg = 24f
        renderer.orbitDistance = 5.4f
        renderer.target = Vec3(0f, 0.9f, 0f)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isScaling && event.pointerCount == 1) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    renderer.orbitYawDeg = (renderer.orbitYawDeg + dx * 0.42f) % 360f
                    renderer.orbitPitchDeg = (renderer.orbitPitchDeg + dy * 0.35f).coerceIn(-80f, 80f)
                } else if (event.pointerCount >= 2) {
                    // Two-finger pan
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    val yawRad = Math.toRadians(renderer.orbitYawDeg.toDouble())
                    val panSpeed = renderer.orbitDistance * 0.0018f
                    val rightX = -sin(yawRad).toFloat()
                    val rightZ = cos(yawRad).toFloat()
                    renderer.target = Vec3(
                        renderer.target.x - rightX * dx * panSpeed,
                        (renderer.target.y + dy * panSpeed).coerceIn(-2f, 5f),
                        renderer.target.z - rightZ * dx * panSpeed,
                    )
                }
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isScaling = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }
}

@Composable
fun MeshViewport(
    scene: SceneState,
    resetTrigger: Int,
    showVertexMarker: Boolean,
    onTapPick: ((String, Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (LocalInspectionMode.current) return

    val renderer = remember { MeshGLRenderer() }
    renderer.sceneState = scene
    renderer.showVertexMarker = showVertexMarker

    val lifecycleOwner = LocalLifecycleOwner.current
    var glViewRef = remember { arrayOfNulls<MeshGLSurfaceView>(1) }
    var lastReset = remember { intArrayOf(resetTrigger) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> glViewRef[0]?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            MeshGLSurfaceView(ctx, renderer, onTapPick).also { glViewRef[0] = it }
        },
        update = { view ->
            view.renderer.sceneState = scene
            view.renderer.showVertexMarker = showVertexMarker
            view.updateTapCallback(onTapPick)
            if (lastReset[0] != resetTrigger) {
                lastReset[0] = resetTrigger
                view.resetCamera()
            }
        },
    )
}
