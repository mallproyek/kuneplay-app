package com.kuneplay.app.data.telemetry

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.kuneplay.app.core.registry.PluginRegistry
import com.kuneplay.app.core.telemetry.CrashBreadcrumbTracker
import com.kuneplay.app.core.telemetry.FeedbackHubClient
import com.kuneplay.app.core.telemetry.PendingCrashReport
import com.kuneplay.app.core.telemetry.PendingCrashStore
import com.kuneplay.app.core.telemetry.TelemetrySanitizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class AppDiagnosticsSnapshot(
    val appVersion: String,
    val versionCode: Int,
    val deviceModel: String,
    val androidSdk: Int,
    val activePlugins: List<String>,
    val breadcrumbs: List<String>,
    val installHash: String,
) {
    fun shortSummaryLabel(): String {
        val pluginPart = when (activePlugins.size) {
            0 -> "No plugins"
            1 -> "1 plugin"
            else -> "${activePlugins.size} plugins"
        }
        return "v$appVersion · $deviceModel · Android ${Build.VERSION.RELEASE} · $pluginPart"
    }
}

/**
 * Privacy-first, offline-safe automatic crash catcher for Euthopiar Mobile.
 *
 * - Captures unhandled JVM exceptions into a bounded disk queue in < 3 ms with zero PII.
 * - Flushes queued crashes silently on next app startup when enabled.
 * - Never blocks cold start and always delegates to the previous default exception handler.
 */
object AppCrashReporter {
    private const val PREFS_NAME = "kuneplay_telemetry"
    private const val KEY_ENABLED = "crash_reporting_enabled"
    private const val KEY_INSTALL_HASH = "anonymous_install_hash"
    private const val CRASH_DIR_NAME = "kuneplay_pending_crashes"

    private val installed = AtomicBoolean(false)
    private val flushing = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun install(application: Application) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = application.applicationContext
        val store = PendingCrashStore(File(appContext.filesDir, CRASH_DIR_NAME))
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        // Ensure anonymous install hash exists off the crashing path
        scope.launch {
            runCatching { getOrCreateInstallHash(appContext) }
        }

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                if (isEnabledSync(appContext)) {
                    val report = buildCrashReport(appContext, throwable)
                    store.writeSync(report)
                }
            } catch (_: Throwable) {
                // Never interfere with default crash termination
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun setEnabledSync(context: Context, enabled: Boolean) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply()
        }
    }

    fun isEnabledSync(context: Context): Boolean {
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true)
        }.getOrDefault(true)
    }

    fun pendingCrashCount(context: Context): Int {
        return PendingCrashStore(File(context.applicationContext.filesDir, CRASH_DIR_NAME)).count()
    }

    fun flushPendingAsync(context: Context, initialDelayMs: Long = 4_500L) {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) return
        val appContext = context.applicationContext
        scope.launch {
            if (initialDelayMs > 0L) delay(initialDelayMs)
            if (!isEnabledSync(appContext)) return@launch
            if (!flushing.compareAndSet(false, true)) return@launch
            try {
                val store = PendingCrashStore(File(appContext.filesDir, CRASH_DIR_NAME))
                val pending = store.listPendingFiles()
                for (file in pending) {
                    val report = store.read(file)
                    if (report == null) {
                        store.delete(file)
                        continue
                    }
                    val delivered = FeedbackHubClient.uploadCrash(report)
                    if (delivered) {
                        store.delete(file)
                    } else {
                        // Network likely offline; stop and retry on next launch
                        break
                    }
                }
            } finally {
                flushing.set(false)
            }
        }
    }

    fun collectDiagnostics(context: Context): AppDiagnosticsSnapshot {
        val appContext = context.applicationContext
        val (verName, verCode) = readVersionInfo(appContext)
        val activePlugins = runCatching {
            PluginRegistry.Default.plugins.value
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(12)
        }.getOrDefault(emptyList())

        return AppDiagnosticsSnapshot(
            appVersion = verName,
            versionCode = verCode,
            deviceModel = buildDeviceModelLabel(),
            androidSdk = Build.VERSION.SDK_INT,
            activePlugins = activePlugins,
            breadcrumbs = CrashBreadcrumbTracker.snapshot(),
            installHash = getOrCreateInstallHash(appContext),
        )
    }

    private fun buildCrashReport(context: Context, throwable: Throwable): PendingCrashReport {
        val (verName, verCode) = readVersionInfo(context)
        val sw = StringWriter(2048)
        throwable.printStackTrace(PrintWriter(sw))
        val rootCause = generateSequence(throwable) { it.cause }.lastOrNull() ?: throwable
        val sanitizedStack = TelemetrySanitizer.sanitize(sw.toString(), maxLength = 20_000)
        val sanitizedMsg = TelemetrySanitizer.sanitize(rootCause.message ?: throwable.message, maxLength = 500)

        return PendingCrashReport(
            platform = "mobile",
            exceptionClass = rootCause.javaClass.name,
            exceptionMessage = sanitizedMsg,
            stackTrace = sanitizedStack,
            appVersion = verName,
            versionCode = verCode,
            deviceModel = buildDeviceModelLabel(),
            androidSdk = Build.VERSION.SDK_INT,
            breadcrumbs = CrashBreadcrumbTracker.snapshot(),
            installHash = getOrCreateInstallHash(context),
            capturedAtMs = System.currentTimeMillis(),
        )
    }

    private fun readVersionInfo(context: Context): Pair<String, Int> {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val name = info.versionName ?: "1.0.0"
            val code = PackageInfoCompat.getLongVersionCode(info).toInt()
            name to code
        }.getOrDefault("1.0.0" to 0)
    }

    private fun buildDeviceModelLabel(): String {
        val brand = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val combined = if (brand.isNotEmpty() && !model.startsWith(brand, ignoreCase = true)) {
            "$brand $model"
        } else {
            model.ifEmpty { "Android" }
        }
        return combined.replaceFirstChar { it.uppercaseChar() }.take(72)
    }

    private fun getOrCreateInstallHash(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_INSTALL_HASH, null)
        if (!existing.isNullOrBlank()) return existing
        val raw = UUID.randomUUID().toString()
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hashed = digest.joinToString("") { "%02x".format(it) }.take(24)
        prefs.edit().putString(KEY_INSTALL_HASH, hashed).apply()
        return hashed
    }
}
