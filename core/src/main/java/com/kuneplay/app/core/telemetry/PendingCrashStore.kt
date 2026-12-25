package com.kuneplay.app.core.telemetry

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PendingCrashReport(
    val platform: String = "mobile",
    @SerialName("exception_class") val exceptionClass: String,
    @SerialName("exception_message") val exceptionMessage: String = "",
    @SerialName("stack_trace") val stackTrace: String,
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("version_code") val versionCode: Int? = null,
    @SerialName("device_model") val deviceModel: String = "",
    @SerialName("android_sdk") val androidSdk: Int? = null,
    val breadcrumbs: List<String> = emptyList(),
    @SerialName("install_hash") val installHash: String = "",
    @SerialName("captured_at_ms") val capturedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Lightweight, synchronous disk queue for unhandled crash reports.
 * Designed to complete in < 3 ms on the crashing thread with zero network or coroutine allocations.
 */
class PendingCrashStore(
    private val directory: File,
    private val maxQueuedFiles: Int = 8,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun writeSync(report: PendingCrashReport): File? {
        return runCatching {
            if (!directory.exists()) directory.mkdirs()
            pruneOverflow()
            val file = File(directory, "crash_${report.capturedAtMs}_${System.nanoTime() and 0xFFFF}.json")
            file.writeText(json.encodeToString(report), Charsets.UTF_8)
            file
        }.getOrNull()
    }

    fun listPendingFiles(): List<File> {
        if (!directory.exists()) return emptyList()
        return directory.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedBy { it.lastModified() }
            .orEmpty()
    }

    fun read(file: File): PendingCrashReport? {
        return runCatching {
            json.decodeFromString<PendingCrashReport>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun delete(file: File) {
        runCatching { file.delete() }
    }

    fun count(): Int = listPendingFiles().size

    private fun pruneOverflow() {
        val existing = listPendingFiles()
        if (existing.size < maxQueuedFiles) return
        val toRemove = existing.size - maxQueuedFiles + 1
        existing.take(toRemove).forEach { runCatching { it.delete() } }
    }
}
