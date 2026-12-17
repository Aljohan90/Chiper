package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vault_messages")
data class VaultMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val cipherMode: String,
    val encryptedPayload: String,
    val keyHint: String?,
    val createdAt: Long = System.currentTimeMillis(),
    val tags: String = "",
    val expiresAt: Long? = null,
    val isDecoy: Boolean = false,
    val burnAfterReading: Boolean = false
)
