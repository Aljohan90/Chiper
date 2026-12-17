package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class VaultRepository(
    private val dao: VaultDao,
    private val storageDao: StorageLocationDao,
    private val asymmetricKeyDao: AsymmetricKeyDao,
    private val noteDao: NoteDao? = null,
    private val totpDao: TotpDao? = null
) {
    val realMessages: Flow<List<VaultMessageEntity>> = dao.getMessagesByVaultType(isDecoy = false)
    val decoyMessages: Flow<List<VaultMessageEntity>> = dao.getMessagesByVaultType(isDecoy = true)
    val allMessages: Flow<List<VaultMessageEntity>> = dao.getAllMessages()
    val allStorageLocations: Flow<List<StorageLocationEntity>> = storageDao.getAllLocations()
    val allAsymmetricKeys: Flow<List<AsymmetricKeyEntity>> = asymmetricKeyDao.getAllKeys()
    val allNotes: Flow<List<SecureNoteEntity>> = noteDao?.getAllNotes() ?: emptyFlow()
    val allTotpAccounts: Flow<List<TotpAccountEntity>> = totpDao?.getAllAccounts() ?: emptyFlow()

    suspend fun saveMessage(
        title: String,
        cipherMode: String,
        encryptedPayload: String,
        keyHint: String?,
        tags: String = "",
        expiresAt: Long? = null,
        isDecoy: Boolean = false,
        burnAfterReading: Boolean = false
    ): Long {
        val entity = VaultMessageEntity(
            title = title.ifBlank { "Encrypted Item" },
            cipherMode = cipherMode,
            encryptedPayload = encryptedPayload,
            keyHint = keyHint?.takeIf { it.isNotBlank() },
            tags = tags.trim(),
            expiresAt = expiresAt,
            isDecoy = isDecoy,
            burnAfterReading = burnAfterReading
        )
        return dao.insertMessage(entity)
    }

    suspend fun deleteMessage(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearVaultByType(isDecoy: Boolean) {
        dao.clearVaultByType(isDecoy)
    }

    suspend fun clearAll() {
        dao.clearVault()
    }

    suspend fun addStorageLocation(
        label: String,
        storageType: StorageType,
        treeUri: String,
        displayPath: String
    ): Long {
        val existing = storageDao.findByUri(treeUri)
        if (existing != null) {
            return existing.id
        }
        val entity = StorageLocationEntity(
            label = label.ifBlank { storageType.displayName },
            storageType = storageType.name,
            treeUri = treeUri,
            displayPath = displayPath
        )
        return storageDao.insertLocation(entity)
    }

    suspend fun removeStorageLocation(id: Long) {
        storageDao.deleteById(id)
    }

    suspend fun saveAsymmetricKey(key: AsymmetricKeyEntity): Long {
        return asymmetricKeyDao.insertKey(key)
    }

    suspend fun deleteAsymmetricKey(id: Long) {
        asymmetricKeyDao.deleteById(id)
    }

    suspend fun upsertNote(note: SecureNoteEntity): Long {
        return noteDao?.upsertNote(note) ?: 0L
    }

    suspend fun setNoteTrashed(id: Long, trashed: Boolean) {
        noteDao?.setTrashed(id, trashed, if (trashed) System.currentTimeMillis() else null)
    }

    suspend fun setNoteStarred(id: Long, starred: Boolean) {
        noteDao?.setStarred(id, starred)
    }

    suspend fun emptyNoteTrash() {
        noteDao?.emptyTrash()
    }

    suspend fun deleteNote(id: Long) {
        noteDao?.deleteById(id)
    }

    suspend fun upsertTotpAccount(account: TotpAccountEntity): Long {
        return totpDao?.upsertAccount(account) ?: 0L
    }

    suspend fun updateHotpCounter(id: Long, counter: Long) {
        totpDao?.updateCounter(id, counter)
    }

    suspend fun deleteTotpAccount(id: Long) {
        totpDao?.deleteById(id)
    }
}
