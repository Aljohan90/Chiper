package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "asymmetric_keys")
data class AsymmetricKeyEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val publicKeyArmored: String,
    val privateKeyBase64: String?, // Null for contact-only public keys
    val isOwnIdentity: Boolean,
    val fingerprint: String,
    val createdAt: Long = System.currentTimeMillis()
)
