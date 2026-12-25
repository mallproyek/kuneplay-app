package com.kuneplay.app.ui.home

import android.app.Application
import kotlin.coroutines.coroutineContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.transformations
import com.kuneplay.app.ui.util.TrimTransparentTransformation
import com.kuneplay.app.core.addons.CatalogMetadataMediator
import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.repository.ProviderRepository
import com.kuneplay.app.core.util.AppSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.repository.LibraryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

import com.kuneplay.app.ui.util.UserError
import com.kuneplay.app.ui.util.toUserError
import com.kuneplay.app.ui.theme.ItemRemovalVisualState
import com.kuneplay.app.ui.theme.QuietRecedeMotionTokens
import com.kuneplay.app.ui.theme.computeBatchExitStaggers
import com.kuneplay.app.ui.theme.computeClearAllExitStaggers
import kotlinx.coroutines.Job

enum class HomeFilterTab(
    val label: String,
    @androidx.annotation.StringRes val labelRes: Int
) {
    ALL("All", com.kuneplay.app.R.string.home_tab_all),
    MOVIES("Movies", com.kuneplay.app.R.string.home_tab_movies),
    TV_SHOWS("TV Shows", com.kuneplay.app.R.string.home_tab_tv_shows),
    ANIME("Anime", com.kuneplay.app.R.string.home_tab_anime),
    TRENDING("Trending", com.kuneplay.app.R.string.home_tab_trending)
}

sealed interface HomeUiState {
    object Loading : HomeUiState
    data class Success(
        val heroItems: List<MediaItem>,
        val catalogRows: List<CatalogRow>,
        val availableTabs: List<HomeFilterTab> = listOf(HomeFilterTab.ALL),
        val filteredRows: List<CatalogRow> = catalogRows,
        val rowsByTab: Map<HomeFilterTab, List<CatalogRow>> = emptyMap(),
        val heroItemsByTab: Map<HomeFilterTab, List<MediaItem>> = emptyMap()
    ) : HomeUiState
    data class Error(
        val error: UserError = UserError.Unknown,
        val message: String = ""
    ) : HomeUiState
}

