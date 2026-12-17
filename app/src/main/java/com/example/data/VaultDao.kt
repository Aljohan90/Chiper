package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_messages WHERE isDecoy = :isDecoy ORDER BY createdAt DESC")
    fun getMessagesByVaultType(isDecoy: Boolean): Flow<List<VaultMessageEntity>>

    @Query("SELECT * FROM vault_messages ORDER BY createdAt DESC")
    fun getAllMessages(): Flow<List<VaultMessageEntity>>

    @Query("SELECT * FROM vault_messages WHERE id = :id LIMIT 1")
    suspend fun getMessageById(id: Long): VaultMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: VaultMessageEntity): Long

    @Delete
    suspend fun deleteMessage(message: VaultMessageEntity)

    @Query("DELETE FROM vault_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM vault_messages WHERE isDecoy = :isDecoy")
    suspend fun clearVaultByType(isDecoy: Boolean)

    @Query("DELETE FROM vault_messages")
    suspend fun clearVault()
}
