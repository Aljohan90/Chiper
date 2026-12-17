package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StorageLocationDao {
    @Query("SELECT * FROM storage_locations ORDER BY addedAt DESC")
    fun getAllLocations(): Flow<List<StorageLocationEntity>>

    @Query("SELECT * FROM storage_locations WHERE treeUri = :treeUri LIMIT 1")
    suspend fun findByUri(treeUri: String): StorageLocationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocation(location: StorageLocationEntity): Long

    @Query("DELETE FROM storage_locations WHERE id = :id")
    suspend fun deleteById(id: Long)
}
