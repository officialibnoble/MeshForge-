package com.example.core.io

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.core.model.ExportFormat
import com.example.core.model.SceneState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ExportResult(
    val file: File,
    val format: ExportFormat,
    val sizeBytes: Long,
    val vertexCount: Int,
    val triangleCount: Int,
)

object ExportManager {

    suspend fun exportToCache(
        context: Context,
        scene: SceneState,
        format: ExportFormat,
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = scene.name.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "meshforge_scene" }
            val file = File(exportDir, "$safeName.${format.extension}")
            val merged = MeshIO.mergeSceneObjects(scene)

            when (format) {
                ExportFormat.OBJ -> file.writeText(MeshIO.exportObj(merged, safeName), Charsets.UTF_8)
                ExportFormat.STL -> file.writeBytes(MeshIO.exportBinaryStl(merged))
                ExportFormat.PLY -> file.writeText(MeshIO.exportPly(merged), Charsets.UTF_8)
                ExportFormat.GLTF -> file.writeText(MeshIO.exportGltf(merged, safeName), Charsets.UTF_8)
                ExportFormat.MFSCENE -> file.writeText(MeshIO.exportSceneJson(scene), Charsets.UTF_8)
            }

            ExportResult(
                file = file,
                format = format,
                sizeBytes = file.length(),
                vertexCount = merged.vertexCount,
                triangleCount = merged.triangleCount,
            )
        }
    }

    suspend fun writeToSafUri(
        context: Context,
        uri: Uri,
        scene: SceneState,
        format: ExportFormat,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val merged = MeshIO.mergeSceneObjects(scene)
            val bytes = when (format) {
                ExportFormat.OBJ -> MeshIO.exportObj(merged, scene.name).toByteArray(Charsets.UTF_8)
                ExportFormat.STL -> MeshIO.exportBinaryStl(merged)
                ExportFormat.PLY -> MeshIO.exportPly(merged).toByteArray(Charsets.UTF_8)
                ExportFormat.GLTF -> MeshIO.exportGltf(merged, scene.name).toByteArray(Charsets.UTF_8)
                ExportFormat.MFSCENE -> MeshIO.exportSceneJson(scene).toByteArray(Charsets.UTF_8)
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Could not open destination file for writing.")
            bytes.size.toLong()
        }
    }

    suspend fun readFromSafUri(context: Context, uri: Uri): Result<Pair<String, ByteArray>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(context, uri) ?: "imported_mesh.obj"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected file.")
                fileName to bytes
            }
        }

    fun shareFile(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share 3D File").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
