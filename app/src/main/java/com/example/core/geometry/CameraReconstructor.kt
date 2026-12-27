package com.example.core.geometry

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.model.MeshData
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class ReconstructionParams(
    val gridResolution: Int = 44,
    val depthStrength: Float = 0.85f,
    val edgeBoost: Float = 0.35f,
    val smoothingPasses: Int = 1,
    val invertDepth: Boolean = false,
    val watertightBase: Boolean = true,
)

/**
 * Real on-device Camera-to-3D reconstruction engine.
 * Converts real camera frames or user-picked photographs into editable, colored 3D meshes
 * and inward-facing 3D environment domes using luminance depth estimation + Sobel gradients.
 */
object CameraReconstructor {

    /**
     * Mode 1: Relief / Heightmap Mesh (optionally watertight solid slab for STL 3D printing).
     */
    fun buildReliefMesh(bitmap: Bitmap, params: ReconstructionParams): MeshData {
        val res = params.gridResolution.coerceIn(16, 80)
        val scaled = Bitmap.createScaledBitmap(bitmap, res, res, true)
        val aspect = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)).coerceIn(0.6f, 1.8f)
        val width = 2.6f * aspect
        val height = 2.6f

        val luma = FloatArray(res * res)
        val rgbR = FloatArray(res * res)
        val rgbG = FloatArray(res * res)
        val rgbB = FloatArray(res * res)
        for (y in 0 until res) {
            for (x in 0 until res) {
                val px = scaled.getPixel(x, y)
                val r = Color.red(px) / 255f
                val g = Color.green(px) / 255f
                val b = Color.blue(px) / 255f
                val i = y * res + x
                rgbR[i] = r; rgbG[i] = g; rgbB[i] = b
                val l = r * 0.299f + g * 0.587f + b * 0.114f
                luma[i] = if (params.invertDepth) 1f - l else l
            }
        }
        if (scaled != bitmap) scaled.recycle()

        // Sobel gradient boost accentuates real physical contours in the captured photo.
        val depth = FloatArray(res * res)
        for (y in 0 until res) {
            for (x in 0 until res) {
                val xm = (x - 1).coerceAtLeast(0)
                val xp = (x + 1).coerceAtMost(res - 1)
                val ym = (y - 1).coerceAtLeast(0)
                val yp = (y + 1).coerceAtMost(res - 1)
                val gx = luma[y * res + xp] - luma[y * res + xm]
                val gy = luma[yp * res + x] - luma[ym * res + x]
                val edge = sqrt(gx * gx + gy * gy)
                val i = y * res + x
                depth[i] = (luma[i] + edge * params.edgeBoost).coerceIn(0f, 1.25f)
            }
        }

        val pos = ArrayList<Float>()
        val col = ArrayList<Float>()
        val uv = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val baseThickness = 0.18f

        for (y in 0 until res) {
            val v = y.toFloat() / (res - 1)
            for (x in 0 until res) {
                val u = x.toFloat() / (res - 1)
                val i = y * res + x
                pos.add((u - 0.5f) * width)
                pos.add((depth[i] * params.depthStrength) + baseThickness)
                pos.add((v - 0.5f) * height)
                col.add(rgbR[i]); col.add(rgbG[i]); col.add(rgbB[i])
                uv.add(u); uv.add(v)
            }
        }

        for (y in 0 until res - 1) {
            for (x in 0 until res - 1) {
                val a = y * res + x
                val b = a + 1
                val c = a + res
                val d = c + 1
                idx.add(a); idx.add(c); idx.add(b)
                idx.add(b); idx.add(c); idx.add(d)
            }
        }

        if (params.watertightBase) {
            // Create matching bottom floor ring so the relief prints cleanly as a solid slab.
            val baseOffset = pos.size / 3
            for (y in 0 until res) {
                val v = y.toFloat() / (res - 1)
                for (x in 0 until res) {
                    val u = x.toFloat() / (res - 1)
                    pos.add((u - 0.5f) * width)
                    pos.add(0f)
                    pos.add((v - 0.5f) * height)
                    col.add(0.18f); col.add(0.22f); col.add(0.28f)
                    uv.add(u); uv.add(v)
                }
            }
            // Bottom face
            for (y in 0 until res - 1) {
                for (x in 0 until res - 1) {
                    val a = baseOffset + y * res + x
                    val b = a + 1
                    val c = a + res
                    val d = c + 1
                    idx.add(a); idx.add(b); idx.add(c)
                    idx.add(b); idx.add(d); idx.add(c)
                }
            }
            // Perimeter skirts
            for (x in 0 until res - 1) {
                // top edge (y=0)
                val t0 = x; val t1 = x + 1
                val b0 = baseOffset + t0; val b1 = baseOffset + t1
                idx.add(t0); idx.add(t1); idx.add(b0)
                idx.add(b0); idx.add(t1); idx.add(b1)
                // bottom edge (y=res-1)
                val rt0 = (res - 1) * res + x; val rt1 = rt0 + 1
                val rb0 = baseOffset + rt0; val rb1 = baseOffset + rt1
                idx.add(rt0); idx.add(rb0); idx.add(rt1)
                idx.add(rb0); idx.add(rb1); idx.add(rt1)
            }
            for (y in 0 until res - 1) {
                // left edge (x=0)
                val t0 = y * res; val t1 = (y + 1) * res
                val b0 = baseOffset + t0; val b1 = baseOffset + t1
                idx.add(t0); idx.add(b0); idx.add(t1)
                idx.add(b0); idx.add(b1); idx.add(t1)
                // right edge (x=res-1)
                val rt0 = y * res + (res - 1); val rt1 = (y + 1) * res + (res - 1)
                val rb0 = baseOffset + rt0; val rb1 = baseOffset + rt1
                idx.add(rt0); idx.add(rt1); idx.add(rb0)
                idx.add(rb0); idx.add(rt1); idx.add(rb1)
            }
        }

        var mesh = MeshOperations.recomputeSmoothNormals(
            MeshData(pos.toFloatArray(), FloatArray(pos.size), col.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
        )
        if (params.smoothingPasses > 0) {
            mesh = MeshOperations.laplacianSmooth(mesh, 0.35f, params.smoothingPasses)
        }
        return mesh
    }

    /**
     * Mode 2: Multi-Angle 360° Object Loft.
     * Extracts foreground silhouette width & surface luminance from 1–8 camera captures
     * spaced evenly around the object to reconstruct a solid 3D lathe/loft mesh with RGB color.
     */
    fun buildMultiAngleLoftMesh(frames: List<Bitmap>, params: ReconstructionParams): MeshData {
        if (frames.isEmpty()) return PrimitiveFactory.createSphere()
        val rings = params.gridResolution.coerceIn(20, 56)
        val slices = maxOf(frames.size * 8, 32)
        val sampleW = 48
        val sampleH = rings

        data class FrameProfile(val radii: FloatArray, val r: FloatArray, val g: FloatArray, val b: FloatArray)

        val profiles = frames.map { bmp ->
            val scaled = Bitmap.createScaledBitmap(bmp, sampleW, sampleH, true)
            // Estimate background brightness from left/right frame corners
            val bgSamples = listOf(
                scaled.getPixel(0, 0),
                scaled.getPixel(sampleW - 1, 0),
                scaled.getPixel(0, sampleH - 1),
                scaled.getPixel(sampleW - 1, sampleH - 1),
            )
            val bgR = bgSamples.map { Color.red(it) }.average().toFloat()
            val bgG = bgSamples.map { Color.green(it) }.average().toFloat()
            val bgB = bgSamples.map { Color.blue(it) }.average().toFloat()

            val radii = FloatArray(rings)
            val pr = FloatArray(rings)
            val pg = FloatArray(rings)
            val pb = FloatArray(rings)
            for (y in 0 until rings) {
                var leftEdge = sampleW * 0.25f
                var rightEdge = sampleW * 0.75f
                var found = false
                var sumR = 0f; var sumG = 0f; var sumB = 0f; var cnt = 0
                for (x in 0 until sampleW) {
                    val px = scaled.getPixel(x, y)
                    val rr = Color.red(px).toFloat()
                    val gg = Color.green(px).toFloat()
                    val bb = Color.blue(px).toFloat()
                    val diff = abs(rr - bgR) + abs(gg - bgG) + abs(bb - bgB)
                    if (diff > 55f) {
                        if (!found) { leftEdge = x.toFloat(); found = true }
                        rightEdge = x.toFloat()
                        sumR += rr; sumG += gg; sumB += bb; cnt++
                    }
                }
                val centerPx = scaled.getPixel(sampleW / 2, y)
                val normWidth = if (found) ((rightEdge - leftEdge) / sampleW).coerceIn(0.16f, 0.92f) else 0.34f
                val luma = (Color.red(centerPx) * 0.299f + Color.green(centerPx) * 0.587f + Color.blue(centerPx) * 0.114f) / 255f
                radii[y] = (normWidth * 0.85f + luma * 0.18f * params.depthStrength).coerceIn(0.14f, 1.05f)
                if (cnt > 0) {
                    pr[y] = (sumR / cnt / 255f).coerceIn(0f, 1f)
                    pg[y] = (sumG / cnt / 255f).coerceIn(0f, 1f)
                    pb[y] = (sumB / cnt / 255f).coerceIn(0f, 1f)
                } else {
                    pr[y] = Color.red(centerPx) / 255f
                    pg[y] = Color.green(centerPx) / 255f
                    pb[y] = Color.blue(centerPx) / 255f
                }
            }
            if (scaled != bmp) scaled.recycle()
            FrameProfile(radii, pr, pg, pb)
        }

        val height = 2.1f
        val pos = ArrayList<Float>()
        val col = ArrayList<Float>()
        val uv = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val fCount = profiles.size

        for (y in 0 until rings) {
            val v = y.toFloat() / (rings - 1)
            val wy = (1f - v) * height
            for (s in 0..slices) {
                val u = s.toFloat() / slices
                val angle = u * 2f * PI.toFloat()
                // Smooth angular interpolation between captured camera viewpoints
                val fPos = u * fCount
                val f0 = fPos.toInt() % fCount
                val f1 = (f0 + 1) % fCount
                val t = fPos - fPos.toInt()
                val rad = profiles[f0].radii[y] * (1f - t) + profiles[f1].radii[y] * t
                val cr = profiles[f0].r[y] * (1f - t) + profiles[f1].r[y] * t
                val cg = profiles[f0].g[y] * (1f - t) + profiles[f1].g[y] * t
                val cb = profiles[f0].b[y] * (1f - t) + profiles[f1].b[y] * t
                pos.add(cos(angle) * rad)
                pos.add(wy)
                pos.add(sin(angle) * rad)
                col.add(cr); col.add(cg); col.add(cb)
                uv.add(u); uv.add(v)
            }
        }
        val stride = slices + 1
        for (y in 0 until rings - 1) {
            for (s in 0 until slices) {
                val a = y * stride + s
                val b = a + stride
                idx.add(a); idx.add(a + 1); idx.add(b)
                idx.add(b); idx.add(a + 1); idx.add(b + 1)
            }
        }
        // Top & bottom caps for watertightness
        val topCenter = pos.size / 3
        pos.add(0f); pos.add(height); pos.add(0f)
        col.add(profiles[0].r[0]); col.add(profiles[0].g[0]); col.add(profiles[0].b[0])
        uv.add(0.5f); uv.add(0f)
        for (s in 0 until slices) {
            idx.add(topCenter); idx.add(s + 1); idx.add(s)
        }
        val botCenter = pos.size / 3
        pos.add(0f); pos.add(0f); pos.add(0f)
        col.add(0.22f); col.add(0.24f); col.add(0.28f)
        uv.add(0.5f); uv.add(1f)
        val lastRow = (rings - 1) * stride
        for (s in 0 until slices) {
            idx.add(botCenter); idx.add(lastRow + s); idx.add(lastRow + s + 1)
        }

        var mesh = MeshOperations.recomputeSmoothNormals(
            MeshData(pos.toFloatArray(), FloatArray(pos.size), col.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
        )
        if (params.smoothingPasses > 0) {
            mesh = MeshOperations.laplacianSmooth(mesh, 0.35f, params.smoothingPasses)
        }
        return mesh
    }

    /**
     * Mode 3: Inward-facing curved 3D Environment Dome / Room Shell captured from camera.
     * Combines camera RGB colors with real luminance-based spatial relief.
     */
    fun buildEnvironmentDome(bitmap: Bitmap, params: ReconstructionParams): MeshData {
        val segs = params.gridResolution.coerceIn(24, 60)
        val rings = (segs * 0.6f).toInt().coerceIn(14, 36)
        val scaled = Bitmap.createScaledBitmap(bitmap, segs + 1, rings + 1, true)
        val baseRadius = 3.8f
        val pos = ArrayList<Float>()
        val col = ArrayList<Float>()
        val uv = ArrayList<Float>()
        val idx = ArrayList<Int>()

        for (r in 0..rings) {
            val v = r.toFloat() / rings
            val phi = v * (PI.toFloat() * 0.72f) // wide hemisphere arc
            for (s in 0..segs) {
                val u = s.toFloat() / segs
                val theta = (u - 0.5f) * (PI.toFloat() * 1.45f) // ~260° immersive wrap
                val px = scaled.getPixel(s, r)
                val cr = Color.red(px) / 255f
                val cg = Color.green(px) / 255f
                val cb = Color.blue(px) / 255f
                val luma = cr * 0.299f + cg * 0.587f + cb * 0.114f
                val depthOffset = (if (params.invertDepth) 1f - luma else luma) * params.depthStrength * 0.85f
                val rad = baseRadius - depthOffset
                val x = rad * sin(theta) * sin(phi + 0.32f)
                val y = rad * cos(phi + 0.32f) + 1.4f
                val z = -rad * cos(theta) * sin(phi + 0.32f)
                pos.add(x); pos.add(y.coerceAtLeast(0f)); pos.add(z)
                col.add(cr); col.add(cg); col.add(cb)
                uv.add(u); uv.add(v)
            }
        }
        if (scaled != bitmap) scaled.recycle()

        val stride = segs + 1
        for (r in 0 until rings) {
            for (s in 0 until segs) {
                val a = r * stride + s
                val b = a + stride
                // Inward facing winding so camera sees the sculpted interior wall
                idx.add(a); idx.add(a + 1); idx.add(b)
                idx.add(b); idx.add(a + 1); idx.add(b + 1)
            }
        }
        var mesh = MeshOperations.recomputeSmoothNormals(
            MeshData(pos.toFloatArray(), FloatArray(pos.size), col.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
        )
        if (params.smoothingPasses > 0) {
            mesh = MeshOperations.laplacianSmooth(mesh, 0.32f, params.smoothingPasses)
        }
        return mesh
    }
}
