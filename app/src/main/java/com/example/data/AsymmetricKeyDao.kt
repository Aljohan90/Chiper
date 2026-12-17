package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AsymmetricKeyDao {
    @Query("SELECT * FROM asymmetric_keys ORDER BY isOwnIdentity DESC, createdAt DESC")
    fun getAllKeys(): Flow<List<AsymmetricKeyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKey(key: AsymmetricKeyEntity): Long

    @Query("DELETE FROM asymmetric_keys WHERE id = :id")
    suspend fun deleteById(id: Long)
}
