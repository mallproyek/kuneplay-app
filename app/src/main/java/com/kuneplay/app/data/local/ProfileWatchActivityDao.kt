package com.kuneplay.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileWatchActivityDao {

    @Query(
        "SELECT * FROM profile_watch_activity " +
            "WHERE userId = :userId AND profileId = :profileId ORDER BY activityDate DESC"
    )
    fun observeForProfile(userId: String, profileId: String): Flow<List<ProfileWatchActivityEntity>>

    @Query("SELECT * FROM profile_watch_activity WHERE userId = :userId ORDER BY activityDate DESC")
    suspend fun getAllForUser(userId: String): List<ProfileWatchActivityEntity>

    @Query(
        "SELECT * FROM profile_watch_activity " +
            "WHERE userId = :userId AND profileId = :profileId ORDER BY activityDate DESC"
    )
    suspend fun getAllForProfile(userId: String, profileId: String): List<ProfileWatchActivityEntity>

    @Query(
        "SELECT * FROM profile_watch_activity " +
            "WHERE userId = :userId AND isSynced = 0 ORDER BY activityDate ASC"
    )
    suspend fun getUnsyncedForUser(userId: String): List<ProfileWatchActivityEntity>

    @Query("SELECT * FROM profile_watch_activity WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProfileWatchActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProfileWatchActivityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ProfileWatchActivityEntity>)

    /**
     * Marks a row synced only if no newer local write occurred while the upload was in flight.
     */
    @Query(
        "UPDATE profile_watch_activity SET isSynced = 1 " +
            "WHERE id = :id AND clientUpdatedAtMs <= :uploadedClientUpdatedAtMs"
    )
    suspend fun markSyncedIfUnchanged(id: String, uploadedClientUpdatedAtMs: Long)

    @Query("DELETE FROM profile_watch_activity WHERE userId = :userId")
    suspend fun clearForUser(userId: String)

    @Query("DELETE FROM profile_watch_activity WHERE userId = :userId AND profileId = :profileId")
    suspend fun clearForProfile(userId: String, profileId: String)
}
