package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TotpDao {
    @Query("SELECT * FROM totp_accounts ORDER BY issuer ASC, accountName ASC")
    fun getAllAccounts(): Flow<List<TotpAccountEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: TotpAccountEntity): Long

    @Query("UPDATE totp_accounts SET counter = :counter WHERE id = :id")
    suspend fun updateCounter(id: Long, counter: Long)

    @Query("DELETE FROM totp_accounts WHERE id = :id")
    suspend fun deleteById(id: Long)
}
