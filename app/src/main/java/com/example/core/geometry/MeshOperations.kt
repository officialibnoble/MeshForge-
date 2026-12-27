package com.example.core.geometry

import com.example.core.math.BoundingBox
import com.example.core.math.Vec3
import com.example.core.model.MeshData
import com.example.core.model.SculptMode
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

object MeshOperations {

    fun computeBoundingBox(mesh: MeshData): BoundingBox {
        if (mesh.vertexCount == 0) return BoundingBox(Vec3.ZERO, Vec3.ZERO)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        val p = mesh.positions
        var i = 0
        while (i < p.size) {
            val x = p[i]; val y = p[i + 1]; val z = p[i + 2]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
            i += 3
        }
        return BoundingBox(Vec3(minX, minY, minZ), Vec3(maxX, maxY, maxZ))
    }

    fun recomputeSmoothNormals(mesh: MeshData): MeshData {
        val normals = FloatArray(mesh.positions.size)
        val p = mesh.positions
        val idx = mesh.indices
        var i = 0
        while (i + 2 < idx.size) {
            val a = idx[i] * 3
            val b = idx[i + 1] * 3
            val c = idx[i + 2] * 3
            if (a + 2 < p.size && b + 2 < p.size && c + 2 < p.size) {
                val e1x = p[b] - p[a]; val e1y = p[b + 1] - p[a + 1]; val e1z = p[b + 2] - p[a + 2]
                val e2x = p[c] - p[a]; val e2y = p[c + 1] - p[a + 1]; val e2z = p[c + 2] - p[a + 2]
                val nx = e1y * e2z - e1z * e2y
                val ny = e1z * e2x - e1x * e2z
                val nz = e1x * e2y - e1y * e2x
                normals[a] += nx; normals[a + 1] += ny; normals[a + 2] += nz
                normals[b] += nx; normals[b + 1] += ny; normals[b + 2] += nz
                normals[c] += nx; normals[c + 1] += ny; normals[c + 2] += nz
            }
            i += 3
        }
        var v = 0
        while (v + 2 < normals.size) {
            val x = normals[v]; val y = normals[v + 1]; val z = normals[v + 2]
            val len = sqrt(x * x + y * y + z * z)
            if (len > 1e-6f) {
                normals[v] = x / len
                normals[v + 1] = y / len
                normals[v + 2] = z / len
            } else {
                normals[v] = 0f; normals[v + 1] = 1f; normals[v + 2] = 0f
            }
            v += 3
        }
        return MeshData(
            positions = mesh.positions.copyOf(),
            normals = normals,
            colors = mesh.colors.copyOf(),
            uvs = mesh.uvs.copyOf(),
            indices = mesh.indices.copyOf(),
        )
    }

    /**
     * Converts an indexed mesh to non-indexed flat-shaded triangles for crisp faceted look.
     */
    fun toFlatShaded(mesh: MeshData): MeshData {
        val triCount = mesh.triangleCount
        val newPos = FloatArray(triCount * 9)
        val newNorm = FloatArray(triCount * 9)
        val newCol = FloatArray(triCount * 9)
        val newUv = FloatArray(triCount * 6)
        val newIdx = IntArray(triCount * 3)
        val p = mesh.positions
        val c = mesh.colors
        val uv = mesh.uvs
        val idx = mesh.indices
        for (t in 0 until triCount) {
            val i0 = idx[t * 3]
            val i1 = idx[t * 3 + 1]
            val i2 = idx[t * 3 + 2]
            val p0 = Vec3(p[i0 * 3], p[i0 * 3 + 1], p[i0 * 3 + 2])
            val p1 = Vec3(p[i1 * 3], p[i1 * 3 + 1], p[i1 * 3 + 2])
            val p2 = Vec3(p[i2 * 3], p[i2 * 3 + 1], p[i2 * 3 + 2])
            val n = (p1 - p0).cross(p2 - p0).normalized()
            val corners = intArrayOf(i0, i1, i2)
            for (k in 0 until 3) {
                val src = corners[k]
                val dst = t * 3 + k
                newPos[dst * 3] = p[src * 3]
                newPos[dst * 3 + 1] = p[src * 3 + 1]
                newPos[dst * 3 + 2] = p[src * 3 + 2]
                newNorm[dst * 3] = n.x
                newNorm[dst * 3 + 1] = n.y
                newNorm[dst * 3 + 2] = n.z
                newCol[dst * 3] = c[src * 3]
                newCol[dst * 3 + 1] = c[src * 3 + 1]
                newCol[dst * 3 + 2] = c[src * 3 + 2]
                newUv[dst * 2] = uv[src * 2]
                newUv[dst * 2 + 1] = uv[src * 2 + 1]
                newIdx[dst] = dst
            }
        }
        return MeshData(newPos, newNorm, newCol, newUv, newIdx)
    }

