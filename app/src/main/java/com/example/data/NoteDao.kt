package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM secure_notes ORDER BY isPinned DESC, updatedAt DESC")
    fun getAllNotes(): Flow<List<SecureNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: SecureNoteEntity): Long

    @Query("UPDATE secure_notes SET isTrashed = :trashed, trashedAt = :trashedAt WHERE id = :id")
    suspend fun setTrashed(id: Long, trashed: Boolean, trashedAt: Long?)

    @Query("UPDATE secure_notes SET isStarred = :starred WHERE id = :id")
    suspend fun setStarred(id: Long, starred: Boolean)

    @Query("DELETE FROM secure_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM secure_notes WHERE isTrashed = 1")
    suspend fun emptyTrash()

    @Query("DELETE FROM secure_notes")
    suspend fun clearAll()
}
