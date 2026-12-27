package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MeshDao {
    @Query("SELECT * FROM mesh_projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MeshProjectEntity>>

    @Query("SELECT COUNT(*) FROM mesh_projects")
    suspend fun count(): Int

    @Query("SELECT * FROM mesh_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MeshProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: MeshProjectEntity)

    @Query("DELETE FROM mesh_projects WHERE id = :id")
    suspend fun deleteById(id: String)
}
