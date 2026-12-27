package com.example.core.geometry

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.math.Vec3
import com.example.core.model.MeshData
import com.example.core.model.PaintBrushMode
import com.example.core.model.PostProcessSettings
import com.example.core.model.TexturePattern
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real procedural texture generation & CPU vertex-color refinement / baking tools.
 * Allows users to clean up noisy camera scans, enhance surface detail, paint colors,
 * and permanently bake post-processing filters into exported 3D mesh colors.
 */
object TextureRefiner {

    /**
     * Generates a seamless 256x256 RGBA procedural surface texture bitmap for OpenGL sampling.
     */
    fun generatePatternBitmap(pattern: TexturePattern, size: Int = 256): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val lum = when (pattern) {
                    TexturePattern.NONE -> 1.0f
                    TexturePattern.BRUSHED_METAL -> {
                        val streak = hash(x / 8, y) * 0.16f + sin(y * 1.4f) * 0.05f
                        (0.84f + streak).coerceIn(0.45f, 1.0f)
                    }
                    TexturePattern.STONE_GRAIN -> {
                        val n1 = valueNoise(u * 10f, v * 10f)
                        val n2 = valueNoise(u * 26f, v * 26f) * 0.5f
                        val n3 = hash(x, y) * 0.18f
                        (0.55f + (n1 + n2) * 0.30f + n3).coerceIn(0.32f, 1.0f)
                    }
                    TexturePattern.CONCRETE -> {
                        val broad = valueNoise(u * 6f, v * 6f) * 0.25f
                        val grit = hash(x, y) * 0.22f
                        (0.68f + broad + grit - 0.15f).coerceIn(0.35f, 1.0f)
                    }
                    TexturePattern.CERAMIC_GRID -> {
                        val gx = (u * 8f) % 1f
                        val gy = (v * 8f) % 1f
                        val grout = gx < 0.05f || gy < 0.05f
                        if (grout) 0.42f else (0.92f + valueNoise(u * 12f, v * 12f) * 0.08f)
                    }
                    TexturePattern.WOOD_FIBER -> {
                        val rings = sin((u * 18f + valueNoise(u * 4f, v * 4f) * 3.5f) * Math.PI.toFloat())
                        val grain = rings * 0.16f + hash(x / 2, y / 10) * 0.08f
                        (0.76f + grain).coerceIn(0.38f, 1.0f)
                    }
                    TexturePattern.CARBON_WEAVE -> {
                        val tx = ((u * 24f).toInt() + (v * 24f).toInt()) and 1
                        val fx = (u * 24f) % 1f
                        val fy = (v * 24f) % 1f
                        val wave = if (tx == 0) sin(fx * Math.PI.toFloat()) else sin(fy * Math.PI.toFloat())
                        (0.46f + wave * 0.48f).coerceIn(0.28f, 1.0f)
                    }
                    TexturePattern.TOPO_CONTOUR -> {
                        val h = (sin(u * Math.PI.toFloat() * 4f) * cos(v * Math.PI.toFloat() * 4f) + 1f) * 0.5f +
                            valueNoise(u * 5f, v * 5f) * 0.45f
                        val frac = (h * 7f) % 1f
                        if (frac < 0.09f) 0.35f else 0.96f
                    }
                    TexturePattern.MICRO_NOISE -> {
                        (0.65f + hash(x, y) * 0.35f).coerceIn(0.4f, 1.0f)
                    }
                }
                val c = (lum * 255f).toInt().coerceIn(0, 255)
                pixels[y * size + x] = Color.argb(255, c, c, c)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun hash(x: Int, y: Int): Float {
        var n = x * 374761393 + y * 668265263
        n = (n xor (n shr 13)) * 1274126177
        return ((n xor (n shr 16)) and 0x7FFFFFFF).toFloat() / 2147483647f
    }

    private fun valueNoise(x: Float, y: Float): Float {
        val ix = x.toInt(); val iy = y.toInt()
        val fx = x - ix; val fy = y - iy
        val sx = fx * fx * (3f - 2f * fx)
        val sy = fy * fy * (3f - 2f * fy)
        val n00 = hash(ix, iy)
        val n10 = hash(ix + 1, iy)
        val n01 = hash(ix, iy + 1)
        val n11 = hash(ix + 1, iy + 1)
        val nx0 = n00 + (n10 - n00) * sx
        val nx1 = n01 + (n11 - n01) * sx
        return nx0 + (nx1 - nx0) * sy
    }

