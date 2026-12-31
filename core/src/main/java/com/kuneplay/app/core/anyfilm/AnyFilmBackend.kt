package com.kuneplay.app.core.anyfilm

import android.content.Context
import com.kuneplay.app.core.anyfilm.data.local.InMemoryMovieDao
import com.kuneplay.app.core.anyfilm.data.local.MovieDao
import com.kuneplay.app.core.anyfilm.data.network.AppDohDns
import com.kuneplay.app.core.anyfilm.data.network.CastleNetworkClient
import com.kuneplay.app.core.anyfilm.data.network.MovieBoxLocalRouter
import com.kuneplay.app.core.anyfilm.data.network.MovieBoxRetrofitClient
import com.kuneplay.app.core.anyfilm.data.network.MxPlayerNetworkClient
import com.kuneplay.app.core.anyfilm.data.network.PikaShowNetworkClient
import com.kuneplay.app.core.anyfilm.data.preferences.PreferencesManager
import com.kuneplay.app.core.anyfilm.data.repository.MovieRepository

/**
 * Entry point for the backend migrated from AnyFilm 4.11.
 *
 * Kuneplay keeps its own UI, database, authentication, Supabase sync, Media3 player,
 * and download stack. This object only wires the provider backend and its supporting
 * network/DNS/parser utilities manufactured by AnyFilm.
 */
object AnyFilmBackend {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var defaultPreferences: PreferencesManager? = null

    private val localDao: MovieDao by lazy { InMemoryMovieDao() }

    fun initialize(context: Context) {
        val app = context.applicationContext
        appContext = app
        defaultPreferences = PreferencesManager(app)
        AppDohDns.init(app)
        MxPlayerNetworkClient.init(app)
        PikaShowNetworkClient.init(app)
    }

    fun isInitialized(): Boolean = appContext != null

    fun applicationContext(): Context? = appContext

    fun preferences(context: Context = requireContext()): PreferencesManager =
        defaultPreferences ?: PreferencesManager(context.applicationContext).also { defaultPreferences = it }

    fun createRepository(
        context: Context = requireContext(),
        dao: MovieDao = localDao,
        provider: String? = null
    ): MovieRepository {
        val prefs = if (provider.isNullOrBlank()) {
            preferences(context)
        } else {
            PreferencesManager(context.applicationContext, provider)
        }
        return MovieRepository(
            api = MovieBoxRetrofitClient.getApi(prefs),
            dao = dao,
            prefs = prefs
        )
    }

    /**
     * Returns a repository bound to a specific migrated AnyFilm provider, or null when the
     * host application has not initialized the backend yet (e.g. isolated JVM unit tests).
     */
    fun repositoryOrNull(provider: String): MovieRepository? {
        val ctx = appContext ?: return null
        return createRepository(context = ctx, dao = localDao, provider = provider)
    }

    fun clearAllCaches(context: Context = requireContext()) {
        CastleNetworkClient.clearCache()
        MxPlayerNetworkClient.init(context)
        PikaShowNetworkClient.init(context)
        MovieBoxLocalRouter.getInstance(context).clearCache()
    }

    private fun requireContext(): Context =
        appContext ?: error("AnyFilmBackend.initialize(context) must be called first")
}
