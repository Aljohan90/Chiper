package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class StorageType(
    val displayName: String,
    val subtitle: String
) {
    DRIVE(
        displayName = "Drive",
        subtitle = "External SSD, SD card, or network drive"
    ),
    USB(
        displayName = "USB",
        subtitle = "USB OTG flash drive or hardware key"
    ),
    PHONE_STORAGE(
        displayName = "Phone Storage",
        subtitle = "Internal device folder via Android SAF"
    ),
    CLOUD_STORAGE(
        displayName = "Cloud Storage",
        subtitle = "Google Drive, OneDrive, Dropbox, or Nextcloud"
    );

    companion object {
        fun fromName(name: String): StorageType =
            entries.firstOrNull { it.name == name } ?: PHONE_STORAGE
    }
}

@Entity(tableName = "storage_locations")
data class StorageLocationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val label: String,
    val storageType: String,
    val treeUri: String,
    val displayPath: String,
    val addedAt: Long = System.currentTimeMillis()
)
