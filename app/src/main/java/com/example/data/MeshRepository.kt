package com.example.data

import android.content.Context
import com.example.core.geometry.PrimitiveFactory
import com.example.core.io.MeshIO
import com.example.core.model.SceneState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MeshRepository(
    private val context: Context,
    private val dao: MeshDao,
) {
    val projects: Flow<List<MeshProjectEntity>> = dao.observeAll()

    private val projectsDir: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    suspend fun seedStarterProjectsIfEmpty() = withContext(Dispatchers.IO) {
        if (dao.count() == 0) {
            saveScene(PrimitiveFactory.buildStarterSceneSculpture())
            saveScene(PrimitiveFactory.buildStarterSceneAlpine())
            saveScene(PrimitiveFactory.buildStarterSceneCourtyard())
        }
    }

    suspend fun saveScene(scene: SceneState, asNewId: Boolean = false): SceneState =
        withContext(Dispatchers.IO) {
            val id = if (asNewId || scene.projectId.isNullOrBlank()) UUID.randomUUID().toString() else scene.projectId
            val updatedScene = scene.copy(projectId = id)
            val file = File(projectsDir, "$id.mfscene.json")
            val json = MeshIO.exportSceneJson(updatedScene)
            file.writeText(json, Charsets.UTF_8)
            dao.upsert(
                MeshProjectEntity(
                    id = id,
                    name = updatedScene.name,
                    category = updatedScene.category,
                    filePath = file.absolutePath,
                    vertexCount = updatedScene.totalVertices,
                    triangleCount = updatedScene.totalTriangles,
                    objectCount = updatedScene.objects.size,
                    filterPreset = updatedScene.environment.postProcess.filterPreset.label,
                    updatedAt = System.currentTimeMillis(),
                    sizeBytes = file.length(),
                )
            )
            updatedScene
        }

    suspend fun loadScene(id: String): Result<SceneState> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = dao.getById(id) ?: error("Project not found.")
            val file = File(entity.filePath)
            require(file.exists()) { "Scene file missing on disk." }
            MeshIO.importSceneJson(file.readText(Charsets.UTF_8)).copy(
                projectId = entity.id,
                name = entity.name,
                category = entity.category,
            )
        }
    }

    suspend fun renameProject(id: String, newName: String) = withContext(Dispatchers.IO) {
        val entity = dao.getById(id) ?: return@withContext
        dao.upsert(entity.copy(name = newName.trim().ifBlank { entity.name }, updatedAt = System.currentTimeMillis()))
    }

    suspend fun duplicateProject(id: String) = withContext(Dispatchers.IO) {
        loadScene(id).onSuccess { loaded ->
            saveScene(loaded.copy(name = "${loaded.name} Copy"), asNewId = true)
        }
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        val entity = dao.getById(id)
        if (entity != null) {
            runCatching { File(entity.filePath).delete() }
            dao.deleteById(id)
        }
    }
}
