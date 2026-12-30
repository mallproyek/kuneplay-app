package com.kuneplay.app.core.provider

import com.kuneplay.app.core.model.UniversalPlugin
import com.kuneplay.app.core.registry.EmptyPlaceholderPlugin
import com.kuneplay.app.core.registry.PluginRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

/**
 * Result of a single provider call executed through [ProviderManager].
 */
sealed interface ProviderCallResult<out T> {
    val elapsedMs: Long

    data class Success<T>(
        val value: T,
        override val elapsedMs: Long
    ) : ProviderCallResult<T>

    data class Failure(
        override val elapsedMs: Long,
        val message: String,
        val timedOut: Boolean = false,
        val cause: Throwable? = null
    ) : ProviderCallResult<Nothing>
}

fun <T> ProviderCallResult<T>.valueOrNull(): T? = (this as? ProviderCallResult.Success)?.value

data class ProviderHealth(
    val consecutiveFailures: Int = 0,
    val totalFailures: Long = 0,
    val totalSuccesses: Long = 0,
    val lastFailureAtMs: Long = 0L,
    val cooldownUntilMs: Long = 0L,
    val lastErrorMessage: String? = null
) {
    fun isCoolingDown(nowMs: Long): Boolean = cooldownUntilMs > nowMs
}

/**
 * Central provider routing layer.
 *
 * Responsibilities for phase 2A:
 * - Resolve providers by content category while preserving explicit user/provider overrides.
 * - Keep the legacy single-active-plugin behavior when the active provider matches the category.
 * - Isolate provider failures/timeouts and keep lightweight in-memory health/cooldown state.
 * - Never mutate the registry or remove legacy/JS providers.
 */
