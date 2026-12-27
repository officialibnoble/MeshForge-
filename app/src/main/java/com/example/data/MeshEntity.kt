package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "mesh_projects")
data class MeshProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String, // "model", "scan", "environment", "imported"
    val filePath: String,
    val vertexCount: Int,
    val triangleCount: Int,
    val objectCount: Int,
    val filterPreset: String,
    val updatedAt: Long,
    val sizeBytes: Long,
)
