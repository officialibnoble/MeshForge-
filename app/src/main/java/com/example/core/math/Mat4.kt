package com.example.core.math

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure Kotlin column-major 4x4 matrix utilities (independent of android.opengl.Matrix so unit tests run cleanly on JVM).
 */
object Mat4 {
    fun identity(): FloatArray = FloatArray(16).also {
        it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f
    }

    fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (col in 0 until 4) {
            for (row in 0 until 4) {
                var sum = 0f
                for (k in 0 until 4) {
                    sum += a[k * 4 + row] * b[col * 4 + k]
                }
                out[col * 4 + row] = sum
            }
        }
        return out
    }

    fun composeTRS(
        position: Vec3,
        rotationDeg: Vec3,
        scale: Vec3,
    ): FloatArray {
        val t = translation(position.x, position.y, position.z)
        val rx = rotationX(rotationDeg.x)
        val ry = rotationY(rotationDeg.y)
        val rz = rotationZ(rotationDeg.z)
        val s = scaling(scale.x, scale.y, scale.z)
        return multiply(t, multiply(ry, multiply(rx, multiply(rz, s))))
    }

    fun translation(x: Float, y: Float, z: Float): FloatArray = identity().also {
        it[12] = x; it[13] = y; it[14] = z
    }

    fun scaling(x: Float, y: Float, z: Float): FloatArray = identity().also {
        it[0] = x; it[5] = y; it[10] = z
    }

    fun rotationX(deg: Float): FloatArray {
        val rad = Math.toRadians(deg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return identity().also {
            it[5] = c; it[6] = s; it[9] = -s; it[10] = c
        }
    }

    fun rotationY(deg: Float): FloatArray {
        val rad = Math.toRadians(deg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return identity().also {
            it[0] = c; it[2] = -s; it[8] = s; it[10] = c
        }
    }

    fun rotationZ(deg: Float): FloatArray {
        val rad = Math.toRadians(deg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return identity().also {
            it[0] = c; it[1] = s; it[4] = -s; it[5] = c
        }
    }

    fun perspective(fovDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val f = 1f / tan(Math.toRadians(fovDeg.toDouble() * 0.5)).toFloat()
        val out = FloatArray(16)
        out[0] = f / aspect.coerceAtLeast(0.01f)
        out[5] = f
        out[10] = (far + near) / (near - far)
        out[11] = -1f
        out[14] = (2f * far * near) / (near - far)
        return out
    }

    fun lookAt(eye: Vec3, center: Vec3, up: Vec3): FloatArray {
        val f = (center - eye).normalized()
        val s = f.cross(up).normalized()
        val u = s.cross(f)
        return FloatArray(16).also { m ->
            m[0] = s.x; m[4] = s.y; m[8] = s.z; m[12] = -s.dot(eye)
            m[1] = u.x; m[5] = u.y; m[9] = u.z; m[13] = -u.dot(eye)
            m[2] = -f.x; m[6] = -f.y; m[10] = -f.z; m[14] = f.dot(eye)
            m[3] = 0f; m[7] = 0f; m[11] = 0f; m[15] = 1f
        }
    }

    fun transformPoint(m: FloatArray, v: Vec3): Vec3 {
        val x = m[0] * v.x + m[4] * v.y + m[8] * v.z + m[12]
        val y = m[1] * v.x + m[5] * v.y + m[9] * v.z + m[13]
        val z = m[2] * v.x + m[6] * v.y + m[10] * v.z + m[14]
        val w = m[3] * v.x + m[7] * v.y + m[11] * v.z + m[15]
        return if (w != 0f && w != 1f) Vec3(x / w, y / w, z / w) else Vec3(x, y, z)
    }

    fun projectToScreen(mvp: FloatArray, point: Vec3, width: Float, height: Float): Pair<Float, Float>? {
        val x = mvp[0] * point.x + mvp[4] * point.y + mvp[8] * point.z + mvp[12]
        val y = mvp[1] * point.x + mvp[5] * point.y + mvp[9] * point.z + mvp[13]
        val w = mvp[3] * point.x + mvp[7] * point.y + mvp[11] * point.z + mvp[15]
        if (w <= 0.001f) return null
        val ndcX = x / w
        val ndcY = y / w
        val sx = (ndcX * 0.5f + 0.5f) * width
        val sy = (1f - (ndcY * 0.5f + 0.5f)) * height
        return sx to sy
    }
}
