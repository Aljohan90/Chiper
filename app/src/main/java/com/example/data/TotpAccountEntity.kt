package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "totp_accounts")
data class TotpAccountEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val issuer: String,
    val accountName: String,
    val encryptedSecretBase32: String, // Keystore AES-256-GCM protected Base32 seed
    val algorithm: String = "SHA1",
    val digits: Int = 6,
    val periodSeconds: Int = 30,
    val isHotp: Boolean = false,
    val counter: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)