    fun flipNormals(mesh: MeshData): MeshData {
        val newIdx = mesh.indices.copyOf()
        var i = 0
        while (i + 2 < newIdx.size) {
            val tmp = newIdx[i + 1]
            newIdx[i + 1] = newIdx[i + 2]
            newIdx[i + 2] = tmp
            i += 3
        }
        return recomputeSmoothNormals(
            MeshData(mesh.positions, mesh.normals, mesh.colors, mesh.uvs, newIdx)
        )
    }

    fun mirrorX(mesh: MeshData): MeshData {
        val newPos = mesh.positions.copyOf()
        var i = 0
        while (i < newPos.size) {
            newPos[i] = -newPos[i]
            i += 3
        }
        val newIdx = mesh.indices.copyOf()
        var t = 0
        while (t + 2 < newIdx.size) {
            val tmp = newIdx[t + 1]
            newIdx[t + 1] = newIdx[t + 2]
            newIdx[t + 2] = tmp
            t += 3
        }
        return recomputeSmoothNormals(
            MeshData(newPos, mesh.normals, mesh.colors, mesh.uvs, newIdx)
        )
    }

    fun centerAndNormalize(mesh: MeshData, targetExtent: Float = 2.0f, sitOnGround: Boolean = true): MeshData {
        val box = computeBoundingBox(mesh)
        val center = box.center
        val scale = targetExtent / box.maxExtent
        val newPos = FloatArray(mesh.positions.size)
        val yOffset = if (sitOnGround) (box.center.y - box.min.y) * scale else 0f
        var i = 0
        while (i < mesh.positions.size) {
            newPos[i] = (mesh.positions[i] - center.x) * scale
            newPos[i + 1] = (mesh.positions[i + 1] - center.y) * scale + yOffset
            newPos[i + 2] = (mesh.positions[i + 2] - center.z) * scale
            i += 3
        }
        return recomputeSmoothNormals(
            MeshData(newPos, mesh.normals, mesh.colors, mesh.uvs, mesh.indices)
        )
    }