    /**
     * Smooths noisy camera-captured vertex colors using mesh topology adjacency.
     */
    fun smoothVertexColors(mesh: MeshData, factor: Float = 0.5f): MeshData {
        val vc = mesh.vertexCount
        if (vc == 0) return mesh
        val sum = FloatArray(vc * 3)
        val cnt = IntArray(vc)
        val idx = mesh.indices
        val col = mesh.colors
        var i = 0
        while (i + 2 < idx.size) {
            val a = idx[i]; val b = idx[i + 1]; val c = idx[i + 2]
            accumColor(col, sum, cnt, a, b)
            accumColor(col, sum, cnt, b, c)
            accumColor(col, sum, cnt, c, a)
            i += 3
        }
        val out = col.copyOf()
        for (v in 0 until vc) {
            if (cnt[v] > 0) {
                val n = cnt[v].toFloat()
                out[v * 3] = (col[v * 3] + (sum[v * 3] / n - col[v * 3]) * factor).coerceIn(0f, 1f)
                out[v * 3 + 1] = (col[v * 3 + 1] + (sum[v * 3 + 1] / n - col[v * 3 + 1]) * factor).coerceIn(0f, 1f)
                out[v * 3 + 2] = (col[v * 3 + 2] + (sum[v * 3 + 2] / n - col[v * 3 + 2]) * factor).coerceIn(0f, 1f)
            }
        }
        return mesh.withColorArrays(out)
    }

    /**
     * Enhances micro-contrast / edge sharpness on vertex colors via unsharp masking.
     */
    fun sharpenVertexColors(mesh: MeshData, amount: Float = 0.65f): MeshData {
        val blurred = smoothVertexColors(mesh, 0.7f).colors
        val orig = mesh.colors
        val out = FloatArray(orig.size)
        for (i in orig.indices) {
            out[i] = (orig[i] + (orig[i] - blurred[i]) * amount).coerceIn(0f, 1f)
        }
        return mesh.withColorArrays(out)
    }

    private fun accumColor(col: FloatArray, sum: FloatArray, cnt: IntArray, a: Int, b: Int) {
        sum[a * 3] += col[b * 3]; sum[a * 3 + 1] += col[b * 3 + 1]; sum[a * 3 + 2] += col[b * 3 + 2]
        cnt[a]++
        sum[b * 3] += col[a * 3]; sum[b * 3 + 1] += col[a * 3 + 1]; sum[b * 3 + 2] += col[a * 3 + 2]
        cnt[b]++
    }

    /**
     * Auto-balances dark or washed-out camera scan vertex colors using percentile stretch.
     */
    fun autoBalanceColors(mesh: MeshData): MeshData {
        val col = mesh.colors
        if (col.isEmpty()) return mesh
        var minLum = 1f; var maxLum = 0f
        var i = 0
        while (i + 2 < col.size) {
            val l = col[i] * 0.299f + col[i + 1] * 0.587f + col[i + 2] * 0.114f
            if (l < minLum) minLum = l
            if (l > maxLum) maxLum = l
            i += 3
        }
        val range = (maxLum - minLum).coerceAtLeast(0.15f)
        val out = FloatArray(col.size)
        i = 0
        while (i + 2 < col.size) {
            out[i] = ((col[i] - minLum * 0.85f) / range).coerceIn(0f, 1f)
            out[i + 1] = ((col[i + 1] - minLum * 0.85f) / range).coerceIn(0f, 1f)
            out[i + 2] = ((col[i + 2] - minLum * 0.85f) / range).coerceIn(0f, 1f)
            i += 3
        }
        return mesh.withColorArrays(out)
    }

    /**
     * Lifts dark shadows in scanned textures without blowing out highlights.
     */
    fun fillShadows(mesh: MeshData, amount: Float = 0.28f): MeshData {
        val out = FloatArray(mesh.colors.size)
        for (i in mesh.colors.indices) {
            val v = mesh.colors[i]
            val lift = (1f - v) * (1f - v) * amount
            out[i] = (v + lift).coerceIn(0f, 1f)
        }
        return mesh.withColorArrays(out)
    }

    /**
     * Applies the exact color grading math from the GLSL post-process shader into mesh vertex colors
     * so exported OBJ / PLY / glTF files carry the finished look permanently.
     */
    fun bakePostProcessToColors(mesh: MeshData, pp: PostProcessSettings): MeshData {
        val src = mesh.colors
        val out = FloatArray(src.size)
        val expMul = 2.0f.pow(pp.exposure)
        var i = 0
        while (i + 2 < src.size) {
            var r = src[i] * expMul + pp.brightness
            var g = src[i + 1] * expMul + pp.brightness
            var b = src[i + 2] * expMul + pp.brightness

            // Temperature & Tint
            r += pp.temperature * 0.14f + pp.tint * 0.06f
            g -= pp.tint * 0.08f
            b -= pp.temperature * 0.14f - pp.tint * 0.05f

            // Contrast
            r = (r - 0.5f) * pp.contrast + 0.5f
            g = (g - 0.5f) * pp.contrast + 0.5f
            b = (b - 0.5f) * pp.contrast + 0.5f

            // Saturation
            val luma = r * 0.299f + g * 0.587f + b * 0.114f
            r = luma + (r - luma) * pp.saturation
            g = luma + (g - luma) * pp.saturation
            b = luma + (b - luma) * pp.saturation

            // Sepia
            if (pp.sepiaAmount > 0.001f) {
                val sr = (r * 0.393f + g * 0.769f + b * 0.189f)
                val sg = (r * 0.349f + g * 0.686f + b * 0.168f)
                val sb = (r * 0.272f + g * 0.534f + b * 0.131f)
                r += (sr - r) * pp.sepiaAmount
                g += (sg - g) * pp.sepiaAmount
                b += (sb - b) * pp.sepiaAmount
            }

            // Monochrome
            if (pp.monochromeAmount > 0.001f) {
                val m = r * 0.299f + g * 0.587f + b * 0.114f
                r += (m - r) * pp.monochromeAmount
                g += (m - g) * pp.monochromeAmount
                b += (m - b) * pp.monochromeAmount
            }

            // Gamma
            val invG = 1f / pp.gamma.coerceIn(0.4f, 2.5f)
            r = r.coerceIn(0f, 1f).pow(invG)
            g = g.coerceIn(0f, 1f).pow(invG)
            b = b.coerceIn(0f, 1f).pow(invG)

            out[i] = r.coerceIn(0f, 1f)
            out[i + 1] = g.coerceIn(0f, 1f)
            out[i + 2] = b.coerceIn(0f, 1f)
            i += 3
        }
        return mesh.withColorArrays(out)
    }

