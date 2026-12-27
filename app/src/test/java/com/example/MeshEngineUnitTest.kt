package com.example

import com.example.core.geometry.MeshOperations
import com.example.core.geometry.PrimitiveFactory
import com.example.core.geometry.TextureRefiner
import com.example.core.io.MeshIO
import com.example.core.math.Vec3
import com.example.core.model.ColorFilterPreset
import com.example.core.model.PostProcessSettings
import com.example.core.model.SculptMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshEngineUnitTest {

    @Test
    fun primitiveSubdivideIncreasesTriangleCountBy4x() {
        val cube = PrimitiveFactory.createCube(1.0f)
        assertEquals(12, cube.triangleCount)
        val sub = MeshOperations.subdivide(cube)
        assertEquals(48, sub.triangleCount)
    }

    @Test
    fun laplacianSmoothAndDecimateProduceValidGeometry() {
        val sphere = PrimitiveFactory.createSphere(1.0f, 18, 12)
        val smoothed = MeshOperations.laplacianSmooth(sphere, 0.4f, 2)
        assertEquals(sphere.vertexCount, smoothed.vertexCount)
        val decimated = MeshOperations.decimate(sphere, 10)
        assertTrue(decimated.triangleCount > 0)
        assertTrue(decimated.triangleCount < sphere.triangleCount)
    }

    @Test
    fun sculptRadialMovesNearbyVertices() {
        val sphere = PrimitiveFactory.createSphere(1.0f, 16, 12)
        val center = Vec3(sphere.positions[0], sphere.positions[1], sphere.positions[2])
        val sculpted = MeshOperations.sculptRadial(sphere, center, 0.8f, 0.25f, SculptMode.PUSH)
        val d = Vec3(
            sculpted.positions[0] - sphere.positions[0],
            sculpted.positions[1] - sphere.positions[1],
            sculpted.positions[2] - sphere.positions[2],
        ).length()
        assertTrue("Expected vertex displacement > 0.05, got $d", d > 0.05f)
    }

    @Test
    fun objStlPlyGltfExportsAndImportsRoundTrip() {
        val mesh = PrimitiveFactory.createTorus(0.8f, 0.25f, 12, 8)
        val obj = MeshIO.exportObj(mesh, "TestTorus")
        val parsedObj = MeshIO.importObj(obj)
        assertEquals(mesh.triangleCount, parsedObj.triangleCount)

        val stl = MeshIO.exportBinaryStl(mesh)
        assertEquals(84 + mesh.triangleCount * 50, stl.size)
        val parsedStl = MeshIO.importStl(stl)
        assertEquals(mesh.triangleCount, parsedStl.triangleCount)

        val ply = MeshIO.exportPly(mesh)
        val parsedPly = MeshIO.importPly(ply)
        assertEquals(mesh.triangleCount, parsedPly.triangleCount)

        val gltf = MeshIO.exportGltf(mesh, "TestTorus")
        assertTrue(gltf.contains("\"version\":\"2.0\""))
        assertTrue(gltf.contains("COLOR_0"))
    }

    @Test
    fun bakePostProcessModifiesVertexColorsCorrectly() {
        val cube = PrimitiveFactory.createCube(1.0f, Triple(0.2f, 0.6f, 0.9f))
        val monoSettings = PostProcessSettings().withPreset(ColorFilterPreset.NOIR_INK)
        val baked = TextureRefiner.bakePostProcessToColors(cube, monoSettings)
        val r = baked.colors[0]
        val g = baked.colors[1]
        val b = baked.colors[2]
        assertTrue("Expected monochrome equal RGB channels", kotlin.math.abs(r - g) < 0.05f && kotlin.math.abs(g - b) < 0.05f)
    }
}