class ProviderManager(
    private val registry: PluginRegistry,
    private val baseCooldownMs: Long = DEFAULT_BASE_COOLDOWN_MS,
    private val maxCooldownMs: Long = DEFAULT_MAX_COOLDOWN_MS,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val healthByName = ConcurrentHashMap<String, ProviderHealth>()

    /**
     * All enabled, usable providers in registry order. Disabled plugins are excluded.
     */
    fun enabledProviders(): List<UniversalPlugin> {
        return registry.getEnabledPlugins().filter(::isUsableProvider)
    }

    /**
     * Resolves provider candidates for [category], in automatic routing order.
     *
     * Explicit registered providers are always honored as a single candidate so existing
     * provider-specific flows and tests keep their behavior. Routing aliases such as
     * "tmdb", "all", or "universal" are treated as automatic routing.
     */
    fun resolveCandidates(
        category: ProviderCategory = ProviderCategory.ALL,
        requestedProvider: String? = null
    ): List<UniversalPlugin> {
        val requested = requestedProvider?.trim()?.takeIf { it.isNotBlank() }
        if (requested != null && !isRoutingAlias(requested)) {
            registry.getPlugin(requested)?.let { plugin ->
                if (isUsableProvider(plugin)) return listOf(plugin)
            }
        }

        val active = registry.activePlugin.value
        val activeName = active.name
        val now = clock()
        val priority = priorityNamesFor(category)

        return enabledProviders()
            .filter { plugin -> category.matches(plugin.supportedTypes) }
            .sortedWith(
                compareBy<UniversalPlugin>(
                    { if (isCoolingDown(it.name, now)) 1 else 0 },
                    { if (it.name.equals(activeName, ignoreCase = true)) 0 else 1 },
                    { pluginIndex(it, priority) },
                    { it.name.lowercase() }
                )
            )
    }

    /**
     * Returns the first provider candidate for [category] or null when none matches.
     * Callers remain responsible for their own last-resort fallback (e.g. the active plugin).
     */
    fun resolveProvider(
        requestedProvider: String? = null,
        category: ProviderCategory = ProviderCategory.ALL
    ): UniversalPlugin? = resolveCandidates(category, requestedProvider).firstOrNull()

    /**
     * Executes a provider call with timeout and failure isolation.
     *
     * Cancellation from the caller is rethrown; provider exceptions and timeouts are converted
     * into [ProviderCallResult.Failure] and recorded in health state.
     */
    suspend fun <T> runIsolated(
        provider: UniversalPlugin,
        operation: String,
        timeoutMs: Long? = null,
        block: suspend () -> T
    ): ProviderCallResult<T> {
        val startedAt = clock()
        return try {
            val value = if (timeoutMs != null) {
                withTimeout(timeoutMs) { block() }
            } else {
                block()
            }
            val elapsed = (clock() - startedAt).coerceAtLeast(0L)
            recordSuccess(provider.name)
            ProviderCallResult.Success(value = value, elapsedMs = elapsed)
        } catch (e: TimeoutCancellationException) {
            val elapsed = (clock() - startedAt).coerceAtLeast(0L)
            val message = "timeout after ${timeoutMs ?: elapsed}ms"
            recordFailure(provider.name, message)
            logFailure(provider.name, operation, message, elapsed)
            ProviderCallResult.Failure(
                elapsedMs = elapsed,
                message = message,
                timedOut = true,
                cause = e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val elapsed = (clock() - startedAt).coerceAtLeast(0L)
            val message = safeError(e)
            recordFailure(provider.name, message)
            logFailure(provider.name, operation, message, elapsed)
            ProviderCallResult.Failure(
                elapsedMs = elapsed,
                message = message,
                cause = e
            )
        }
    }

    /**
     * Runs [block] for every provider in parallel with per-provider failure isolation.
     * Results preserve input order.
     */
    suspend fun <T> runAllIsolated(
        providers: List<UniversalPlugin>,
        operation: String,
        timeoutMs: Long? = null,
        block: suspend (UniversalPlugin) -> T
    ): List<Pair<UniversalPlugin, ProviderCallResult<T>>> = supervisorScope {
        providers.map { provider ->
            async {
                provider to runIsolated(provider, operation, timeoutMs) { block(provider) }
            }
        }.awaitAll()
    }

    fun healthSnapshot(): Map<String, ProviderHealth> = healthByName.toMap()

    fun resetHealth() {
        healthByName.clear()
    }

    private fun recordSuccess(providerName: String) {
        healthByName.compute(providerName) { _, previous ->
            val base = previous ?: ProviderHealth()
            base.copy(
                consecutiveFailures = 0,
                totalSuccesses = base.totalSuccesses + 1,
                cooldownUntilMs = 0L,
                lastErrorMessage = null
            )
        }
    }

    private fun recordFailure(providerName: String, message: String) {
        val now = clock()
        healthByName.compute(providerName) { _, previous ->
            val base = previous ?: ProviderHealth()
            val failures = base.consecutiveFailures + 1
            val cooldown = cooldownForFailureCount(failures)
            base.copy(
                consecutiveFailures = failures,
                totalFailures = base.totalFailures + 1,
                lastFailureAtMs = now,
                cooldownUntilMs = now + cooldown,
                lastErrorMessage = message
            )
        }
    }

    private fun cooldownForFailureCount(failures: Int): Long {
        val shift = (failures - 1).coerceIn(0, 5)
        val multiplier = 1L shl shift
        return (baseCooldownMs.coerceAtLeast(0L) * multiplier).coerceAtMost(maxCooldownMs.coerceAtLeast(0L))
    }

    private fun isCoolingDown(providerName: String, nowMs: Long): Boolean {
        return healthByName[providerName]?.isCoolingDown(nowMs) == true
    }

    private fun pluginIndex(plugin: UniversalPlugin, priority: List<String>): Int {
        val idx = priority.indexOfFirst { it.equals(plugin.name, ignoreCase = true) }
        return if (idx >= 0) idx else Int.MAX_VALUE
    }

    private fun priorityNamesFor(category: ProviderCategory): List<String> = when (category) {
        ProviderCategory.MOVIES -> listOf("moviebox", "lk21")
        ProviderCategory.TV_SHOWS -> listOf("moviebox", "anifam", "lk21", "anichin")
        ProviderCategory.ANIME -> listOf("anifam", "moviebox", "otakudesu", "samehadaku", "anichin")
        ProviderCategory.LIVE_TV -> emptyList()
        ProviderCategory.ALL -> emptyList()
    }

    private fun isUsableProvider(plugin: UniversalPlugin): Boolean {
        if (plugin === EmptyPlaceholderPlugin) return false
        val name = plugin.name.trim()
        return name.isNotEmpty() && !name.equals("No Provider", ignoreCase = true)
    }

    private fun isRoutingAlias(name: String): Boolean = when (name.trim().lowercase()) {
        "tmdb", "all", "universal" -> true
        else -> false
    }

    private fun safeError(error: Throwable): String {
        val raw = error.message
            ?.lineSequence()
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
        val sanitized = raw
            .replace(URL_REGEX, "<url>")
            .replace(SECRET_PARAM_REGEX, "$1=<redacted>")
            .take(160)
        val typeName = error::class.java.simpleName.takeIf { it.isNotBlank() }
        return listOfNotNull(typeName, sanitized.takeIf { it.isNotBlank() }).joinToString(": ")
            .ifBlank { "provider error" }
    }

    private fun logFailure(providerName: String, operation: String, message: String, elapsedMs: Long) {
        runCatching {
            android.util.Log.w(
                "ProviderManager",
                "provider=$providerName op=${operation.take(48)} failed in ${elapsedMs}ms: $message"
            )
        }
    }

    companion object {
        const val DEFAULT_BASE_COOLDOWN_MS = 20_000L
        const val DEFAULT_MAX_COOLDOWN_MS = 5 * 60_000L

        private val URL_REGEX = Regex("""https?://\S+""")
        private val SECRET_PARAM_REGEX = Regex("""(?i)\b(token|key|signature|sig|auth|password|cookie)=([^\s&]+)""")
    }
}