    /**
     * Midpoint triangle subdivision (1 -> 4 triangles per face) with vertex attribute interpolation.
     * Capped at 60,000 triangles to keep mobile GPU & undo stack snappy.
     */
    fun subdivide(mesh: MeshData): MeshData {
        if (mesh.triangleCount > 15_000) return mesh
        val posList = mesh.positions.toMutableList()
        val colList = mesh.colors.toMutableList()
        val uvList = mesh.uvs.toMutableList()
        val edgeCache = HashMap<Long, Int>(mesh.indices.size)
        val newIdx = IntArray(mesh.triangleCount * 12)

        fun midpoint(a: Int, b: Int): Int {
            val lo = minOf(a, b)
            val hi = maxOf(a, b)
            val key = (lo.toLong() shl 32) or (hi.toLong() and 0xFFFFFFFFL)
            edgeCache[key]?.let { return it }
            val newIndex = posList.size / 3
            posList.add((posList[a * 3] + posList[b * 3]) * 0.5f)
            posList.add((posList[a * 3 + 1] + posList[b * 3 + 1]) * 0.5f)
            posList.add((posList[a * 3 + 2] + posList[b * 3 + 2]) * 0.5f)
            colList.add((colList[a * 3] + colList[b * 3]) * 0.5f)
            colList.add((colList[a * 3 + 1] + colList[b * 3 + 1]) * 0.5f)
            colList.add((colList[a * 3 + 2] + colList[b * 3 + 2]) * 0.5f)
            uvList.add((uvList[a * 2] + uvList[b * 2]) * 0.5f)
            uvList.add((uvList[a * 2 + 1] + uvList[b * 2 + 1]) * 0.5f)
            edgeCache[key] = newIndex
            return newIndex
        }

        val src = mesh.indices
        var outPtr = 0
        var t = 0
        while (t + 2 < src.size) {
            val v0 = src[t]
            val v1 = src[t + 1]
            val v2 = src[t + 2]
            val m01 = midpoint(v0, v1)
            val m12 = midpoint(v1, v2)
            val m20 = midpoint(v2, v0)
            newIdx[outPtr++] = v0; newIdx[outPtr++] = m01; newIdx[outPtr++] = m20
            newIdx[outPtr++] = v1; newIdx[outPtr++] = m12; newIdx[outPtr++] = m01
            newIdx[outPtr++] = v2; newIdx[outPtr++] = m20; newIdx[outPtr++] = m12
            newIdx[outPtr++] = m01; newIdx[outPtr++] = m12; newIdx[outPtr++] = m20
            t += 3
        }
        return recomputeSmoothNormals(
            MeshData(
                positions = posList.toFloatArray(),
                normals = FloatArray(posList.size),
                colors = colList.toFloatArray(),
                uvs = uvList.toFloatArray(),
                indices = newIdx,
            )
        )
    }

    /**
     * Laplacian mesh smoothing to remove scan noise while maintaining shape continuity.
     */
    fun laplacianSmooth(mesh: MeshData, factor: Float = 0.45f, iterations: Int = 2): MeshData {
        val vCount = mesh.vertexCount
        if (vCount == 0) return mesh
        var pos = mesh.positions.copyOf()
        val idx = mesh.indices
        val neighborsSum = FloatArray(vCount * 3)
        val neighborsCount = IntArray(vCount)

        repeat(iterations.coerceIn(1, 8)) {
            neighborsSum.fill(0f)
            neighborsCount.fill(0)
            var i = 0
            while (i + 2 < idx.size) {
                val a = idx[i]; val b = idx[i + 1]; val c = idx[i + 2]
                addEdgeAccum(pos, neighborsSum, neighborsCount, a, b)
                addEdgeAccum(pos, neighborsSum, neighborsCount, b, c)
                addEdgeAccum(pos, neighborsSum, neighborsCount, c, a)
                i += 3
            }
            val next = pos.copyOf()
            for (v in 0 until vCount) {
                val cnt = neighborsCount[v]
                if (cnt > 0) {
                    val ax = neighborsSum[v * 3] / cnt
                    val ay = neighborsSum[v * 3 + 1] / cnt
                    val az = neighborsSum[v * 3 + 2] / cnt
                    next[v * 3] = pos[v * 3] + (ax - pos[v * 3]) * factor
                    next[v * 3 + 1] = pos[v * 3 + 1] + (ay - pos[v * 3 + 1]) * factor
                    next[v * 3 + 2] = pos[v * 3 + 2] + (az - pos[v * 3 + 2]) * factor
                }
            }
            pos = next
        }
        return recomputeSmoothNormals(
            MeshData(pos, mesh.normals, mesh.colors, mesh.uvs, mesh.indices)
        )
    }

    private fun addEdgeAccum(
        pos: FloatArray,
        sum: FloatArray,
        count: IntArray,
        a: Int,
        b: Int,
    ) {
        sum[a * 3] += pos[b * 3]; sum[a * 3 + 1] += pos[b * 3 + 1]; sum[a * 3 + 2] += pos[b * 3 + 2]
        count[a]++
        sum[b * 3] += pos[a * 3]; sum[b * 3 + 1] += pos[a * 3 + 1]; sum[b * 3 + 2] += pos[a * 3 + 2]
        count[b]++
    }