    /**
     * Radial vertex color painting / retouching brush centered at a mesh point.
     */
    fun paintVertexColorRadial(
        mesh: MeshData,
        center: Vec3,
        radius: Float,
        strength: Float,
        brushColorHex: Long,
        mode: PaintBrushMode,
    ): MeshData {
        val out = mesh.colors.copyOf()
        val p = mesh.positions
        val r = radius.coerceAtLeast(0.08f)
        val br = ((brushColorHex shr 16) and 0xFF) / 255f
        val bg = ((brushColorHex shr 8) and 0xFF) / 255f
        val bb = (brushColorHex and 0xFF) / 255f

        for (v in 0 until mesh.vertexCount) {
            val dx = p[v * 3] - center.x
            val dy = p[v * 3 + 1] - center.y
            val dz = p[v * 3 + 2] - center.z
            val d = sqrt(dx * dx + dy * dy + dz * dz)
            if (d < r) {
                val t = 1f - d / r
                val w = (0.5f * (1f - cos(Math.PI * t).toFloat())) * strength.coerceIn(0.05f, 1f)
                var cr = out[v * 3]; var cg = out[v * 3 + 1]; var cb = out[v * 3 + 2]
                when (mode) {
                    PaintBrushMode.TINT -> {
                        cr += (br - cr) * w; cg += (bg - cg) * w; cb += (bb - cb) * w
                    }
                    PaintBrushMode.LIGHTEN -> {
                        cr += (1f - cr) * w * 0.5f; cg += (1f - cg) * w * 0.5f; cb += (1f - cb) * w * 0.5f
                    }
                    PaintBrushMode.DARKEN -> {
                        cr *= (1f - w * 0.5f); cg *= (1f - w * 0.5f); cb *= (1f - w * 0.5f)
                    }
                    PaintBrushMode.SATURATE -> {
                        val lum = cr * 0.299f + cg * 0.587f + cb * 0.114f
                        val boost = 1f + w * 0.8f
                        cr = lum + (cr - lum) * boost
                        cg = lum + (cg - lum) * boost
                        cb = lum + (cb - lum) * boost
                    }
                    PaintBrushMode.DESATURATE -> {
                        val lum = cr * 0.299f + cg * 0.587f + cb * 0.114f
                        cr += (lum - cr) * w
                        cg += (lum - cg) * w
                        cb += (lum - cb) * w
                    }
                    PaintBrushMode.SMOOTH_COLOR -> {
                        val avg = (cr + cg + cb) / 3f
                        cr += (avg - cr) * w * 0.35f
                        cg += (avg - cg) * w * 0.35f
                        cb += (avg - cb) * w * 0.35f
                    }
                }
                out[v * 3] = cr.coerceIn(0f, 1f)
                out[v * 3 + 1] = cg.coerceIn(0f, 1f)
                out[v * 3 + 2] = cb.coerceIn(0f, 1f)
            }
        }
        return mesh.withColorArrays(out)
    }

    /**
     * Samples RGB from a user-picked Bitmap onto the mesh UVs so vertex color edits & exports match.
     */
    fun projectBitmapColorsOntoMesh(mesh: MeshData, bitmap: Bitmap): MeshData {
        val out = FloatArray(mesh.colors.size)
        val w = bitmap.width
        val h = bitmap.height
        for (v in 0 until mesh.vertexCount) {
            val u = mesh.uvs[v * 2].let { ((it % 1f) + 1f) % 1f }
            val vv = mesh.uvs[v * 2 + 1].let { ((it % 1f) + 1f) % 1f }
            val px = (u * (w - 1)).toInt().coerceIn(0, w - 1)
            val py = (vv * (h - 1)).toInt().coerceIn(0, h - 1)
            val pixel = bitmap.getPixel(px, py)
            out[v * 3] = Color.red(pixel) / 255f
            out[v * 3 + 1] = Color.green(pixel) / 255f
            out[v * 3 + 2] = Color.blue(pixel) / 255f
        }
        return mesh.withColorArrays(out)
    }
}
