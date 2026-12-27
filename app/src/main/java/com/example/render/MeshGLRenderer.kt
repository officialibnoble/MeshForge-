package com.example.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import com.example.core.geometry.TextureRefiner
import com.example.core.math.Mat4
import com.example.core.math.Vec3
import com.example.core.model.MeshData
import com.example.core.model.RenderMode
import com.example.core.model.SceneObject
import com.example.core.model.SceneState
import com.example.core.model.TexturePattern
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class MeshGLRenderer : GLSurfaceView.Renderer {

    @Volatile var sceneState: SceneState = SceneState()
    @Volatile var orbitYawDeg: Float = 38f
    @Volatile var orbitPitchDeg: Float = 24f
    @Volatile var orbitDistance: Float = 5.4f
    @Volatile var target: Vec3 = Vec3(0f, 0.9f, 0f)
    @Volatile var showVertexMarker: Boolean = false

    private var viewportWidth: Int = 1
    private var viewportHeight: Int = 1
    private var lastFrameTimeNs: Long = 0L

    private var mainProgram = 0
    private var lineProgram = 0
    private var skyProgram = 0

    // Cached GL buffers per object id
    private data class GpuMesh(
        val version: Long,
        val posBuf: FloatBuffer,
        val normBuf: FloatBuffer,
        val colBuf: FloatBuffer,
        val uvBuf: FloatBuffer,
        val idxBuf: ShortBuffer?,
        val wireIdxBuf: ShortBuffer?,
        val vertexCount: Int,
        val indexCount: Int,
        val wireIndexCount: Int,
    )

    private val meshCache = HashMap<String, GpuMesh>()
    private val patternTexCache = HashMap<TexturePattern, Int>()
    private val customTexCache = HashMap<String, Pair<Long, Int>>()
    private var gridBuf: FloatBuffer? = null
    private var gridVertCount = 0
    private var axesBuf: FloatBuffer? = null
    private var skyQuadBuf: FloatBuffer? = null
    private var lastVP: FloatArray = Mat4.identity()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        mainProgram = createProgram(MAIN_VERTEX_SHADER, MAIN_FRAGMENT_SHADER)
        lineProgram = createProgram(LINE_VERTEX_SHADER, LINE_FRAGMENT_SHADER)
        skyProgram = createProgram(SKY_VERTEX_SHADER, SKY_FRAGMENT_SHADER)

        buildGridGeometry()
        buildAxesGeometry()
        buildSkyQuad()
        meshCache.clear()
        patternTexCache.clear()
        customTexCache.clear()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        if (lastFrameTimeNs != 0L && sceneState.environment.turntable) {
            val dt = ((now - lastFrameTimeNs) / 1e9f).coerceIn(0f, 0.1f)
            orbitYawDeg = (orbitYawDeg + dt * 20f) % 360f
        }
        lastFrameTimeNs = now

        val scene = sceneState
        val env = scene.environment
        val sky = env.skybox

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Skybox gradient backdrop (no depth write)
        drawSkybox(sky.topHex, sky.bottomHex)

        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val proj = Mat4.perspective(env.fovDeg.coerceIn(28f, 78f), aspect, 0.1f, 80f)
        val eye = computeEyePosition()
        val view = Mat4.lookAt(eye, target, Vec3.UP)
        val vp = Mat4.multiply(proj, view)
        lastVP = vp

        // 2. Ground grid & axes
        if (env.showGrid) drawGrid(vp, sky.gridHex)
        if (env.showAxes) drawAxes(vp)

        // 3. Sun light direction from azimuth & elevation
        val az = Math.toRadians(env.sunAzimuthDeg.toDouble())
        val el = Math.toRadians(env.sunElevationDeg.toDouble())
        val lightDir = Vec3(
            (cos(el) * cos(az)).toFloat(),
            sin(el).toFloat(),
            (cos(el) * sin(az)).toFloat(),
        ).normalized()

        // Drop stale cache entries
        val activeIds = scene.objects.map { it.id }.toSet()
        meshCache.keys.retainAll(activeIds)

        // 4. Render scene objects
        val renderMode = scene.renderMode
        for (obj in scene.objects) {
            if (!obj.visible || obj.mesh.vertexCount == 0) continue
            val gpu = getOrUploadMesh(obj)
            val model = Mat4.composeTRS(obj.position, obj.rotationDeg, obj.scale)
            val mvp = Mat4.multiply(vp, model)
            val isSelected = obj.id == scene.selectedObject?.id

            if (obj.doubleSided || renderMode == RenderMode.WIREFRAME) {
                GLES20.glDisable(GLES20.GL_CULL_FACE)
            } else {
                GLES20.glEnable(GLES20.GL_CULL_FACE)
                GLES20.glCullFace(GLES20.GL_BACK)
            }

            when (renderMode) {
                RenderMode.SOLID -> drawMeshShaded(gpu, obj, model, mvp, eye, lightDir, scene, false)
                RenderMode.SHADED_WIRE -> {
                    drawMeshShaded(gpu, obj, model, mvp, eye, lightDir, scene, false)
                    if (isSelected && gpu.wireIdxBuf != null) {
                        drawMeshWireframe(gpu, mvp, 0.13f, 0.83f, 0.93f, 0.28f)
                    }
                }
                RenderMode.WIREFRAME -> {
                    if (gpu.wireIdxBuf != null) {
                        val cr = if (isSelected) 0.13f else 0.52f
                        val cg = if (isSelected) 0.83f else 0.65f
                        val cb = if (isSelected) 0.93f else 0.78f
                        drawMeshWireframe(gpu, mvp, cr, cg, cb, 0.92f)
                    }
                }
                RenderMode.POINT_CLOUD -> drawMeshPoints(gpu, mvp, isSelected)
                RenderMode.NORMALS -> drawMeshShaded(gpu, obj, model, mvp, eye, lightDir, scene, true)
            }
        }

        // 5. Optional vertex selection indicator
        val selObj = scene.selectedObject
        val vIdx = scene.selectedVertexIndex
        if (showVertexMarker && selObj != null && vIdx != null && vIdx in 0 until selObj.mesh.vertexCount) {
            val localPt = Vec3(
                selObj.mesh.positions[vIdx * 3],
                selObj.mesh.positions[vIdx * 3 + 1],
                selObj.mesh.positions[vIdx * 3 + 2],
            )
            val model = Mat4.composeTRS(selObj.position, selObj.rotationDeg, selObj.scale)
            val mvp = Mat4.multiply(vp, model)
            drawSinglePoint(mvp, localPt, 1f, 0.65f, 0.10f)
        }
    }

    /**
     * Ray-pick closest visible vertex to a screen tap coordinate.
     * Returns Pair(objectId, vertexIndex) if within touch threshold.
     */
    fun pickNearestVertex(tapX: Float, tapY: Float, viewW: Float, viewH: Float): Pair<String, Int>? {
        val scene = sceneState
        val aspect = viewW / viewH.coerceAtLeast(1f)
        val proj = Mat4.perspective(scene.environment.fovDeg, aspect, 0.1f, 80f)
        val eye = computeEyePosition()
        val view = Mat4.lookAt(eye, target, Vec3.UP)
        val vp = Mat4.multiply(proj, view)

        val maxDistSq = 95f * 95f
        var bestDistSq = maxDistSq
        var bestObjId: String? = null
        var bestVertex = -1

        for (obj in scene.objects) {
            if (!obj.visible) continue
            val mvp = Mat4.multiply(vp, Mat4.composeTRS(obj.position, obj.rotationDeg, obj.scale))
            val pos = obj.mesh.positions
            val step = if (obj.mesh.vertexCount > 2500) 4 else 1
            var v = 0
            while (v < obj.mesh.vertexCount) {
                val pt = Vec3(pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2])
                val screen = Mat4.projectToScreen(mvp, pt, viewW, viewH)
                if (screen != null) {
                    val dx = screen.first - tapX
                    val dy = screen.second - tapY
                    val dSq = dx * dx + dy * dy
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq
                        bestObjId = obj.id
                        bestVertex = v
                    }
                }
                v += step
            }
        }
        return if (bestObjId != null && bestVertex >= 0) bestObjId to bestVertex else null
    }

    private fun computeEyePosition(): Vec3 {
        val yaw = Math.toRadians(orbitYawDeg.toDouble())
        val pitch = Math.toRadians(orbitPitchDeg.coerceIn(-82f, 82f).toDouble())
        val r = orbitDistance.coerceIn(1.2f, 22f)
        val x = target.x + (r * cos(pitch) * cos(yaw)).toFloat()
        val y = target.y + (r * sin(pitch)).toFloat()
        val z = target.z + (r * cos(pitch) * sin(yaw)).toFloat()
        return Vec3(x, y, z)
    }

    private fun drawSkybox(topHex: Long, bottomHex: Long) {
        val buf = skyQuadBuf ?: return
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(skyProgram)
        val posLoc = GLES20.glGetAttribLocation(skyProgram, "aPos")
        buf.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, buf)
        GLES20.glUniform3f(
            GLES20.glGetUniformLocation(skyProgram, "uTopColor"),
            hexR(topHex), hexG(topHex), hexB(topHex),
        )
        GLES20.glUniform3f(
            GLES20.glGetUniformLocation(skyProgram, "uBottomColor"),
            hexR(bottomHex), hexG(bottomHex), hexB(bottomHex),
        )
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawGrid(vp: FloatArray, gridHex: Long) {
        val buf = gridBuf ?: return
        GLES20.glUseProgram(lineProgram)
        GLES20.glLineWidth(1.5f)
        val posLoc = GLES20.glGetAttribLocation(lineProgram, "aPos")
        val colLoc = GLES20.glGetAttribLocation(lineProgram, "aCol")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProgram, "uMVP"), 1, false, vp, 0)
        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(lineProgram, "uOverrideColor"),
            hexR(gridHex), hexG(gridHex), hexB(gridHex), 0.55f,
        )
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProgram, "uUseOverride"), 1f)
        buf.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 24, buf)
        GLES20.glDisableVertexAttribArray(colLoc)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, gridVertCount)
        GLES20.glDisableVertexAttribArray(posLoc)
    }

    private fun drawAxes(vp: FloatArray) {
        val buf = axesBuf ?: return
        GLES20.glUseProgram(lineProgram)
        GLES20.glLineWidth(3.0f)
        val posLoc = GLES20.glGetAttribLocation(lineProgram, "aPos")
        val colLoc = GLES20.glGetAttribLocation(lineProgram, "aCol")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProgram, "uMVP"), 1, false, vp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProgram, "uUseOverride"), 0f)
        buf.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 24, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(colLoc)
        GLES20.glVertexAttribPointer(colLoc, 3, GLES20.GL_FLOAT, false, 24, buf)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 6)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(colLoc)
    }

    private fun drawMeshShaded(
        gpu: GpuMesh,
        obj: SceneObject,
        model: FloatArray,
        mvp: FloatArray,
        eye: Vec3,
        lightDir: Vec3,
        scene: SceneState,
        showNormals: Boolean,
    ) {
        GLES20.glUseProgram(mainProgram)
        val posLoc = GLES20.glGetAttribLocation(mainProgram, "aPos")
        val normLoc = GLES20.glGetAttribLocation(mainProgram, "aNormal")
        val colLoc = GLES20.glGetAttribLocation(mainProgram, "aColor")
        val uvLoc = GLES20.glGetAttribLocation(mainProgram, "aUV")

        gpu.posBuf.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, gpu.posBuf)

        gpu.normBuf.position(0)
        GLES20.glEnableVertexAttribArray(normLoc)
        GLES20.glVertexAttribPointer(normLoc, 3, GLES20.GL_FLOAT, false, 0, gpu.normBuf)

        gpu.colBuf.position(0)
        GLES20.glEnableVertexAttribArray(colLoc)
        GLES20.glVertexAttribPointer(colLoc, 3, GLES20.GL_FLOAT, false, 0, gpu.colBuf)

        gpu.uvBuf.position(0)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 0, gpu.uvBuf)

        val mat = obj.material
        val env = scene.environment
        val pp = env.postProcess

        // Bind custom texture or procedural pattern texture
        val hasCustomTex = !mat.customTexturePath.isNullOrBlank()
        val texId = when {
            hasCustomTex -> getOrLoadCustomTexture(mat.customTexturePath!!, mat.textureVersion)
            mat.texturePattern != TexturePattern.NONE -> getOrCreatePatternTexture(mat.texturePattern)
            else -> 0
        }
        val useTexture = texId != 0
        if (useTexture) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProgram, "uTex"), 0)
        }

        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(mainProgram, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(mainProgram, "uModel"), 1, false, model, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(mainProgram, "uEyePos"), eye.x, eye.y, eye.z)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(mainProgram, "uLightDir"), lightDir.x, lightDir.y, lightDir.z)
        GLES20.glUniform3f(
            GLES20.glGetUniformLocation(mainProgram, "uLightColor"),
            env.lightColor.r, env.lightColor.g, env.lightColor.b,
        )
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uLightIntensity"), env.lightIntensity)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uAmbient"), env.ambientStrength)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uRimStrength"), env.rimLightStrength)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uFogDensity"), env.fogDensity)
        GLES20.glUniform3f(
            GLES20.glGetUniformLocation(mainProgram, "uFogColor"),
            hexR(env.skybox.bottomHex), hexG(env.skybox.bottomHex), hexB(env.skybox.bottomHex),
        )

        // Material uniforms
        GLES20.glUniform3f(
            GLES20.glGetUniformLocation(mainProgram, "uBaseColor"),
            hexR(mat.baseColorHex), hexG(mat.baseColorHex), hexB(mat.baseColorHex),
        )
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uTintStrength"), mat.tintStrength)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uShininess"), mat.shininess.coerceIn(2f, 160f))
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uSpecStrength"), mat.specularStrength)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uMetallic"), mat.metallic)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uUseTex"), if (useTexture) 1f else 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uTexIsCustom"), if (hasCustomTex) 1f else 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uTexScale"), mat.textureScale.coerceIn(0.2f, 16f))
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uTexStrength"), mat.textureStrength)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uBumpStrength"), mat.bumpStrength)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uShowNormals"), if (showNormals) 1f else 0f)

        // Post-processing uniforms (bypass when previewOriginal is enabled)
        val bypass = pp.previewOriginal
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uPPActive"), if (bypass) 0f else 1f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uExposure"), pp.exposure)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uContrast"), pp.contrast)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uSaturation"), pp.saturation)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uBrightness"), pp.brightness)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uTemperature"), pp.temperature)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uTint"), pp.tint)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uGamma"), pp.gamma.coerceIn(0.4f, 2.4f))
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uVignette"), pp.vignette)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uAoStrength"), pp.aoStrength)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uOutline"), pp.outlineStrength)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uRimGlow"), pp.rimGlow)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uMono"), pp.monochromeAmount)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uSepia"), pp.sepiaAmount)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProgram, "uFilmic"), if (pp.filmicToneMap) 1f else 0f)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(mainProgram, "uResolution"), viewportWidth.toFloat(), viewportHeight.toFloat())

        if (gpu.idxBuf != null) {
            gpu.idxBuf.position(0)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, gpu.indexCount, GLES20.GL_UNSIGNED_SHORT, gpu.idxBuf)
        } else {
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, gpu.vertexCount)
        }

        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(normLoc)
        GLES20.glDisableVertexAttribArray(colLoc)
        GLES20.glDisableVertexAttribArray(uvLoc)
    }

    private fun drawMeshWireframe(gpu: GpuMesh, mvp: FloatArray, r: Float, g: Float, b: Float, a: Float) {
        val wireBuf = gpu.wireIdxBuf ?: return
        GLES20.glUseProgram(lineProgram)
        GLES20.glLineWidth(1.5f)
        val posLoc = GLES20.glGetAttribLocation(lineProgram, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProgram, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProgram, "uOverrideColor"), r, g, b, a)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProgram, "uUseOverride"), 1f)
        gpu.posBuf.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, gpu.posBuf)
        wireBuf.position(0)
        GLES20.glDrawElements(GLES20.GL_LINES, gpu.wireIndexCount, GLES20.GL_UNSIGNED_SHORT, wireBuf)
        GLES20.glDisableVertexAttribArray(posLoc)
    }

    private fun drawMeshPoints(gpu: GpuMesh, mvp: FloatArray, isSelected: Boolean) {
        GLES20.glUseProgram(lineProgram)
        val posLoc = GLES20.glGetAttribLocation(lineProgram, "aPos")
        val colLoc = GLES20.glGetAttribLocation(lineProgram, "aCol")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProgram, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProgram, "uUseOverride"), if (isSelected) 0f else 1f)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProgram, "uOverrideColor"), 0.55f, 0.7f, 0.85f, 0.8f)
        gpu.posBuf.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, gpu.posBuf)
        gpu.colBuf.position(0)
        GLES20.glEnableVertexAttribArray(colLoc)
        GLES20.glVertexAttribPointer(colLoc, 3, GLES20.GL_FLOAT, false, 0, gpu.colBuf)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, gpu.vertexCount)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(colLoc)
    }

    private fun drawSinglePoint(mvp: FloatArray, pt: Vec3, r: Float, g: Float, b: Float) {
        val buf = toFloatBuffer(floatArrayOf(pt.x, pt.y, pt.z))
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(lineProgram)
        val posLoc = GLES20.glGetAttribLocation(lineProgram, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProgram, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(lineProgram, "uUseOverride"), 1f)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProgram, "uOverrideColor"), r, g, b, 1f)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, buf)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun getOrUploadMesh(obj: SceneObject): GpuMesh {
        val m = obj.mesh
        val cached = meshCache[obj.id]
        if (cached != null && cached.version == m.version) return cached

        val useIndexed = m.vertexCount < 65_000
        val gpu = if (useIndexed) {
            val shortIdx = ShortArray(m.indices.size) { m.indices[it].toShort() }
            // Cap wireframe overlay edges on very dense meshes for smooth 60fps
            val wireIdx = if (m.triangleCount <= 12_000) {
                val w = ShortArray(m.triangleCount * 6)
                var wp = 0
                var t = 0
                while (t + 2 < m.indices.size) {
                    val a = m.indices[t].toShort()
                    val b = m.indices[t + 1].toShort()
                    val c = m.indices[t + 2].toShort()
                    w[wp++] = a; w[wp++] = b
                    w[wp++] = b; w[wp++] = c
                    w[wp++] = c; w[wp++] = a
                    t += 3
                }
                toShortBuffer(w)
            } else null
            GpuMesh(
                version = m.version,
                posBuf = toFloatBuffer(m.positions),
                normBuf = toFloatBuffer(m.normals),
                colBuf = toFloatBuffer(m.colors),
                uvBuf = toFloatBuffer(m.uvs),
                idxBuf = toShortBuffer(shortIdx),
                wireIdxBuf = wireIdx,
                vertexCount = m.vertexCount,
                indexCount = shortIdx.size,
                wireIndexCount = wireIdx?.capacity() ?: 0,
            )
        } else {
            val expPos = FloatArray(m.indices.size * 3)
            val expNorm = FloatArray(m.indices.size * 3)
            val expCol = FloatArray(m.indices.size * 3)
            val expUv = FloatArray(m.indices.size * 2)
            for (k in m.indices.indices) {
                val vi = m.indices[k]
                expPos[k * 3] = m.positions[vi * 3]
                expPos[k * 3 + 1] = m.positions[vi * 3 + 1]
                expPos[k * 3 + 2] = m.positions[vi * 3 + 2]
                expNorm[k * 3] = m.normals[vi * 3]
                expNorm[k * 3 + 1] = m.normals[vi * 3 + 1]
                expNorm[k * 3 + 2] = m.normals[vi * 3 + 2]
                expCol[k * 3] = m.colors[vi * 3]
                expCol[k * 3 + 1] = m.colors[vi * 3 + 1]
                expCol[k * 3 + 2] = m.colors[vi * 3 + 2]
                expUv[k * 2] = m.uvs[vi * 2]
                expUv[k * 2 + 1] = m.uvs[vi * 2 + 1]
            }
            GpuMesh(
                version = m.version,
                posBuf = toFloatBuffer(expPos),
                normBuf = toFloatBuffer(expNorm),
                colBuf = toFloatBuffer(expCol),
                uvBuf = toFloatBuffer(expUv),
                idxBuf = null,
                wireIdxBuf = null,
                vertexCount = m.indices.size,
                indexCount = 0,
                wireIndexCount = 0,
            )
        }
        meshCache[obj.id] = gpu
        return gpu
    }

    private fun getOrCreatePatternTexture(pattern: TexturePattern): Int {
        patternTexCache[pattern]?.let { return it }
        val bmp = TextureRefiner.generatePatternBitmap(pattern, 256)
        val texId = uploadBitmapTexture(bmp)
        bmp.recycle()
        patternTexCache[pattern] = texId
        return texId
    }

    private fun getOrLoadCustomTexture(path: String, version: Long): Int {
        val existing = customTexCache[path]
        if (existing != null && existing.first == version) return existing.second
        val bmp = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return 0
        val texId = uploadBitmapTexture(bmp)
        bmp.recycle()
        if (existing != null) {
            GLES20.glDeleteTextures(1, intArrayOf(existing.second), 0)
        }
        customTexCache[path] = version to texId
        return texId
    }

    private fun uploadBitmapTexture(bmp: Bitmap): Int {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        return tex[0]
    }

    private fun buildGridGeometry() {
        val half = 6
        val pts = ArrayList<Float>()
        for (i in -half..half) {
            val f = i.toFloat()
            pts.add(f); pts.add(0f); pts.add(-half.toFloat()); pts.add(0f); pts.add(0f); pts.add(0f)
            pts.add(f); pts.add(0f); pts.add(half.toFloat()); pts.add(0f); pts.add(0f); pts.add(0f)
            pts.add(-half.toFloat()); pts.add(0f); pts.add(f); pts.add(0f); pts.add(0f); pts.add(0f)
            pts.add(half.toFloat()); pts.add(0f); pts.add(f); pts.add(0f); pts.add(0f); pts.add(0f)
        }
        gridVertCount = pts.size / 6
        gridBuf = toFloatBuffer(pts.toFloatArray())
    }

    private fun buildAxesGeometry() {
        val data = floatArrayOf(
            // X axis (coral red)
            0f, 0.01f, 0f, 0.94f, 0.27f, 0.27f,
            1.6f, 0.01f, 0f, 0.94f, 0.27f, 0.27f,
            // Y axis (emerald)
            0f, 0.01f, 0f, 0.06f, 0.73f, 0.51f,
            0f, 1.6f, 0f, 0.06f, 0.73f, 0.51f,
            // Z axis (cobalt blue)
            0f, 0.01f, 0f, 0.23f, 0.51f, 0.96f,
            0f, 0.01f, 1.6f, 0.23f, 0.51f, 0.96f,
        )
        axesBuf = toFloatBuffer(data)
    }

    private fun buildSkyQuad() {
        skyQuadBuf = toFloatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    }

    private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(arr); position(0)
        }

    private fun toShortBuffer(arr: ShortArray): ShortBuffer =
        ByteBuffer.allocateDirect(arr.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
            put(arr); position(0)
        }

    private fun hexR(h: Long) = ((h shr 16) and 0xFF) / 255f
    private fun hexG(h: Long) = ((h shr 8) and 0xFF) / 255f
    private fun hexB(h: Long) = (h and 0xFF) / 255f

    private fun createProgram(vs: String, fs: String): Int {
        val v = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        return GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, v)
            GLES20.glAttachShader(prog, f)
            GLES20.glLinkProgram(prog)
        }
    }

    private fun compileShader(type: Int, src: String): Int =
        GLES20.glCreateShader(type).also { s ->
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
        }

    companion object {
        private const val SKY_VERTEX_SHADER = """
            attribute vec2 aPos;
            varying float vY;
            void main() {
                vY = aPos.y * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.9999, 1.0);
            }
        """

        private const val SKY_FRAGMENT_SHADER = """
            precision mediump float;
            varying float vY;
            uniform vec3 uTopColor;
            uniform vec3 uBottomColor;
            void main() {
                float t = smoothstep(0.0, 1.0, vY);
                gl_FragColor = vec4(mix(uBottomColor, uTopColor, t), 1.0);
            }
        """

        private const val LINE_VERTEX_SHADER = """
            attribute vec3 aPos;
            attribute vec3 aCol;
            uniform mat4 uMVP;
            varying vec3 vCol;
            void main() {
                vCol = aCol;
                gl_Position = uMVP * vec4(aPos, 1.0);
                gl_PointSize = 11.0;
            }
        """

        private const val LINE_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec3 vCol;
            uniform vec4 uOverrideColor;
            uniform float uUseOverride;
            void main() {
                vec3 col = mix(vCol, uOverrideColor.rgb, uUseOverride);
                float a = mix(1.0, uOverrideColor.a, uUseOverride);
                gl_FragColor = vec4(col, a);
            }
        """

        private const val MAIN_VERTEX_SHADER = """
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec3 aColor;
            attribute vec2 aUV;
            uniform mat4 uMVP;
            uniform mat4 uModel;
            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec3 vColor;
            varying vec2 vUV;
            varying float vLocalY;
            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                vWorldPos = wp.xyz;
                vNormal = normalize(mat3(uModel) * aNormal);
                vColor = aColor;
                vUV = aUV;
                vLocalY = aPos.y;
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """

        private const val MAIN_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec3 vColor;
            varying vec2 vUV;
            varying float vLocalY;

            uniform vec3 uEyePos;
            uniform vec3 uLightDir;
            uniform vec3 uLightColor;
            uniform float uLightIntensity;
            uniform float uAmbient;
            uniform float uRimStrength;
            uniform float uFogDensity;
            uniform vec3 uFogColor;

            uniform vec3 uBaseColor;
            uniform float uTintStrength;
            uniform float uShininess;
            uniform float uSpecStrength;
            uniform float uMetallic;

            uniform sampler2D uTex;
            uniform float uUseTex;
            uniform float uTexIsCustom;
            uniform float uTexScale;
            uniform float uTexStrength;
            uniform float uBumpStrength;
            uniform float uShowNormals;

            // Post-processing uniforms
            uniform float uPPActive;
            uniform float uExposure;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uBrightness;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uGamma;
            uniform float uVignette;
            uniform float uAoStrength;
            uniform float uOutline;
            uniform float uRimGlow;
            uniform float uMono;
            uniform float uSepia;
            uniform float uFilmic;
            uniform vec2 uResolution;

            vec3 acesToneMap(vec3 x) {
                float a = 2.51;
                float b = 0.03;
                float c = 2.43;
                float d = 0.59;
                float e = 0.14;
                return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
            }

            void main() {
                vec3 N = normalize(vNormal);
                if (!gl_FrontFacing) N = -N;

                if (uShowNormals > 0.5) {
                    gl_FragColor = vec4(N * 0.5 + 0.5, 1.0);
                    return;
                }

                // Base albedo from vertex color + material tint
                vec3 albedo = mix(vColor, uBaseColor, uTintStrength);

                // Optional custom or procedural surface texture modulation + bump lighting
                float microBump = 1.0;
                if (uUseTex > 0.5) {
                    vec2 uv = vUV * uTexScale;
                    vec3 texSample = texture2D(uTex, uv).rgb;
                    if (uTexIsCustom > 0.5) {
                        albedo = mix(albedo, texSample, clamp(uTexStrength + 0.25, 0.0, 1.0));
                    } else {
                        albedo = mix(albedo, albedo * texSample * 1.12, uTexStrength);
                    }
                    float tLum = dot(texSample, vec3(0.299, 0.587, 0.114));
                    microBump = mix(1.0, 0.72 + tLum * 0.58, uBumpStrength);
                }

                vec3 V = normalize(uEyePos - vWorldPos);
                vec3 L = normalize(uLightDir);
                vec3 H = normalize(L + V);

                // Hemisphere ambient fill (cool sky above, warm dark ground below)
                float hemi = N.y * 0.5 + 0.5;
                vec3 ambientCol = mix(vec3(0.14, 0.16, 0.22), vec3(0.32, 0.36, 0.44), hemi) * uAmbient;

                // Diffuse key light + subtle back fill light
                float NdotL = max(dot(N, L), 0.0);
                float fillNdotL = max(dot(N, normalize(vec3(-L.x, 0.4, -L.z))), 0.0) * 0.28;
                vec3 diffuse = albedo * (uLightColor * NdotL * uLightIntensity + vec3(0.65, 0.76, 0.92) * fillNdotL);

                // Blinn-Phong metallic specular
                float specPow = max(uShininess, 2.0);
                float spec = pow(max(dot(N, H), 0.0), specPow) * uSpecStrength * uLightIntensity;
                vec3 specCol = mix(uLightColor, albedo, uMetallic) * spec;

                // Fresnel rim lighting
                float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
                vec3 rim = mix(vec3(0.25, 0.78, 0.95), uLightColor, 0.35) * fresnel * uRimStrength * 0.75;

                // Height-based soft crevice AO approximation
                float heightAo = mix(1.0 - uAoStrength * 0.48, 1.0, smoothstep(-0.1, 0.85, vLocalY));
                float nAo = mix(1.0 - uAoStrength * 0.22, 1.0, max(dot(N, vec3(0.0, 1.0, 0.0)), 0.0) * 0.5 + 0.5);
                float ao = mix(1.0, heightAo * nAo, uPPActive);

                vec3 color = (ambientCol * albedo + diffuse + specCol + rim) * microBump * ao;

                // Distance fog
                float dist = length(uEyePos - vWorldPos);
                float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.5)), 0.0, 1.0);
                color = mix(uFogColor, color, fogFactor);

                // Post-processing pipeline
                if (uPPActive > 0.5) {
                    // Exposure & Brightness
                    color *= pow(2.0, uExposure);
                    color += uBrightness;

                    // Extra Rim Glow
                    color += vec3(0.18, 0.82, 0.96) * fresnel * uRimGlow * 0.42;

                    // Technical/Blueprint Edge Outline
                    if (uOutline > 0.01) {
                        float edge = smoothstep(0.55, 0.82, fresnel);
                        color = mix(color, vec3(0.13, 0.90, 1.0), edge * uOutline);
                    }

                    // Color Temperature & Tint
                    color.r += uTemperature * 0.14 + uTint * 0.06;
                    color.g -= uTint * 0.08;
                    color.b -= uTemperature * 0.14 - uTint * 0.05;

                    // Filmic Tone Map
                    if (uFilmic > 0.5) {
                        color = acesToneMap(max(color, vec3(0.0)));
                    } else {
                        color = clamp(color, 0.0, 1.0);
                    }

                    // Contrast
                    color = (color - 0.5) * uContrast + 0.5;

                    // Saturation
                    float luma = dot(color, vec3(0.299, 0.587, 0.114));
                    color = mix(vec3(luma), color, uSaturation);

                    // Sepia & Monochrome filters
                    if (uSepia > 0.001) {
                        vec3 sepia = vec3(
                            dot(color, vec3(0.393, 0.769, 0.189)),
                            dot(color, vec3(0.349, 0.686, 0.168)),
                            dot(color, vec3(0.272, 0.534, 0.131))
                        );
                        color = mix(color, sepia, uSepia);
                    }
                    if (uMono > 0.001) {
                        float m = dot(color, vec3(0.299, 0.587, 0.114));
                        color = mix(color, vec3(m), uMono);
                    }

                    // Gamma
                    color = pow(clamp(color, 0.0, 1.0), vec3(1.0 / uGamma));

                    // Screen-space vignette
                    if (uVignette > 0.01 && uResolution.x > 1.0) {
                        vec2 suv = gl_FragCoord.xy / uResolution - 0.5;
                        float vig = 1.0 - smoothstep(0.32, 0.88, length(suv) * 1.45) * uVignette;
                        color *= vig;
                    }
                }

                gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
            }
        """
    }
}
