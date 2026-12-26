package com.kuneplay.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kuneplay.app.core.streak.DailyWatchRecord
import com.kuneplay.app.core.streak.StreakDateCodec
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "watch_activity",
    indices = [
        Index(value = ["userId", "activityDate"]),
        Index(value = ["userId", "isSynced"])
    ]
)
data class WatchActivityEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val deviceId: String,
    val profileId: String,
    val activityDate: String, // ISO-8601 local calendar date: yyyy-MM-dd
    val watchSeconds: Int = 0,
    val sessionsCount: Int = 1,
    val lastMediaId: String? = null,
    val isSynced: Boolean = false,
    val clientUpdatedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomainOrNull(): DailyWatchRecord? {
        val parsed = StreakDateCodec.parse(activityDate) ?: return null
        return DailyWatchRecord(
            userId = userId,
            deviceId = deviceId,
            profileId = profileId,
            activityDate = parsed,
            watchSeconds = watchSeconds,
            sessionsCount = sessionsCount,
            lastMediaId = lastMediaId,
            isSynced = isSynced,
            clientUpdatedAtMs = clientUpdatedAtMs,
        )
    }

    companion object {
        fun buildId(
            userId: String,
            deviceId: String,
            profileId: String,
            activityDate: String,
        ): String {
            val safeDevice = deviceId.trim().ifBlank { com.kuneplay.app.core.streak.DEFAULT_WATCH_DEVICE_ID }
            val safeProfile = profileId.trim().ifBlank { com.kuneplay.app.core.streak.ACCOUNT_WATCH_PROFILE_ID }
            return "$userId::$safeDevice::$safeProfile::$activityDate"
        }
    }
}