    /**
     * Vertex clustering decimation reduces triangle count for lightweight mobile/web export.
     */
    fun decimate(mesh: MeshData, targetGrid: Int = 22): MeshData {
        if (mesh.triangleCount < 60) return mesh
        val box = computeBoundingBox(mesh)
        val extent = box.maxExtent
        val cell = (extent / targetGrid.coerceIn(6, 48)).coerceAtLeast(1e-4f)
        val map = HashMap<Long, Int>()
        val sumPos = mutableListOf<Float>()
        val sumCol = mutableListOf<Float>()
        val sumUv = mutableListOf<Float>()
        val counts = mutableListOf<Int>()
        val remap = IntArray(mesh.vertexCount)

        for (v in 0 until mesh.vertexCount) {
            val x = mesh.positions[v * 3]
            val y = mesh.positions[v * 3 + 1]
            val z = mesh.positions[v * 3 + 2]
            val gx = floor((x - box.min.x) / cell).toInt()
            val gy = floor((y - box.min.y) / cell).toInt()
            val gz = floor((z - box.min.z) / cell).toInt()
            val key = ((gx.toLong() and 0x1FFFFFL) shl 42) or
                ((gy.toLong() and 0x1FFFFFL) shl 21) or
                (gz.toLong() and 0x1FFFFFL)
            val cluster = map.getOrPut(key) {
                val id = counts.size
                sumPos.add(0f); sumPos.add(0f); sumPos.add(0f)
                sumCol.add(0f); sumCol.add(0f); sumCol.add(0f)
                sumUv.add(0f); sumUv.add(0f)
                counts.add(0)
                id
            }
            remap[v] = cluster
            sumPos[cluster * 3] += x
            sumPos[cluster * 3 + 1] += y
            sumPos[cluster * 3 + 2] += z
            sumCol[cluster * 3] += mesh.colors[v * 3]
            sumCol[cluster * 3 + 1] += mesh.colors[v * 3 + 1]
            sumCol[cluster * 3 + 2] += mesh.colors[v * 3 + 2]
            sumUv[cluster * 2] += mesh.uvs[v * 2]
            sumUv[cluster * 2 + 1] += mesh.uvs[v * 2 + 1]
            counts[cluster]++
        }

        val cCount = counts.size
        val newPos = FloatArray(cCount * 3)
        val newCol = FloatArray(cCount * 3)
        val newUv = FloatArray(cCount * 2)
        for (c in 0 until cCount) {
            val n = counts[c].toFloat()
            newPos[c * 3] = sumPos[c * 3] / n
            newPos[c * 3 + 1] = sumPos[c * 3 + 1] / n
            newPos[c * 3 + 2] = sumPos[c * 3 + 2] / n
            newCol[c * 3] = sumCol[c * 3] / n
            newCol[c * 3 + 1] = sumCol[c * 3 + 1] / n
            newCol[c * 3 + 2] = sumCol[c * 3 + 2] / n
            newUv[c * 2] = sumUv[c * 2] / n
            newUv[c * 2 + 1] = sumUv[c * 2 + 1] / n
        }

        val outIdx = ArrayList<Int>(mesh.indices.size)
        var i = 0
        while (i + 2 < mesh.indices.size) {
            val a = remap[mesh.indices[i]]
            val b = remap[mesh.indices[i + 1]]
            val c = remap[mesh.indices[i + 2]]
            if (a != b && b != c && c != a) {
                outIdx.add(a); outIdx.add(b); outIdx.add(c)
            }
            i += 3
        }
        if (outIdx.isEmpty()) return mesh
        return recomputeSmoothNormals(
            MeshData(newPos, FloatArray(newPos.size), newCol, newUv, outIdx.toIntArray())
        )
    }