class HomeViewModel(
    application: Application,
    private val repository: ProviderRepository
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, ProviderRepository.Default)

    private val libraryRepository = LibraryRepository.getInstance(application)
    private val topTenRepository = com.kuneplay.app.data.repository.TopTenRepository.getInstance(application)
    private val preferencesRepository = com.kuneplay.app.data.preferences.PreferencesRepository.getInstance(application)
    private val _pendingRemovalContinueWatchingIds = MutableStateFlow<Set<String>>(emptySet())
    private val _pendingClearContinueWatching = MutableStateFlow(false)
    private val _continueWatchingRemovalStates = MutableStateFlow<Map<String, ItemRemovalVisualState>>(emptyMap())
    val continueWatchingRemovalStates: StateFlow<Map<String, ItemRemovalVisualState>> = _continueWatchingRemovalStates.asStateFlow()

    private val _isContinueWatchingClearing = MutableStateFlow(false)
    val isContinueWatchingClearing: StateFlow<Boolean> = _isContinueWatchingClearing.asStateFlow()

    private val _isContinueWatchingShelfCollapsed = MutableStateFlow(false)
    val isContinueWatchingShelfCollapsed: StateFlow<Boolean> = _isContinueWatchingShelfCollapsed.asStateFlow()

    private val _keepContinueWatchingShelfAlive = MutableStateFlow(false)
    val keepContinueWatchingShelfAlive: StateFlow<Boolean> = _keepContinueWatchingShelfAlive.asStateFlow()

    private var removalTxCounter = 0L
    private val continueWatchingMutationMutex = Mutex()

    val top10Style: StateFlow<com.kuneplay.app.data.preferences.Top10Style> = preferencesRepository.top10Style
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.kuneplay.app.data.preferences.Top10Style.PosterTinted)

    val sectionLabelStyle: StateFlow<com.kuneplay.app.data.preferences.SectionLabelStyle> = preferencesRepository.sectionLabelStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.kuneplay.app.data.preferences.SectionLabelStyle.AccentBar)

    val longPressStyle: StateFlow<com.kuneplay.app.ui.longpress.LongPressSheetStyle> = preferencesRepository.longPressStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.kuneplay.app.ui.longpress.LongPressSheetStyle.GLASS_MENU)

    val mediaReactions: StateFlow<Map<String, String>> = preferencesRepository.mediaReactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun setMediaReaction(mediaId: String, reaction: com.kuneplay.app.ui.longpress.UserReaction) {
        viewModelScope.launch {
            preferencesRepository.setMediaReaction(mediaId, if (reaction == com.kuneplay.app.ui.longpress.UserReaction.NONE) null else reaction.id)
        }
    }

    private val _selectedTab = MutableStateFlow(HomeFilterTab.ALL)
    val selectedTab: StateFlow<HomeFilterTab> = _selectedTab.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val universalTopTen: StateFlow<List<MediaItem>> =
        combine(_selectedTab, preferencesRepository.contentRegionPresets) { tab, presets ->
            tab to presets
        }.flatMapLatest { (tab, presets) ->
            when (tab) {
                HomeFilterTab.TRENDING -> flow {
                    val isGlobal = presets == listOf(com.kuneplay.app.core.model.ContentRegionPreset.GLOBAL)
                    val trendingAll = if (isGlobal) {
                        runCatching {
                            com.kuneplay.app.core.util.TmdbBridge.fetchTrendingAll(timeWindow = "day")
                        }.getOrDefault(emptyList()).filter { isTopTenSafe(it) }
                    } else {
                        emptyList()
                    }
                    if (trendingAll.isNotEmpty()) {
                        emit(trendingAll)
                    } else {
                        topTenRepository.observeTopTen(MediaType.MOVIE, presets = presets)
                            .collect { emit(it) }
                    }
                }
                HomeFilterTab.TV_SHOWS -> topTenRepository.observeTopTen(
                    MediaType.TV_SERIES,
                    presets = presets
                ).map { items -> items.filter { isTopTenSafe(it) } }
                HomeFilterTab.ANIME -> topTenRepository.observeTopTen(
                    MediaType.ANIME,
                    presets = presets
                ).map { items -> items.filter { isTopTenSafe(it) } }
                else -> topTenRepository.observeTopTen(
                    MediaType.MOVIE,
                    presets = presets
                )
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val watchlistItems: StateFlow<List<MediaItem>> =
        libraryRepository.watchlist
            .map { list ->
                list.map { entity ->
                    val type = try {
                        com.kuneplay.app.core.model.MediaType.valueOf(entity.mediaType)
                    } catch (_: Exception) {
                        com.kuneplay.app.core.model.MediaType.MOVIE
                    }
                    MediaItem(
                        id = entity.mediaId,
                        title = entity.title,
                        url = "",
                        posterUrl = entity.posterUrl,
                        backdropUrl = entity.backdropUrl,
                        type = type,
                        rating = entity.rating?.toString(),
                        year = entity.year
                    )
                }
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val continueWatching: StateFlow<List<PlaybackHistoryEntity>> =
        combine(
            libraryRepository.continueWatching,
            _pendingRemovalContinueWatchingIds,
            _pendingClearContinueWatching
        ) { items, pendingIds, pendingClear ->
            if (pendingClear) {
                emptyList()
            } else {
                items
                    .filter { it.id !in pendingIds }
                    .distinctBy { it.mediaId }
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val bookmarkedIds: StateFlow<Set<String>> =
        libraryRepository.watchlist
            .map { list -> list.map { it.mediaId }.toSet() }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptySet()
            )

    val playbackHistoryMap: StateFlow<Map<String, PlaybackHistoryEntity>> =
        combine(
            continueWatching,
            libraryRepository.history
        ) { cwList, histList ->
            val map = mutableMapOf<String, PlaybackHistoryEntity>()
            histList.forEach { item ->
                map.putIfAbsent(item.mediaId, item)
            }
            cwList.forEach { item ->
                map.putIfAbsent(item.mediaId, item)
            }
            map
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyMap()
        )

    val watchlistStatusMap: StateFlow<Map<String, String>> =
        libraryRepository.watchlist
            .map { list -> list.associate { it.mediaId to it.status } }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyMap()
            )

    fun toggleBookmark(item: MediaItem) {
        viewModelScope.launch {
            libraryRepository.toggleWatchlist(item)
        }
    }

    fun setWatchlistStatus(item: MediaItem, status: String) {
        viewModelScope.launch {
            if (status == "REMOVE") {
                libraryRepository.removeFromWatchlist(item.id)
            } else {
                libraryRepository.setWatchlistStatus(item, status)
            }
        }
    }

    fun removeFromWatchlist(mediaId: String) {
        viewModelScope.launch {
            libraryRepository.removeFromWatchlist(mediaId)
        }
    }

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var rawCatalogRows: List<CatalogRow> = emptyList()
    private var rawHeroItems: List<MediaItem> = emptyList()
    private var rawHeroItemsByTab: Map<HomeFilterTab, List<MediaItem>> = emptyMap()
    private var computedTabs: List<HomeFilterTab> = listOf(HomeFilterTab.ALL)
    private var animeCatalogRows: List<CatalogRow> = emptyList()
    private var lastHeroSeed: Long = 0L
    private val resolvedHeroLogoCache = mutableMapOf<String, String>()
    private var animeLoadJob: kotlinx.coroutines.Job? = null
    private val _isAnimeLoading = MutableStateFlow(false)
    val isAnimeLoading: StateFlow<Boolean> = _isAnimeLoading.asStateFlow()

    private fun isTopTenSafe(item: MediaItem): Boolean {
        if ((item.episodeCount ?: 0) > MAX_HERO_EPISODE_COUNT) return false
        if (item.genres.any { it.equals("Soap", ignoreCase = true) }) return false
        if (item.type == MediaType.TV_SERIES &&
            com.kuneplay.app.core.util.TmdbBridge.isIndianTvSerial(item)
        ) return false
        return true
    }

    private fun deduplicateCatalogRows(rows: List<CatalogRow>): List<CatalogRow> {
        val seen = mutableSetOf<String>()
        return rows.filter { row ->
            val key = "${row.title.trim().lowercase()}|${row.subtitle?.trim()?.lowercase().orEmpty()}"
            seen.add(key)
        }
    }

    private fun buildHeroMap(
        tabs: List<HomeFilterTab>,
        rowsMap: Map<HomeFilterTab, List<CatalogRow>>,
        allHeroes: List<MediaItem> = rawHeroItems
    ): Map<HomeFilterTab, List<MediaItem>> {
        val topTenFallback = universalTopTen.value
        return tabs.associateWith { tab ->
            val baseList = if (tab == HomeFilterTab.ALL && allHeroes.isNotEmpty()) {
                allHeroes.filter { isHeroEligible(it) }.takeIf { it.isNotEmpty() }
                    ?: buildHeroItemsForTab(tab, rowsMap[tab].orEmpty(), topTenFallback, lastHeroSeed)
            } else {
                buildHeroItemsForTab(tab, rowsMap[tab].orEmpty(), topTenFallback, lastHeroSeed)
            }
            baseList.map { item ->
                if (!item.logoUrl.isNullOrBlank()) {
                    item
                } else {
                    val backfilled = resolvedHeroLogoCache[item.id]
                    if (!backfilled.isNullOrBlank()) item.copy(logoUrl = backfilled) else item
                }
            }
        }
    }

    fun selectTab(tab: HomeFilterTab) {
        _selectedTab.value = tab
        updateSuccessState()
        if (tab == HomeFilterTab.ANIME && animeCatalogRows.isEmpty()) {
            loadAnimeCatalogIfNeeded()
        }
    }

    private fun loadAnimeCatalogIfNeeded() {
        if (_isAnimeLoading.value) return
        animeLoadJob?.cancel()
        animeLoadJob = viewModelScope.launch {
            _isAnimeLoading.value = true
            try {
                val fetched = repository.getAnimeCatalog()
                if (fetched.isNotEmpty()) {
                    animeCatalogRows = deduplicateCatalogRows(fetched)
                    updateSuccessState()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                android.util.Log.w("HomeViewModel", "Failed to load anime catalog: ${e.message}")
            } finally {
                _isAnimeLoading.value = false
            }
        }
    }

    private fun updateSuccessState() {
        if (rawCatalogRows.isEmpty()) return
        val rowsMap = computedTabs.associateWith { tab -> filterRowsForTab(tab, rawCatalogRows) }
        val heroMap = buildHeroMap(computedTabs, rowsMap, rawHeroItems)
        rawHeroItemsByTab = heroMap
        val currentTab = _selectedTab.value
        val filtered = rowsMap[currentTab] ?: filterRowsForTab(currentTab, rawCatalogRows)
        val activeHeroes = heroMap[currentTab]?.takeIf { it.isNotEmpty() } ?: rawHeroItems
        _uiState.value = HomeUiState.Success(
            heroItems = activeHeroes,
            catalogRows = rawCatalogRows,
            availableTabs = computedTabs,
            filteredRows = filtered,
            rowsByTab = rowsMap,
            heroItemsByTab = heroMap
        )
    }

    private fun filterRowsForTab(tab: HomeFilterTab, rows: List<CatalogRow>): List<CatalogRow> {
        return when (tab) {
            HomeFilterTab.ALL -> rows
            HomeFilterTab.TRENDING -> {
                val trendingRows = rows.filter { row ->
                    val t = row.title.lowercase()
                    val eb = row.eyebrow?.lowercase().orEmpty()
                    t.contains("trend") || t.contains("popular") || t.contains("featured") || t.contains("top") ||
                        eb == "trending" || eb == "spotlight"
                }
                if (trendingRows.isNotEmpty()) trendingRows else rows.take(2)
            }
            HomeFilterTab.MOVIES -> {
                val filtered = rows.mapNotNull { row ->
                    val matching = row.items.filter { classifyItem(it, row.title) == HomeFilterTab.MOVIES }
                    if (matching.isNotEmpty()) row.copy(items = matching) else null
                }
                if (filtered.isNotEmpty()) filtered else rows
            }
            HomeFilterTab.TV_SHOWS -> {
                val filtered = rows.mapNotNull { row ->
                    val matching = row.items.filter { classifyItem(it, row.title) == HomeFilterTab.TV_SHOWS }
                    if (matching.isNotEmpty()) row.copy(items = matching) else null
                }
                if (filtered.isNotEmpty()) filtered else rows
            }
            HomeFilterTab.ANIME -> {
                val existingAnimeRows = rows.mapNotNull { row ->
                    val matching = row.items.filter { classifyItem(it, row.title) == HomeFilterTab.ANIME }
                    if (matching.isNotEmpty()) row.copy(items = matching) else null
                }
                deduplicateCatalogRows(animeCatalogRows + existingAnimeRows)
            }
        }
    }

    private fun classifyItem(item: MediaItem, rowTitle: String): HomeFilterTab =
        classifyCatalogItem(item, rowTitle)

    init {
        viewModelScope.launch {
            preferencesRepository.contentRegionPresets
                .distinctUntilChanged()
                .collect { presets ->
                    com.kuneplay.app.core.util.TmdbBridge.activeRegionPresets = presets
                    com.kuneplay.app.core.addons.CatalogMetadataMediator.updateLocaleAndRegion(
                        appLanguageTag = com.kuneplay.app.data.preferences.AppLocaleManager.readSavedTagSync(getApplication()),
                        regionPresets = presets
                    )
                    loadCatalog()
                }
        }
        viewModelScope.launch {
            var lastRealPluginName: String? = null
            repository.activePlugin.collect { plugin ->
                val pluginName = plugin.name.trim()
                if (pluginName.isNotBlank() && !pluginName.equals("No Provider", ignoreCase = true)) {
                    if (lastRealPluginName != null && lastRealPluginName != pluginName) {
                        _selectedTab.value = HomeFilterTab.ALL
                    }
                    lastRealPluginName = pluginName
                }
            }
        }
    }

    fun removeFromContinueWatching(id: String) {
        viewModelScope.launch {
            libraryRepository.dismissFromContinueWatching(id)
        }
    }

    fun clearContinueWatching() {
        viewModelScope.launch {
            libraryRepository.clearContinueWatching(null)
        }
    }

    fun removeFromContinueWatchingWithUndo(
        id: String,
        onUndoAvailable: (undoAction: () -> Unit) -> Unit
    ) {
        _pendingRemovalContinueWatchingIds.update { it + id }
        var affectedIds: List<String> = emptyList()
        var undoRequestedBeforeCommit = false
        val dismissJob = viewModelScope.launch {
            continueWatchingMutationMutex.withLock {
                if (!undoRequestedBeforeCommit) {
                    affectedIds = libraryRepository.dismissFromContinueWatching(id)
                }
            }
            _pendingRemovalContinueWatchingIds.update { it - id }
        }
        onUndoAvailable {
            viewModelScope.launch {
                continueWatchingMutationMutex.withLock {
                    undoRequestedBeforeCommit = true
                    if (affectedIds.isNotEmpty()) {
                        libraryRepository.undismissContinueWatchingIds(affectedIds)
                    }
                }
                dismissJob.join()
                _pendingRemovalContinueWatchingIds.update { it - id }
            }
        }
    }

    fun clearContinueWatchingWithUndo(
        onUndoAvailable: (undoAction: () -> Unit) -> Unit
    ) {
        _pendingClearContinueWatching.value = true
        var affectedIds: List<String> = emptyList()
        var undoRequestedBeforeCommit = false
        val clearJob = viewModelScope.launch {
            continueWatchingMutationMutex.withLock {
                if (!undoRequestedBeforeCommit) {
                    affectedIds = libraryRepository.clearContinueWatching(null)
                }
            }
            _pendingClearContinueWatching.value = false
        }
        onUndoAvailable {
            viewModelScope.launch {
                continueWatchingMutationMutex.withLock {
                    undoRequestedBeforeCommit = true
                    if (affectedIds.isNotEmpty()) {
                        libraryRepository.undismissContinueWatchingIds(affectedIds)
                    }
                }
                clearJob.join()
                _pendingClearContinueWatching.value = false
            }
        }
    }

    fun requestRemoveFromContinueWatchingWithUndo(
        id: String,
        reduceMotion: Boolean = false,
        onUndoAvailable: (undoAction: () -> Unit) -> Unit
    ) {
        val currentList = continueWatching.value
        val activeRemaining = currentList.count {
            it.id != id && _continueWatchingRemovalStates.value[it.id] !is ItemRemovalVisualState.Exiting
        }
        val isLastRemaining = activeRemaining == 0
        val txId = ++removalTxCounter
        val handoffDelay = if (reduceMotion) 0L else QuietRecedeMotionTokens.DialogHandoffMs

        if (isLastRemaining) {
            _isContinueWatchingClearing.value = true
            _keepContinueWatchingShelfAlive.value = true
            _isContinueWatchingShelfCollapsed.value = false
            _continueWatchingRemovalStates.update { it + (id to ItemRemovalVisualState.Exiting(txId, 0L)) }

            var affectedIds: List<String> = emptyList()
            var undoRequested = false
            lateinit var coordinatorJob: Job

            val undoAction: () -> Unit = {
                undoRequested = true
                coordinatorJob.cancel()
                val restoreTxId = ++removalTxCounter
                _isContinueWatchingClearing.value = false
                _isContinueWatchingShelfCollapsed.value = false
                _keepContinueWatchingShelfAlive.value = false
                _continueWatchingRemovalStates.update { it + (id to ItemRemovalVisualState.Restoring(restoreTxId, 0L)) }
                _pendingRemovalContinueWatchingIds.update { it - id }
                viewModelScope.launch {
                    continueWatchingMutationMutex.withLock {
                        if (affectedIds.isNotEmpty()) {
                            libraryRepository.undismissContinueWatchingIds(affectedIds)
                        }
                    }
                    delay(QuietRecedeMotionTokens.RestoreCleanupDelayMs)
                    _continueWatchingRemovalStates.update { state ->
                        state.filterValues { (it as? ItemRemovalVisualState.Restoring)?.transactionId != restoreTxId }
                    }
                }
            }

            coordinatorJob = viewModelScope.launch {
                val collapseDelay = handoffDelay + if (reduceMotion) {
                    QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong()
                } else {
                    QuietRecedeMotionTokens.ClearAllCollapseDelayMs
                }
                delay(collapseDelay)
                _isContinueWatchingShelfCollapsed.value = true

                val undoBeatOffset = if (reduceMotion) 0L else 20L
                if (undoBeatOffset > 0L) delay(undoBeatOffset)
                onUndoAvailable(undoAction)

                val settleDelay = if (reduceMotion) QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong() else 240L
                delay(settleDelay)
                _pendingRemovalContinueWatchingIds.update { it + id }
                _continueWatchingRemovalStates.update { state ->
                    state.filterValues { (it as? ItemRemovalVisualState.Exiting)?.transactionId != txId }
                }
                _isContinueWatchingClearing.value = false
                _keepContinueWatchingShelfAlive.value = false
                _isContinueWatchingShelfCollapsed.value = false

                continueWatchingMutationMutex.withLock {
                    if (!undoRequested) {
                        affectedIds = withContext(NonCancellable) {
                            libraryRepository.dismissFromContinueWatching(id)
                        }
                    }
                }
                _pendingRemovalContinueWatchingIds.update { it - id }
            }
            return
        }

        _continueWatchingRemovalStates.update { it + (id to ItemRemovalVisualState.Exiting(txId, 0L)) }
        var affectedIds: List<String> = emptyList()
        var undoRequested = false
        lateinit var exitJob: Job

        val undoAction: () -> Unit = {
            undoRequested = true
            exitJob.cancel()
            val restoreTxId = ++removalTxCounter
            _continueWatchingRemovalStates.update { it + (id to ItemRemovalVisualState.Restoring(restoreTxId, 0L)) }
            _pendingRemovalContinueWatchingIds.update { it - id }
            viewModelScope.launch {
                continueWatchingMutationMutex.withLock {
                    if (affectedIds.isNotEmpty()) {
                        libraryRepository.undismissContinueWatchingIds(affectedIds)
                    }
                }
                delay(QuietRecedeMotionTokens.RestoreCleanupDelayMs)
                _continueWatchingRemovalStates.update { state ->
                    state.filterValues { (it as? ItemRemovalVisualState.Restoring)?.transactionId != restoreTxId }
                }
            }
        }

        val commitDelay = if (reduceMotion) {
            QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong()
        } else {
            handoffDelay + QuietRecedeMotionTokens.ReflowCommitOffsetMs
        }
        exitJob = viewModelScope.launch {
            delay(commitDelay)
            _pendingRemovalContinueWatchingIds.update { it + id }
            _continueWatchingRemovalStates.update { state ->
                state.filterValues { (it as? ItemRemovalVisualState.Exiting)?.transactionId != txId }
            }
            continueWatchingMutationMutex.withLock {
                if (!undoRequested) {
                    affectedIds = withContext(NonCancellable) {
                        libraryRepository.dismissFromContinueWatching(id)
                    }
                }
            }
            _pendingRemovalContinueWatchingIds.update { it - id }
            onUndoAvailable(undoAction)
        }
    }

    fun requestClearContinueWatchingWithUndo(
        visibleIdsInOrder: List<String> = emptyList(),
        reduceMotion: Boolean = false,
        onUndoAvailable: (undoAction: () -> Unit) -> Unit
    ) {
        val currentItems = continueWatching.value
        if (currentItems.isEmpty()) return

        val txId = ++removalTxCounter
        val allIds = currentItems.map { it.id }
        val staggers = if (reduceMotion) {
            allIds.associateWith { 0L }
        } else {
            computeClearAllExitStaggers(allIds, visibleIdsInOrder)
        }
        val handoffDelay = if (reduceMotion) 0L else QuietRecedeMotionTokens.DialogHandoffMs

        _isContinueWatchingClearing.value = true
        _keepContinueWatchingShelfAlive.value = true
        _isContinueWatchingShelfCollapsed.value = false
        _continueWatchingRemovalStates.update { state ->
            state + allIds.associateWith { ItemRemovalVisualState.Exiting(txId, staggers[it] ?: 0L) }
        }

        var affectedIds: List<String> = emptyList()
        var undoRequested = false
        lateinit var coordinatorJob: Job

        val undoAction: () -> Unit = {
            undoRequested = true
            coordinatorJob.cancel()
            val restoreTxId = ++removalTxCounter
            val restoreStaggers = if (reduceMotion) {
                allIds.associateWith { 0L }
            } else {
                computeBatchExitStaggers(allIds.toSet(), visibleIdsInOrder, perItemCapMs = 16L, totalBudgetMs = 48L)
            }
            _isContinueWatchingClearing.value = false
            _isContinueWatchingShelfCollapsed.value = false
            _keepContinueWatchingShelfAlive.value = false
            _continueWatchingRemovalStates.update { state ->
                state + allIds.associateWith { ItemRemovalVisualState.Restoring(restoreTxId, restoreStaggers[it] ?: 0L) }
            }
            _pendingClearContinueWatching.value = false
            viewModelScope.launch {
                continueWatchingMutationMutex.withLock {
                    if (affectedIds.isNotEmpty()) {
                        libraryRepository.undismissContinueWatchingIds(affectedIds)
                    }
                }
                delay(QuietRecedeMotionTokens.RestoreCleanupDelayMs + 48L)
                _continueWatchingRemovalStates.update { state ->
                    state.filterValues { (it as? ItemRemovalVisualState.Restoring)?.transactionId != restoreTxId }
                }
            }
        }

        coordinatorJob = viewModelScope.launch {
            val collapseDelay = handoffDelay + if (reduceMotion) {
                QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong()
            } else {
                QuietRecedeMotionTokens.ClearAllCollapseDelayMs
            }
            delay(collapseDelay)
            _isContinueWatchingShelfCollapsed.value = true

            if (!reduceMotion) delay(70L)
            onUndoAvailable(undoAction)

            val settleDelay = if (reduceMotion) QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong() else 240L
            delay(settleDelay)
            _pendingClearContinueWatching.value = true
            _continueWatchingRemovalStates.update { state ->
                state.filterValues { (it as? ItemRemovalVisualState.Exiting)?.transactionId != txId }
            }
            _isContinueWatchingClearing.value = false
            _keepContinueWatchingShelfAlive.value = false
            _isContinueWatchingShelfCollapsed.value = false

            continueWatchingMutationMutex.withLock {
                if (!undoRequested) {
                    affectedIds = withContext(NonCancellable) {
                        libraryRepository.clearContinueWatching(null)
                    }
                }
            }
            _pendingClearContinueWatching.value = false
        }
    }

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun refreshCatalog() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                animeCatalogRows = emptyList()
                com.kuneplay.app.core.util.TmdbBridge.clearHomeCatalogCache()
                AppSessionManager.increment()
                fetchCatalog(isPullToRefresh = true)
                if (_selectedTab.value == HomeFilterTab.ANIME) {
                    loadAnimeCatalogIfNeeded()
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private var loadCatalogJob: kotlinx.coroutines.Job? = null
    private var heroLogoBackfillJob: kotlinx.coroutines.Job? = null

    fun loadCatalog() {
        heroLogoBackfillJob?.cancel()
        val prevJob = loadCatalogJob
        loadCatalogJob = viewModelScope.launch {
            prevJob?.cancelAndJoin()
            fetchCatalog(isPullToRefresh = false)
        }
    }

    private var progressiveOffset: Int = 0
    private var hasMoreRails: Boolean = true
    private val _isProgressiveLoading = MutableStateFlow(false)
    val isProgressiveLoading: StateFlow<Boolean> = _isProgressiveLoading.asStateFlow()

    fun loadMoreRails() {
        if (_isProgressiveLoading.value || !hasMoreRails) return
        viewModelScope.launch {
            _isProgressiveLoading.value = true
            try {
                val limit = 4
                val newRails = repository.getProgressiveHomeRails(progressiveOffset, limit)
                if (newRails.isNotEmpty()) {
                    progressiveOffset += limit
                    rawCatalogRows = deduplicateCatalogRows(rawCatalogRows + newRails)
                    updateSuccessState()
                } else {
                    hasMoreRails = false
                }
            } catch (e: Exception) {
                android.util.Log.w("HomeViewModel", "Failed to load progressive rails: ${e.message}")
            } finally {
                _isProgressiveLoading.value = false
            }
        }
    }

    private suspend fun fetchCatalog(isPullToRefresh: Boolean) {
        if (!isPullToRefresh && rawCatalogRows.isEmpty()) {
            _uiState.value = HomeUiState.Loading
        }
        progressiveOffset = if (com.kuneplay.app.core.util.TmdbBridge.activeRegionPresets == listOf(com.kuneplay.app.core.model.ContentRegionPreset.GLOBAL)) {
            com.kuneplay.app.core.util.TmdbBridge.INITIAL_PROGRESSIVE_RAIL_COUNT
        } else {
            0
        }
        hasMoreRails = true

        try {
            // 1. Fetch entire home catalog rows with graceful polling for startup plugin readiness
            var rows = repository.getHomeCatalog()
            var attempts = 0
            while (rows.isEmpty() && attempts < 6) {
                delay(500)
                if (!coroutineContext.isActive) return
                attempts++
                rows = repository.getHomeCatalog()
            }
            if (!coroutineContext.isActive) return

            if (rows.isEmpty()) {
                android.util.Log.w("HomeViewModel", "No content available for current provider after $attempts attempts")
                if (rawCatalogRows.isEmpty()) {
                    _uiState.value = HomeUiState.Error(
                        error = UserError.NoSources,
                        message = "No sources yet"
                    )
                }
                return
            }

                // 2. Deterministic provider + session seed ensures carousel & feed change per provider and launch
                val currentProvider = repository.activePlugin.value.name
                val providerHash = currentProvider.hashCode().toLong()
                val sessionIdx = AppSessionManager.getSessionIndex().toLong()
                val combinedSeed = (providerHash * 37L) xor (sessionIdx * 10007L)
                lastHeroSeed = combinedSeed
                val providerRandom = kotlin.random.Random(combinedSeed)

                // 3. Select hero candidates from the top regional/core rows so regional presets never get diluted by global progressive rails
                val activePresets = com.kuneplay.app.core.util.TmdbBridge.activeRegionPresets
                val activePreset = activePresets.firstOrNull() ?: com.kuneplay.app.core.model.ContentRegionPreset.GLOBAL
                val pinnedCoreCount = when {
                    activePresets.size > 1 -> (activePresets.size * 2).coerceAtLeast(4)
                    activePreset == com.kuneplay.app.core.model.ContentRegionPreset.GLOBAL -> 4
                    activePreset == com.kuneplay.app.core.model.ContentRegionPreset.SOUTH_INDIA_ALL -> 9
                    else -> 5
                }.coerceAtMost(rows.size)

                val heroSourceRows = rows.take(pinnedCoreCount).ifEmpty { rows }
                val rawCandidates = heroSourceRows
                    .filterNot { row ->
                        val t = row.title.lowercase()
                        val eb = row.eyebrow?.lowercase().orEmpty()
                        t.contains("serial") || t.contains("soap") || eb.contains("serial")
                    }
                    .ifEmpty { heroSourceRows }
                    .flatMap { it.items }
                    .filter { isHeroEligible(it) }
                    .distinctBy { it.id }

                val candidates = rawCandidates.map { item ->
                    if (!item.logoUrl.isNullOrBlank()) {
                        item
                    } else {
                        val isTv = item.type == MediaType.TV_SERIES || item.type == MediaType.ANIME
                        val cachedLogo = com.kuneplay.app.core.util.TmdbBridge.getCachedLogo(item.id, isTv)
                            ?: CatalogMetadataMediator.getCachedLogoUrl(item.id)
                        if (!cachedLogo.isNullOrBlank()) item.copy(logoUrl = cachedLogo) else item
                    }
                }

                val skipVaultHeroCalls = com.kuneplay.app.core.util.TmdbBridge.isStaticCatalogReady() ||
                    com.kuneplay.app.core.util.TmdbBridge.isQuotaLimited()

                val candidatesWithLogos = candidates.filter { !it.logoUrl.isNullOrBlank() }.shuffled(providerRandom)
                val otherCandidates = candidates.filter { it.logoUrl.isNullOrBlank() }.shuffled(providerRandom)
                val heroCandidatesToResolve = if (candidatesWithLogos.size >= 4) {
                    candidatesWithLogos.take(6)
                } else {
                    (candidatesWithLogos + otherCandidates).take(6)
                }

                // 4. Concurrently resolve logos for hero candidates
                val resolvedHeroes = coroutineScope {
                    heroCandidatesToResolve.map { item ->
                        async(Dispatchers.IO) {
                            if (!item.logoUrl.isNullOrBlank() || skipVaultHeroCalls) {
                                item
                            } else {
                                try {
                                    withTimeoutOrNull(4500L) {
                                        repository.resolveHeroItem(item)
                                    } ?: item
                                } catch (_: Throwable) {
                                    item
                                }
                            }
                        }
                    }.awaitAll()
                }

                // Enforce global >100 episode & soap eligibility across ALL regions
                val heroCandidatesPool = resolvedHeroes.filter { isHeroEligible(it) }
                val heroWithLogos = heroCandidatesPool.filter { !it.logoUrl.isNullOrBlank() }
                val heroItems = if (heroWithLogos.size >= 4) {
                    heroWithLogos.take(6)
                } else {
                    (heroWithLogos + heroCandidatesPool.filter { it.logoUrl.isNullOrBlank() }).take(6)
                }

                val resolvedLogosById = heroItems
                    .mapNotNull { h -> h.logoUrl?.takeIf { it.isNotBlank() }?.let { h.id to it } }
                    .toMap()
                resolvedHeroLogoCache.putAll(resolvedLogosById)

                // 5. Keep regional/core rows pinned at the top; permute secondary discovery rows and rotate item offsets
                val processedRows = if (rows.size > pinnedCoreCount) {
                    val pinnedRows = rows.take(pinnedCoreCount)
                    val otherRows = rows.drop(pinnedCoreCount).shuffled(providerRandom)
                    pinnedRows + otherRows.map { row ->
                        if (row.items.size > 4) {
                            val offset = providerRandom.nextInt(row.items.size)
                            row.copy(items = row.items.drop(offset) + row.items.take(offset))
                        } else {
                            row
                        }
                    }
                } else {
                    rows
                }

                val enrichedRows = processedRows.map { row ->
                    val hydratedItems = row.items.map { item ->
                        if (!item.logoUrl.isNullOrBlank()) {
                            item
                        } else {
                            val isTv = item.type == MediaType.TV_SERIES || item.type == MediaType.ANIME
                            val cachedLogo = resolvedLogosById[item.id]
                                ?: com.kuneplay.app.core.util.TmdbBridge.getCachedLogo(item.id, isTv)
                                ?: CatalogMetadataMediator.getCachedLogoUrl(item.id)
                            if (!cachedLogo.isNullOrBlank()) item.copy(logoUrl = cachedLogo) else item
                        }
                    }
                    val rowWithLogos = row.copy(items = hydratedItems)
                    val t = rowWithLogos.title.lowercase()
                    when {
                        t.contains("trend") -> rowWithLogos.copy(
                            subtitle = rowWithLogos.subtitle ?: "Based on recent views",
                            eyebrow = rowWithLogos.eyebrow ?: "Right now"
                        )
                        t.contains("popular") -> rowWithLogos.copy(
                            subtitle = rowWithLogos.subtitle ?: "Most watched this week",
                            eyebrow = rowWithLogos.eyebrow ?: "Featured"
                        )
                        else -> rowWithLogos
                    }
                }

                val distinctRowHeaders = deduplicateCatalogRows(enrichedRows)
                rawCatalogRows = distinctRowHeaders
                rawHeroItems = heroItems

                // Compute bulletproof self-pruning tabs (with first-class Anime tab always accessible)
                computedTabs = computeHomeTabs(distinctRowHeaders)

                if (_selectedTab.value !in computedTabs) {
                    _selectedTab.value = HomeFilterTab.ALL
                }

                val rowsMap = computedTabs.associateWith { tab -> filterRowsForTab(tab, distinctRowHeaders) }
                val heroMap = buildHeroMap(computedTabs, rowsMap, heroItems)
                rawHeroItemsByTab = heroMap
                val currentTab = _selectedTab.value
                val filtered = rowsMap[currentTab] ?: filterRowsForTab(currentTab, distinctRowHeaders)
                val activeHeroes = heroMap[currentTab]?.takeIf { it.isNotEmpty() } ?: heroItems

                if (!coroutineContext.isActive) return
                // 6. Emit Success IMMEDIATELY so the home feed appears instantaneously
                _uiState.value = HomeUiState.Success(
                    heroItems = activeHeroes,
                    catalogRows = distinctRowHeaders,
                    availableTabs = computedTabs,
                    filteredRows = filtered,
                    rowsByTab = rowsMap,
                    heroItemsByTab = heroMap
                )

                // Preload anime catalog quietly in background so swiping to Anime renders Hero + rows immediately
                if (animeCatalogRows.isEmpty()) {
                    loadAnimeCatalogIfNeeded()
                }

                // Non-blocking backfill for any hero slide whose logo timed out during initial paint
                val missingHeroLogos = heroItems.filter { it.logoUrl.isNullOrBlank() }
                if (missingHeroLogos.isNotEmpty() && !skipVaultHeroCalls && !com.kuneplay.app.core.util.TmdbBridge.isQuotaLimited()) {
                    heroLogoBackfillJob?.cancel()
                    heroLogoBackfillJob = viewModelScope.launch(Dispatchers.IO) {
                        val backfilled = coroutineScope {
                            missingHeroLogos.map { item ->
                                async {
                                    val resolved = try {
                                        withTimeoutOrNull(4500L) {
                                            repository.resolveLogo(item, item.provider)
                                        }
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    if (!resolved.isNullOrBlank()) item.id to resolved else null
                                }
                            }.awaitAll().filterNotNull().toMap()
                        }
                        if (backfilled.isNotEmpty() && isActive) {
                            resolvedHeroLogoCache.putAll(backfilled)
                            rawHeroItems = rawHeroItems.map { hero ->
                                val logo = backfilled[hero.id]
                                if (!logo.isNullOrBlank() && hero.logoUrl.isNullOrBlank()) hero.copy(logoUrl = logo) else hero
                            }
                            rawCatalogRows = rawCatalogRows.map { row ->
                                row.copy(items = row.items.map { item ->
                                    val logo = backfilled[item.id]
                                    if (!logo.isNullOrBlank() && item.logoUrl.isNullOrBlank()) item.copy(logoUrl = logo) else item
                                })
                            }
                            updateSuccessState()
                        }
                    }
                }

                // 7. Preload above-the-fold hero & first two rows gently without flooding Coil's network queue
                viewModelScope.launch(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val imageLoader = app.imageLoader

                    val heroBackdropUrls = heroItems.take(2).mapNotNull { it.backdropUrl }
                    val heroLogoUrls = heroItems.take(4).mapNotNull { it.logoUrl }.distinct()
                    val visiblePosterUrls = rows.take(2).flatMap { it.items.take(6) }
                        .mapNotNull { it.posterUrl }

                    for (logoUrl in heroLogoUrls) {
                        try {
                            val req = ImageRequest.Builder(app)
                                .data(logoUrl)
                                .size(600, 260)
                                .transformations(TrimTransparentTransformation())
                                .build()
                            imageLoader.enqueue(req)
                        } catch (_: Exception) {}
                    }

                    for (url in heroBackdropUrls.distinct()) {
                        try {
                            val req = ImageRequest.Builder(app)
                                .data(url)
                                .size(1080, 608)
                                .build()
                            imageLoader.enqueue(req)
                        } catch (_: Exception) {}
                    }
                    for (url in visiblePosterUrls.distinct()) {
                        try {
                            val req = ImageRequest.Builder(app)
                                .data(url)
                                .size(342, 513)
                                .build()
                            imageLoader.enqueue(req)
                        } catch (_: Exception) {}
                    }
                }

            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) {
                    throw e
                }
                if (!coroutineContext.isActive) return
                android.util.Log.w("HomeViewModel", "Failed to load catalog", e)
                if (rawCatalogRows.isEmpty()) {
                    _uiState.value = HomeUiState.Error(
                        error = e.toUserError(),
                        message = ""
                    )
                }
            }
    }
}

internal fun classifyCatalogItem(item: MediaItem, rowTitle: String): HomeFilterTab {
    val rLower = rowTitle.lowercase()
    val tLower = item.title.lowercase()

    if (item.type == com.kuneplay.app.core.model.MediaType.ANIME ||
        rLower.contains("anime") ||
        (tLower.contains("season") && rLower.contains("anime"))
    ) {
        return HomeFilterTab.ANIME
    }
    if (item.type == com.kuneplay.app.core.model.MediaType.TV_SERIES ||
        rLower.contains("series") || rLower.contains("show") || rLower.contains("season") ||
        tLower.contains("season") || tLower.contains("episode") || tLower.contains("s0") || tLower.contains("s1")
    ) {
        return HomeFilterTab.TV_SHOWS
    }
    return HomeFilterTab.MOVIES
}

internal const val MAX_HERO_EPISODE_COUNT = 100

internal fun isHeroEligible(
    item: MediaItem,
    isSoapCheck: (MediaItem) -> Boolean = { com.kuneplay.app.core.util.TmdbBridge.isIndianTvSerial(it) }
): Boolean {
    if (item.backdropUrl.isNullOrBlank() && item.posterUrl.isNullOrBlank()) return false
    if ((item.episodeCount ?: 0) > MAX_HERO_EPISODE_COUNT) return false
    if (item.genres.any { it.equals("Soap", ignoreCase = true) }) return false
    if (item.type == MediaType.TV_SERIES && isSoapCheck(item)) return false
    return true
}

internal fun buildHeroItemsForTab(
    tab: HomeFilterTab,
    tabRows: List<CatalogRow>,
    topTenFallback: List<MediaItem>,
    seed: Long,
    isSoapCheck: (MediaItem) -> Boolean = { com.kuneplay.app.core.util.TmdbBridge.isIndianTvSerial(it) }
): List<MediaItem> {
    val cleanRows = tabRows.filterNot { row ->
        val t = row.title.lowercase()
        val eb = row.eyebrow?.lowercase().orEmpty()
        t.contains("serial") || t.contains("soap") || eb.contains("serial")
    }

    val rawPool = when (tab) {
        HomeFilterTab.MOVIES -> (cleanRows.flatMap { it.items } + topTenFallback)
            .filter { it.type == MediaType.MOVIE }
        HomeFilterTab.TV_SHOWS -> (cleanRows.flatMap { it.items } + topTenFallback)
            .filter { it.type == MediaType.TV_SERIES }
        HomeFilterTab.ANIME -> {
            val combined = cleanRows.flatMap { row ->
                row.items.filter { it.type == MediaType.ANIME || classifyCatalogItem(it, row.title) == HomeFilterTab.ANIME }
            } + topTenFallback
            val animeTyped = combined.filter { it.type == MediaType.ANIME }
            if (animeTyped.isNotEmpty()) animeTyped else combined
        }
        HomeFilterTab.TRENDING -> {
            val trendingRows = cleanRows.filter { row ->
                val t = row.title.lowercase()
                val eb = row.eyebrow?.lowercase().orEmpty()
                t.contains("trend") || t.contains("popular") || t.contains("spotlight") ||
                    eb == "trending" || eb == "spotlight"
            }
            (trendingRows.ifEmpty { cleanRows }.flatMap { it.items } + topTenFallback)
        }
        HomeFilterTab.ALL -> cleanRows.flatMap { it.items } + topTenFallback
    }

    val eligible = rawPool
        .distinctBy { it.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").lowercase(java.util.Locale.US) }
        .filter { isHeroEligible(it, isSoapCheck) }
        .map { item ->
            if (!item.logoUrl.isNullOrBlank()) {
                item
            } else {
                val isTv = item.type == MediaType.TV_SERIES || item.type == MediaType.ANIME
                val cachedLogo = com.kuneplay.app.core.util.TmdbBridge.getCachedLogo(item.id, isTv)
                    ?: CatalogMetadataMediator.getCachedLogoUrl(item.id)
                if (!cachedLogo.isNullOrBlank()) item.copy(logoUrl = cachedLogo) else item
            }
        }

    val tabRandom = kotlin.random.Random(seed xor (tab.ordinal.toLong() * 7919L))
    val withLogos = eligible.filter { !it.logoUrl.isNullOrBlank() }.shuffled(tabRandom)
    val withoutLogos = eligible.filter { it.logoUrl.isNullOrBlank() }.shuffled(tabRandom)
    return if (withLogos.size >= 4) {
        withLogos.take(6)
    } else {
        (withLogos + withoutLogos).take(6)
    }
}

internal fun computeHomeTabs(rows: List<CatalogRow>): List<HomeFilterTab> {
    val hasMovies = rows.any { row -> row.items.any { classifyCatalogItem(it, row.title) == HomeFilterTab.MOVIES } }
    val hasTv = rows.any { row -> row.items.any { classifyCatalogItem(it, row.title) == HomeFilterTab.TV_SHOWS } }
    val hasTrending = rows.any {
        val t = it.title.lowercase()
        val eb = it.eyebrow?.lowercase().orEmpty()
        t.contains("trend") || t.contains("popular") || t.contains("featured") || t.contains("top") ||
            eb == "trending" || eb == "spotlight"
    }

    val tabs = mutableListOf<HomeFilterTab>()
    if (hasTrending) tabs.add(HomeFilterTab.TRENDING)
    tabs.add(HomeFilterTab.ANIME)
    tabs.add(HomeFilterTab.ALL)
    if (hasMovies) tabs.add(HomeFilterTab.MOVIES)
    if (hasTv) tabs.add(HomeFilterTab.TV_SHOWS)
    return tabs
}
