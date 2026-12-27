package com.kuneplay.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Per-profile daily watch duration (Fase 10, Opsi A).
 *
 * Stored separately from account-level [WatchActivityEntity] so streaks remain account-wide
 * while profile statistics can report total watch time for the active profile only.
 * Primary key order mirrors Supabase `profile_watch_activity`:
 * `(user_id, profile_id, device_id, activity_date)`.
 */
@Serializable
@Entity(
    tableName = "profile_watch_activity",
    indices = [
        Index(value = ["userId", "profileId"]),
        Index(value = ["userId", "profileId", "activityDate"]),
        Index(value = ["userId", "isSynced"]),
    ]
)
data class ProfileWatchActivityEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val profileId: String,
    val deviceId: String,
    val activityDate: String, // ISO-8601 local calendar date: yyyy-MM-dd
    val watchSeconds: Int = 0,
    val isSynced: Boolean = false,
    val clientUpdatedAtMs: Long = System.currentTimeMillis(),
) {
    companion object {
        fun buildId(
            userId: String,
            profileId: String,
            deviceId: String,
            activityDate: String,
        ): String {
            val safeDevice = deviceId.trim().ifBlank { com.kuneplay.app.core.streak.DEFAULT_WATCH_DEVICE_ID }
            val safeProfile = profileId.trim().ifBlank { "default_user" }
            return "$userId::$safeProfile::$safeDevice::$activityDate"
        }
    }
}