    /**
     * Sculpt vertices around a local-space center point using smooth cosine falloff.
     */
    fun sculptRadial(
        mesh: MeshData,
        center: Vec3,
        radius: Float,
        strength: Float,
        mode: SculptMode,
    ): MeshData {
        val newPos = mesh.positions.copyOf()
        val r = radius.coerceAtLeast(0.05f)
        val p = mesh.positions
        val n = mesh.normals
        for (v in 0 until mesh.vertexCount) {
            val vx = p[v * 3]; val vy = p[v * 3 + 1]; val vz = p[v * 3 + 2]
            val dx = vx - center.x; val dy = vy - center.y; val dz = vz - center.z
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            if (dist < r) {
                val t = 1f - (dist / r)
                val falloff = 0.5f * (1f - cos(Math.PI * t).toFloat())
                when (mode) {
                    SculptMode.PUSH -> {
                        val delta = strength * falloff
                        newPos[v * 3] = vx + n[v * 3] * delta
                        newPos[v * 3 + 1] = vy + n[v * 3 + 1] * delta
                        newPos[v * 3 + 2] = vz + n[v * 3 + 2] * delta
                    }
                    SculptMode.PULL -> {
                        val delta = -strength * falloff
                        newPos[v * 3] = vx + n[v * 3] * delta
                        newPos[v * 3 + 1] = vy + n[v * 3 + 1] * delta
                        newPos[v * 3 + 2] = vz + n[v * 3 + 2] * delta
                    }
                    SculptMode.FLATTEN -> {
                        val targetY = center.y
                        newPos[v * 3 + 1] = vy + (targetY - vy) * falloff * strength.coerceIn(0f, 1f)
                    }
                    SculptMode.NOISE -> {
                        val wave = sin(vx * 7.3f + vz * 5.1f) * cos(vy * 6.7f - vx * 3.9f)
                        val delta = strength * falloff * wave
                        newPos[v * 3] = vx + n[v * 3] * delta
                        newPos[v * 3 + 1] = vy + n[v * 3 + 1] * delta
                        newPos[v * 3 + 2] = vz + n[v * 3 + 2] * delta
                    }
                    SculptMode.SMOOTH -> {
                        // Gentle pull toward center average in radius
                        val f = falloff * strength.coerceIn(0f, 0.5f)
                        newPos[v * 3] = vx + (center.x - vx) * f * 0.25f
                        newPos[v * 3 + 1] = vy + (center.y - vy) * f * 0.25f
                        newPos[v * 3 + 2] = vz + (center.z - vz) * f * 0.25f
                    }
                }
            }
        }
        return recomputeSmoothNormals(
            MeshData(newPos, mesh.normals, mesh.colors, mesh.uvs, mesh.indices)
        )
    }

    /**
     * Lifts the upper portion of a mesh along Y to extrude spires, pedestals, or walls.
     */
    fun extrudeTop(mesh: MeshData, amount: Float = 0.35f): MeshData {
        val box = computeBoundingBox(mesh)
        val threshold = box.min.y + box.size.y * 0.65f
        val newPos = mesh.positions.copyOf()
        for (v in 0 until mesh.vertexCount) {
            val y = newPos[v * 3 + 1]
            if (y >= threshold) {
                newPos[v * 3 + 1] = y + amount
            }
        }
        return recomputeSmoothNormals(
            MeshData(newPos, mesh.normals, mesh.colors, mesh.uvs, mesh.indices)
        )
    }

    /**
     * Nudge a single vertex by a world delta (for precision CAD editing).
     */
    fun moveVertex(mesh: MeshData, vertexIndex: Int, delta: Vec3): MeshData {
        if (vertexIndex !in 0 until mesh.vertexCount) return mesh
        val newPos = mesh.positions.copyOf()
        newPos[vertexIndex * 3] += delta.x
        newPos[vertexIndex * 3 + 1] += delta.y
        newPos[vertexIndex * 3 + 2] += delta.z
        return recomputeSmoothNormals(
            MeshData(newPos, mesh.normals, mesh.colors, mesh.uvs, mesh.indices)
        )
    }
}
