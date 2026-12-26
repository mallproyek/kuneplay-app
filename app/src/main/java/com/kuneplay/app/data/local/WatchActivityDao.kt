package com.kuneplay.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchActivityDao {

    @Query("SELECT * FROM watch_activity WHERE userId = :userId ORDER BY activityDate DESC")
    fun observeForUser(userId: String): Flow<List<WatchActivityEntity>>

    @Query("SELECT * FROM watch_activity WHERE userId = :userId ORDER BY activityDate DESC")
    suspend fun getAllForUser(userId: String): List<WatchActivityEntity>

    @Query("SELECT * FROM watch_activity WHERE userId = :userId AND isSynced = 0 ORDER BY activityDate ASC")
    suspend fun getUnsyncedForUser(userId: String): List<WatchActivityEntity>

    @Query("SELECT * FROM watch_activity WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WatchActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchActivityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<WatchActivityEntity>)

    /**
     * Marks a row synced only if no newer local write occurred while the upload was in flight.
     */
    @Query(
        "UPDATE watch_activity SET isSynced = 1 " +
            "WHERE id = :id AND clientUpdatedAtMs <= :uploadedClientUpdatedAtMs"
    )
    suspend fun markSyncedIfUnchanged(id: String, uploadedClientUpdatedAtMs: Long)

    @Query("DELETE FROM watch_activity WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}
