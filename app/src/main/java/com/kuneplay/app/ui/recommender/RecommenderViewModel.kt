package com.kuneplay.app.ui.recommender

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil3.imageLoader
import coil3.request.ImageRequest
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.data.recommender.CuratedPick
import com.kuneplay.app.data.recommender.EraFilter
import com.kuneplay.app.data.recommender.GeminiModelOption
import com.kuneplay.app.data.recommender.GeminiVaultSnapshot
import com.kuneplay.app.data.recommender.KeyVerificationResult
import com.kuneplay.app.data.recommender.MediaFormatFilter
import com.kuneplay.app.data.recommender.RecommenderLaunchIntent
import com.kuneplay.app.data.recommender.RecommenderMoodState
import com.kuneplay.app.data.recommender.RecommenderRepository
import com.kuneplay.app.data.recommender.RecommenderSeason
import com.kuneplay.app.data.recommender.RecommenderStage
import com.kuneplay.app.data.recommender.RefinementShift
import com.kuneplay.app.data.recommender.RuntimeFilter
import com.kuneplay.app.data.recommender.SeedMediaItem
import com.kuneplay.app.data.recommender.UserTasteProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State coordinator for the mood-based movie & series recommender.
 * Keeps transitions seamless (zero blank loading screens) and prefetches poster art
 * so cards appear crisp immediately.
 */
class RecommenderViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = RecommenderRepository(application)

    val vaultState: StateFlow<GeminiVaultSnapshot> = repository.vaultState

    val tasteProfile: StateFlow<UserTasteProfile> = repository.tasteProfileFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserTasteProfile()
    )

    val bookmarkedIds: StateFlow<Set<String>> = repository.bookmarkedIdsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    private val _moodState = MutableStateFlow(RecommenderMoodState())
    val moodState: StateFlow<RecommenderMoodState> = _moodState.asStateFlow()

    private val _stage = MutableStateFlow(RecommenderStage.COMPOSER)
    val stage: StateFlow<RecommenderStage> = _stage.asStateFlow()

    private val _isFetching = MutableStateFlow(false)
    val isFetching: StateFlow<Boolean> = _isFetching.asStateFlow()

    private val _curatedPicks = MutableStateFlow<List<CuratedPick>>(emptyList())
    val curatedPicks: StateFlow<List<CuratedPick>> = _curatedPicks.asStateFlow()

    private val _waveVersion = MutableStateFlow(0)
    val waveVersion: StateFlow<Int> = _waveVersion.asStateFlow()

    private val _canGoToPreviousWave = MutableStateFlow(false)
    val canGoToPreviousWave: StateFlow<Boolean> = _canGoToPreviousWave.asStateFlow()

    private val _transientError = MutableStateFlow<String?>(null)
    val transientError: StateFlow<String?> = _transientError.asStateFlow()

    // Tracks which wave already finished blooming so returning from movie Details never replays loading animation!
    var lastAnimatedWaveVersion: Int = 0
        private set

    private val waveHistory = ArrayDeque<List<CuratedPick>>()
    private var lastDismissedRecord: Pair<CuratedPick, Int>? = null
    private var lastRefinementShift: RefinementShift? = null

    private val _activeModelUsed = MutableStateFlow<GeminiModelOption?>(null)
    val activeModelUsed: StateFlow<GeminiModelOption?> = _activeModelUsed.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _errorNeedsKeySetup = MutableStateFlow(false)
    val errorNeedsKeySetup: StateFlow<Boolean> = _errorNeedsKeySetup.asStateFlow()

    private val _activeCardIndex = MutableStateFlow(0)
    val activeCardIndex: StateFlow<Int> = _activeCardIndex.asStateFlow()

    private val _seedQuery = MutableStateFlow("")
    val seedQuery: StateFlow<String> = _seedQuery.asStateFlow()

    private val _seedResults = MutableStateFlow<List<SeedMediaItem>>(emptyList())
    val seedResults: StateFlow<List<SeedMediaItem>> = _seedResults.asStateFlow()

    private val _isSearchingSeeds = MutableStateFlow(false)
    val isSearchingSeeds: StateFlow<Boolean> = _isSearchingSeeds.asStateFlow()

    private val _isVerifyingKey = MutableStateFlow(false)
    val isVerifyingKey: StateFlow<Boolean> = _isVerifyingKey.asStateFlow()

    private val _keyError = MutableStateFlow<String?>(null)
    val keyError: StateFlow<String?> = _keyError.asStateFlow()

    private val _keyStatusBanner = MutableStateFlow<String?>(null)
    val keyStatusBanner: StateFlow<String?> = _keyStatusBanner.asStateFlow()

    private val _isRefreshingModels = MutableStateFlow(false)
    val isRefreshingModels: StateFlow<Boolean> = _isRefreshingModels.asStateFlow()

    private val shownTitlesHistory = LinkedHashSet<String>()
    private var curateJob: Job? = null
    private var seedSearchJob: Job? = null

    fun updateMoodField(warmth: Float, pace: Float) {
        _moodState.update {
            it.copy(
                warmth = warmth.coerceIn(0f, 1f),
                pace = pace.coerceIn(0f, 1f),
                moodFieldTouched = true
            )
        }
    }

    fun updateMindBend(value: Float) {
        _moodState.update { it.copy(mindBend = value.coerceIn(0f, 1f)) }
    }

    fun updateDiscoveryDepth(value: Float) {
        _moodState.update { it.copy(discoveryDepth = value.coerceIn(0f, 1f)) }
    }

    fun setFormat(filter: MediaFormatFilter) {
        _moodState.update { it.copy(format = filter) }
    }

    fun setEra(filter: EraFilter) {
        _moodState.update { it.copy(era = filter) }
    }

    fun setRuntime(filter: RuntimeFilter) {
        _moodState.update { it.copy(runtime = filter) }
    }

    fun setWhisperPrompt(text: String) {
        _moodState.update { it.copy(whisperPrompt = text.take(160)) }
    }

    fun setBlendWatchHistory(enabled: Boolean) {
        _moodState.update { it.copy(blendWatchHistory = enabled) }
    }

    fun setExcludeAlreadyWatched(enabled: Boolean) {
        _moodState.update { it.copy(excludeAlreadyWatched = enabled) }
    }

    fun resetFilters() {
        _moodState.update {
            it.copy(
                format = MediaFormatFilter.ALL,
                era = EraFilter.ANY,
                runtime = RuntimeFilter.ANY,
                mindBend = 0.35f,
                discoveryDepth = 0.45f
            )
        }
    }

    fun addSeed(seed: SeedMediaItem) {
        _moodState.update { state ->
            val cleanTitle = seed.title.trim().lowercase()
            if (state.seeds.any { it.id == seed.id || it.title.trim().lowercase() == cleanTitle }) {
                return@update state
            }
            state.copy(seeds = (state.seeds + seed).takeLast(3))
        }
    }

    fun removeSeed(seedId: String) {
        _moodState.update { state ->
            state.copy(seeds = state.seeds.filterNot { it.id == seedId })
        }
    }

    fun onSeedQueryChange(query: String) {
        _seedQuery.value = query
        seedSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _seedResults.value = emptyList()
            _isSearchingSeeds.value = false
            return
        }
        _isSearchingSeeds.value = true
        seedSearchJob = viewModelScope.launch {
            delay(240L)
            val found = repository.searchSeedCandidates(trimmed)
            _seedResults.value = found
            _isSearchingSeeds.value = false
        }
    }

    fun clearSeedSearch() {
        seedSearchJob?.cancel()
        _seedQuery.value = ""
        _seedResults.value = emptyList()
        _isSearchingSeeds.value = false
    }

    fun setActiveCardIndex(index: Int) {
        _activeCardIndex.value = index.coerceAtLeast(0)
    }

    fun returnToComposer() {
        curateJob?.cancel()
        _isFetching.value = false
        _stage.value = RecommenderStage.COMPOSER
        _errorMessage.value = null
    }

    fun cancelLoading() {
        curateJob?.cancel()
        _isFetching.value = false
        if (_stage.value == RecommenderStage.ERROR) {
            _stage.value = RecommenderStage.COMPOSER
        }
    }

    fun findRecommendations(refinementShift: RefinementShift? = null) {
        lastRefinementShift = refinementShift
        if (refinementShift != null) {
            applyRefinementNudgeToMood(refinementShift)
        }
        curateJob?.cancel()
        _errorMessage.value = null
        _transientError.value = null
        _errorNeedsKeySetup.value = false
        _isFetching.value = true

        // Stay cleanly on COMPOSER or RESULTS (zero jarring blank loading screen!)
        if (_stage.value == RecommenderStage.ERROR) {
            _stage.value = if (_curatedPicks.value.isNotEmpty()) RecommenderStage.RESULTS else RecommenderStage.COMPOSER
        }

        curateJob = viewModelScope.launch {
            val outcome = repository.curateRecommendations(
                mood = _moodState.value,
                tasteProfile = tasteProfile.value,
                previouslyShownTitles = shownTitlesHistory.toSet(),
                refinementShift = refinementShift
            )

            when (outcome) {
                is RecommenderRepository.CurateOutcome.Success -> {
                    // Warm all 6 hanging branch poster bitmaps into Coil's cache before staggered unfurl
                    outcome.picks.take(6).forEach { pick ->
                        val url = pick.mediaItem.posterUrl ?: pick.mediaItem.backdropUrl
                        if (!url.isNullOrBlank()) {
                            appContext.imageLoader.enqueue(
                                ImageRequest.Builder(appContext)
                                    .data(url)
                                    .size(342, 513)
                                    .build()
                            )
                        }
                    }

                    // Preserve previous wave in history stack (up to 6 waves) so user can step back!
                    val previousPicks = _curatedPicks.value
                    if (previousPicks.isNotEmpty()) {
                        waveHistory.addLast(previousPicks)
                        while (waveHistory.size > 6) waveHistory.removeFirst()
                        _canGoToPreviousWave.value = waveHistory.isNotEmpty()
                    }

                    outcome.picks.forEach { shownTitlesHistory.add(it.mediaItem.title) }
                    if (shownTitlesHistory.size > 60) {
                        val trimmed = shownTitlesHistory.toList().takeLast(50)
                        shownTitlesHistory.clear()
                        shownTitlesHistory.addAll(trimmed)
                    }
                    _activeModelUsed.value = outcome.usedModel
                    _curatedPicks.value = outcome.picks
                    _waveVersion.value += 1
                    _activeCardIndex.value = 0
                    _isFetching.value = false
                    _stage.value = RecommenderStage.RESULTS
                }
                is RecommenderRepository.CurateOutcome.Failure -> {
                    _isFetching.value = false
                    if (_curatedPicks.value.isNotEmpty() && !outcome.isAuthError) {
                        // Non-destructive failure: preserve existing 6 hanging movies and surface calm retry toast!
                        _transientError.value = outcome.message
                        _stage.value = RecommenderStage.RESULTS
                    } else {
                        _errorMessage.value = outcome.message
                        _errorNeedsKeySetup.value = outcome.isAuthError || outcome.isRateLimited
                        _stage.value = RecommenderStage.ERROR
                    }
                }
            }
        }
    }

    fun retryLastRequest() {
        findRecommendations(refinementShift = lastRefinementShift)
    }

    fun consumePendingLaunchIfAny() {
        val pending = RecommenderLaunchIntent.consumePending() ?: return
        if (pending.seed != null) {
            _moodState.update { state ->
                state.copy(seeds = listOf(pending.seed))
            }
        }
        val prompt = pending.whisperPrompt?.trim().orEmpty()
        if (prompt.isNotEmpty()) {
            setWhisperPrompt(prompt)
        }
        if (!vaultState.value.hasKey) {
            _stage.value = RecommenderStage.COMPOSER
        } else if (pending.autoCurate) {
            findRecommendations()
        }
    }

    fun consumeTransientError() {
        _transientError.value = null
    }

    fun markWaveAnimated(version: Int) {
        if (version > lastAnimatedWaveVersion) {
            lastAnimatedWaveVersion = version
        }
    }

    fun goToPreviousWave(): Boolean {
        if (waveHistory.isEmpty() || _isFetching.value) return false
        val prev = waveHistory.removeLast()
        _canGoToPreviousWave.value = waveHistory.isNotEmpty()
        _curatedPicks.value = prev
        _waveVersion.value += 1
        _activeCardIndex.value = 0
        _stage.value = RecommenderStage.RESULTS
        return true
    }

    fun findMoreLikePick(pick: CuratedPick) {
        val item = pick.mediaItem
        val newSeed = SeedMediaItem(
            id = item.id,
            title = item.title,
            year = item.year,
            type = item.type,
            posterUrl = item.posterUrl,
            backdropUrl = item.backdropUrl,
            rating = item.rating
        )
        // Focus cleanly on THIS chosen movie (don't silently drag unrelated earlier seeds along!)
        _moodState.update { state ->
            state.copy(
                seeds = listOf(newSeed),
                moodFieldTouched = false
            )
        }
        findRecommendations(refinementShift = RefinementShift.FRESH_WAVE)
    }

    fun dismissPick(pick: CuratedPick) {
        val current = _curatedPicks.value
        val originalIndex = current.indexOfFirst { it.uid == pick.uid }.coerceAtLeast(0)
        lastDismissedRecord = pick to originalIndex
        viewModelScope.launch {
            repository.dismissRecommendation(pick.mediaItem.title)
        }
        val remaining = current.filterNot { it.uid == pick.uid }
        _curatedPicks.value = remaining
        if (remaining.isEmpty()) {
            _stage.value = RecommenderStage.COMPOSER
        } else {
            _activeCardIndex.value = _activeCardIndex.value.coerceIn(0, remaining.lastIndex)
        }
    }

    fun undoLastDismiss() {
        val (pick, originalIndex) = lastDismissedRecord ?: return
        lastDismissedRecord = null
        viewModelScope.launch {
            repository.restoreDismissedRecommendation(pick.mediaItem.title)
        }
        val current = _curatedPicks.value.toMutableList()
        if (current.none { it.uid == pick.uid }) {
            val insertAt = originalIndex.coerceIn(0, current.size)
            current.add(insertAt, pick)
            _curatedPicks.value = current
            _activeCardIndex.value = insertAt
            _stage.value = RecommenderStage.RESULTS
        }
    }

    fun toggleBookmark(item: MediaItem, onResult: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val added = repository.toggleWatchlist(item)
            onResult?.invoke(added)
        }
    }

    fun verifyAndSaveKey(rawKey: String, onSuccess: () -> Unit = {}) {
        if (_isVerifyingKey.value) return
        _isVerifyingKey.value = true
        _keyError.value = null
        _keyStatusBanner.value = null

        viewModelScope.launch {
            when (val res = repository.verifyAndSaveKey(rawKey)) {
                is KeyVerificationResult.Success -> {
                    _isVerifyingKey.value = false
                    _keyError.value = null
                    val hiddenNote = if (res.filteredOutPaidCount > 0) " · paid-only hidden" else ""
                    _keyStatusBanner.value = "Connected · ${res.models.size} working model${if (res.models.size == 1) "" else "s"}$hiddenNote"
                    onSuccess()
                }
                is KeyVerificationResult.Failure -> {
                    _isVerifyingKey.value = false
                    _keyError.value = res.message
                }
            }
        }
    }

    fun refreshModels() {
        if (_isRefreshingModels.value) return
        _isRefreshingModels.value = true
        _keyError.value = null
        viewModelScope.launch {
            val res = repository.refreshAvailableModels()
            _isRefreshingModels.value = false
            res.onSuccess { models ->
                _keyStatusBanner.value = "Updated · ${models.size} working model${if (models.size == 1) "" else "s"} verified"
            }.onFailure { err ->
                _keyError.value = err.message ?: "Couldn't refresh models right now."
            }
        }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch { repository.setPreferredModel(modelId) }
    }

    fun setSeason(season: RecommenderSeason) {
        viewModelScope.launch { repository.setSeason(season) }
    }

    fun clearSavedKey() {
        viewModelScope.launch {
            repository.clearSavedKey()
            _keyError.value = null
            _keyStatusBanner.value = null
        }
    }

    fun clearKeyFeedback() {
        _keyError.value = null
        _keyStatusBanner.value = null
    }

    private fun applyRefinementNudgeToMood(shift: RefinementShift) {
        _moodState.update { s ->
            when (shift) {
                RefinementShift.DARKER -> s.copy(warmth = (s.warmth - 0.25f).coerceIn(0f, 1f), moodFieldTouched = true)
                RefinementShift.WARMER -> s.copy(warmth = (s.warmth + 0.25f).coerceIn(0f, 1f), moodFieldTouched = true)
                RefinementShift.DEEPER_CUTS -> s.copy(discoveryDepth = (s.discoveryDepth + 0.28f).coerceIn(0f, 1f))
                RefinementShift.FRESH_WAVE -> s
            }
        }
    }
}
