package com.kuneplay.app.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.ui.components.AnchoredInWindowGlassPopup
import com.kuneplay.app.ui.components.OfflineBanner
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.data.recommender.PendingRecommenderLaunch
import com.kuneplay.app.data.recommender.RecommenderLaunchIntent
import com.kuneplay.app.ui.longpress.LocalLongPressHazeState
import com.kuneplay.app.ui.navigation.LocalTabReselection
import com.kuneplay.app.ui.navigation.NavTab
import com.kuneplay.app.ui.navigation.ObserveScrollForNavbar
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalNavigationLayout
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.gpuStaggeredEntrance
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import com.kuneplay.app.ui.util.UserError
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ALL_TYPE_OPTIONS = listOf("All types", "Movies", "Series", "Anime", "Live TV")
private val GENRE_OPTIONS = listOf(
    "All genres", "Action", "Comedy", "Drama", "Sci-Fi", "Animation",
    "Thriller", "Horror", "Fantasy", "Romance", "Crime", "Mystery",
    "Adventure", "Documentaries"
)
private val YEAR_OPTIONS = listOf(
    "Any year", "2026", "2025", "2024", "2023", "2022", "2021", "2020",
    "2010s", "2000s", "1990s", "Classic"
)

@Composable
fun SearchScreen(
    onMediaClick: (MediaItem) -> Unit,
    onPlayMedia: ((MediaItem) -> Unit)? = null,
    onNavigateToPluginManager: (() -> Unit)? = null,
    onOpenRecommender: (() -> Unit)? = null,
    initialQuery: String? = null,
    onInitialQueryConsumed: () -> Unit = {},
    viewModel: SearchViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    LaunchedEffect(initialQuery) {
        val pending = initialQuery?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        viewModel.submitImmediateSearch(pending)
        onInitialQueryConsumed()
    }
    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.currentQuery.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val isResultsActive by viewModel.isResultsActive.collectAsState()
    val selectedType by viewModel.selectedTypeFilter.collectAsState()
    val selectedGenre by viewModel.selectedGenreFilter.collectAsState()
    val selectedYear by viewModel.selectedYearFilter.collectAsState()
    val selectedSort by viewModel.selectedSort.collectAsState()
    val cachedTrending by viewModel.cachedTrendingItems.collectAsState()
    val localMatches by viewModel.localMatches.collectAsState()
    val submittedQuery by viewModel.submittedQuery.collectAsState()
    val isRefining by viewModel.isRefining.collectAsState()
    val canExpandSearch by viewModel.canExpandSearch.collectAsState()
    val correctedQuery by viewModel.correctedQuery.collectAsState()

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val windowDimensions = rememberWindowDimensions()
    val navLayout = LocalNavigationLayout.current
    val isWideScreen = windowDimensions.isWideViewport
    val listBottomClearance = navLayout.recommendedBottomContentPadding

    val searchHazeState = rememberHazeState()
    val scope = rememberCoroutineScope()
    val revealedKeys = remember { mutableSetOf<Any>() }

    // Dropdown popover state (only one open at a time)
    var openDropdown by remember { mutableStateOf<String?>(null) } // "type", "genre", "year", "sort", null

    // Search input focus state for border highlight
    var isSearchFocused by remember { mutableStateOf(false) }

    val activeSearchQuery = if (isResultsActive) submittedQuery.ifBlank { query } else query
    val hasZeroSearchResults = isResultsActive && (
        uiState is SearchUiState.Empty ||
            (uiState as? SearchUiState.Results)?.items?.isEmpty() == true
    )
    val jumpToAiRecommender: () -> Unit = remember(onOpenRecommender, keyboardController, focusManager, activeSearchQuery) {
        {
            keyboardController?.hide()
            focusManager.clearFocus()
            val trimmed = activeSearchQuery.trim()
            if (trimmed.isNotEmpty()) {
                RecommenderLaunchIntent.setPending(
                    PendingRecommenderLaunch(
                        whisperPrompt = trimmed,
                        autoCurate = true,
                    )
                )
            }
            onOpenRecommender?.invoke()
        }
    }

    val searchFocusRequester = remember { FocusRequester() }
    val searchBarFocusScale by animateFloatAsState(
        targetValue = if (isSearchFocused && !reduceMotion) 1.005f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "searchFocusScale"
    )

    // Text field state with cursor selection control
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = query, selection = TextRange(query.length)))
    }

    LaunchedEffect(query) {
        if (textFieldValue.text != query) {
            textFieldValue = TextFieldValue(text = query, selection = TextRange(query.length))
        }
    }

    // First entrance animation state using physics springs
    var hasPlayedEntrance by rememberSaveable { mutableStateOf(false) }
    val shouldAnimateEntrance = remember { !reduceMotion && !hasPlayedEntrance }

    val headlineAnim1 = remember { Animatable(if (shouldAnimateEntrance) 0f else 1f) }
    val headlineAnim2 = remember { Animatable(if (shouldAnimateEntrance) 0f else 1f) }
    val searchBarAnim = remember { Animatable(if (shouldAnimateEntrance) 0f else 1f) }
    val contentAnim = remember { Animatable(if (shouldAnimateEntrance) 0f else 1f) }

    var isClearingRecents by remember { mutableStateOf(false) }
    var removingRecentQuery by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (shouldAnimateEntrance) {
            launch {
                headlineAnim1.animateTo(1f, animationSpec = EuthopiarMotionTokens.SpringSheet)
            }
            launch {
                delay(30)
                headlineAnim2.animateTo(1f, animationSpec = EuthopiarMotionTokens.SpringSheet)
            }
            launch {
                delay(60)
                searchBarAnim.animateTo(1f, animationSpec = EuthopiarMotionTokens.SpringSheet)
            }
            launch {
                delay(90)
                contentAnim.animateTo(1f, animationSpec = EuthopiarMotionTokens.SpringSheet)
            }
            hasPlayedEntrance = true
        } else {
            headlineAnim1.snapTo(1f)
            headlineAnim2.snapTo(1f)
            searchBarAnim.snapTo(1f)
            contentAnim.snapTo(1f)
        }
    }

    // Toast state for undoing cleared recents
    var toastVisible by remember { mutableStateOf(false) }
    var previousRecentSearches by remember { mutableStateOf<List<String>>(emptyList()) }

    // Dismiss toast on typing
    LaunchedEffect(query) {
        if (query.isNotBlank() && toastVisible) {
            toastVisible = false
        }
    }

    // Back handling: Intercept back gesture on Results screen to glide back to Search screen
    BackHandler(enabled = isResultsActive) {
        viewModel.backToSearch()
    }

    val searchListState = rememberLazyListState()
    val resultsListState = rememberLazyListState()
    val navbarVisible = com.kuneplay.app.ui.navigation.LocalNavbarVisible.current

    LaunchedEffect(Unit) {
        navbarVisible.value = true
    }

    // Animate floating navbar hide on scroll down, show on scroll up (bottom navbar only)
    if (isResultsActive) {
        ObserveScrollForNavbar(resultsListState)
    } else {
        ObserveScrollForNavbar(searchListState)
    }

    // Tab reselection: Tapping Search tab while on Results screen returns to root Search screen, or scrolls to top
    val tabReselectionEvents = LocalTabReselection.current
    LaunchedEffect(tabReselectionEvents) {
        tabReselectionEvents.collect { tab ->
            if (tab == NavTab.SEARCH) {
                if (isResultsActive) {
                    viewModel.backToSearch()
                } else {
                    if (searchListState.firstVisibleItemIndex > 0 || searchListState.firstVisibleItemScrollOffset > 0) {
                        searchListState.animateScrollToItem(0)
                    }
                }
            }
        }
    }

    // Dismiss keyboard on scrolling without clearing focus abruptly during fling
    val isSearchScrolling by remember { derivedStateOf { searchListState.isScrollInProgress } }
    val isResultsScrolling by remember { derivedStateOf { resultsListState.isScrollInProgress } }
    LaunchedEffect(isSearchScrolling || isResultsScrolling) {
        if (isSearchScrolling || isResultsScrolling) {
            keyboardController?.hide()
            openDropdown = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    CompositionLocalProvider(LocalLongPressHazeState provides searchHazeState) {
    Box(modifier = modifier.fillMaxSize()) {
        SearchAmbientHazeBackground(
            hazeState = searchHazeState,
            modifier = Modifier
                .fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .adaptiveHorizontalSafePadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        openDropdown = null
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .then(
                            if (isWideScreen) {
                                Modifier
                                    .widthIn(max = Dimens.maxContentWidth)
                                    .align(Alignment.Center)
                            } else {
                                Modifier.fillMaxWidth()
                            }
                        )
                        .padding(horizontal = Dimens.spacing20)
                ) {
                    // 1. Collapsing Top Headline + 2. Search Bar Row
                    SearchBarAndHeadlineHeader(
                        isResultsActive = isResultsActive,
                        isCompactHeight = windowDimensions.isCompactHeight,
                        reduceMotion = reduceMotion,
                        headlineAnim1Value = headlineAnim1.value,
                        headlineAnim2Value = headlineAnim2.value,
                        searchBarAnimValue = searchBarAnim.value,
                        searchBarFocusScale = searchBarFocusScale,
                        searchHazeState = searchHazeState,
                        isSearchFocused = isSearchFocused,
                        query = query,
                        textFieldValue = textFieldValue,
                        searchFocusRequester = searchFocusRequester,
                        isRefining = isRefining,
                        onBackToSearch = { viewModel.backToSearch() },
                        onFocusSearchField = {
                            textFieldValue = textFieldValue.copy(selection = TextRange(textFieldValue.text.length))
                            searchFocusRequester.requestFocus()
                            keyboardController?.show()
                        },
                        onTextFieldValueChange = { newValue ->
                            textFieldValue = newValue
                            if (newValue.text != query) {
                                viewModel.onQueryChange(newValue.text)
                            }
                        },
                        onFocusChanged = { isSearchFocused = it },
                        onImeSearch = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            viewModel.submitImmediateSearch(textFieldValue.text)
                        },
                        onClearQuery = {
                            viewModel.clearQuery()
                            textFieldValue = TextFieldValue("", TextRange.Zero)
                            searchFocusRequester.requestFocus()
                            keyboardController?.show()
                        },
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing8))

                    // 3. FILTER DROPDOWN ROW (Equal-width, persistent across Search and Results screens)
                    SearchFilterDropdownRow(
                        selectedType = selectedType,
                        selectedGenre = selectedGenre,
                        selectedYear = selectedYear,
                        openDropdown = openDropdown,
                        onOpenDropdownChange = { openDropdown = it },
                        searchHazeState = searchHazeState,
                        onSelectType = { viewModel.setTypeFilter(it) },
                        onSelectGenre = { viewModel.setGenreFilter(it) },
                        onSelectYear = { viewModel.setYearFilter(it) },
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing8))

                    // Offline Awareness Banner
                    OfflineBanner()

                    // MAIN CONTENT CONTAINER: Smooth transition between Search screen and Results screen
                    AnimatedContent(
                        targetState = isResultsActive,
                        modifier = Modifier.hazeSource(state = searchHazeState),
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                (fadeIn(animationSpec = tween(Motion.DurationPopoverEnter, delayMillis = 40)) +
                                 slideInVertically(animationSpec = EuthopiarMotionTokens.SpringAccordion) { it / 6 }) togetherWith
                                (fadeOut(animationSpec = tween(Motion.DurationExit)) +
                                 slideOutVertically(animationSpec = tween(Motion.DurationExit)) { -it / 8 })
                            }
                        },
                        label = "SearchToResultsTransition"
                    ) { resultsActive ->
                        if (!resultsActive) {
                            SearchDiscoveryPane(
                                searchListState = searchListState,
                                listBottomClearance = listBottomClearance,
                                query = query,
                                localMatches = localMatches,
                                recentSearches = recentSearches,
                                isClearingRecents = isClearingRecents,
                                removingRecentQuery = removingRecentQuery,
                                reduceMotion = reduceMotion,
                                contentAnimValue = contentAnim.value,
                                uiState = uiState,
                                cachedTrending = cachedTrending,
                                revealedKeys = revealedKeys,
                                onSubmitSearch = { target ->
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    viewModel.submitImmediateSearch(target)
                                },
                                onMediaClick = { item ->
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    onMediaClick(item)
                                },
                                onTrendingClick = onMediaClick,
                                onClearAllRecents = {
                                    scope.launch {
                                        isClearingRecents = true
                                        delay(if (reduceMotion) 0L else 200L)
                                        previousRecentSearches = recentSearches
                                        viewModel.clearRecentSearches()
                                        isClearingRecents = false
                                        toastVisible = true
                                    }
                                },
                                onRemoveRecent = { recent ->
                                    scope.launch {
                                        removingRecentQuery = recent
                                        delay(if (reduceMotion) 0L else 160L)
                                        viewModel.removeRecentSearch(recent)
                                        removingRecentQuery = null
                                    }
                                },
                            )
                        } else {
                            SearchResultsPane(
                                uiState = uiState,
                                query = query,
                                submittedQuery = submittedQuery,
                                correctedQuery = correctedQuery,
                                selectedType = selectedType,
                                selectedGenre = selectedGenre,
                                selectedYear = selectedYear,
                                selectedSort = selectedSort,
                                isRefining = isRefining,
                                canExpandSearch = canExpandSearch,
                                reduceMotion = reduceMotion,
                                resultsListState = resultsListState,
                                listBottomClearance = listBottomClearance,
                                searchHazeState = searchHazeState,
                                openDropdown = openDropdown,
                                onOpenDropdownChange = { openDropdown = it },
                                cachedTrending = cachedTrending,
                                onOpenRecommender = onOpenRecommender,
                                onJumpToAiRecommender = jumpToAiRecommender,
                                onSubmitSearch = { target ->
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    viewModel.submitImmediateSearch(target)
                                },
                                onSelectSort = { viewModel.setSort(it) },
                                onClearFilters = { viewModel.clearFilters() },
                                onExpandDeeper = { viewModel.expandSearchDeeper() },
                                onRetry = { viewModel.retrySearch() },
                                onCommitSearch = { viewModel.commitSearch(it) },
                                onMediaClick = onMediaClick,
                                onPlayMedia = onPlayMedia,
                            )
                        }
                    }
                }

                // Glass Snackbar Toast for "Recent searches cleared" with Undo
                SearchGlassToast(
                    message = stringResource(R.string.search_recent_cleared),
                    actionLabel = stringResource(R.string.action_undo),
                    onActionClick = {
                        viewModel.undoClearRecentSearches(previousRecentSearches)
                        toastVisible = false
                    },
                    isVisible = toastVisible,
                    hazeState = searchHazeState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (navLayout.hasBottomNav) Dimens.bottomClearanceFloating else Dimens.spacing20)
                )

                // Auto-dismiss toast after 4 seconds
                LaunchedEffect(toastVisible) {
                    if (toastVisible) {
                        delay(4000)
                        toastVisible = false
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SearchFilterDropdownRow(
    selectedType: MediaType?,
    selectedGenre: String?,
    selectedYear: String?,
    openDropdown: String?,
    onOpenDropdownChange: (String?) -> Unit,
    searchHazeState: HazeState,
    onSelectType: (MediaType?) -> Unit,
    onSelectGenre: (String) -> Unit,
    onSelectYear: (String) -> Unit,
) {
    val typeDisplayMap = mapOf(
        "All types" to stringResource(R.string.search_type_all),
        "Movies" to stringResource(R.string.search_type_movies),
        "Series" to stringResource(R.string.search_type_series),
        "Anime" to stringResource(R.string.search_type_anime),
        "Live TV" to stringResource(R.string.search_type_live_tv)
    )
    val genreDisplayMap = mapOf(
        "All genres" to stringResource(R.string.search_genre_all),
        "Action" to stringResource(R.string.search_genre_action),
        "Comedy" to stringResource(R.string.search_genre_comedy),
        "Drama" to stringResource(R.string.search_genre_drama),
        "Sci-Fi" to stringResource(R.string.search_genre_scifi),
        "Animation" to stringResource(R.string.search_genre_animation),
        "Thriller" to stringResource(R.string.search_genre_thriller),
        "Horror" to stringResource(R.string.search_genre_horror),
        "Fantasy" to stringResource(R.string.search_genre_fantasy),
        "Romance" to stringResource(R.string.search_genre_romance),
        "Crime" to stringResource(R.string.search_genre_crime),
        "Mystery" to stringResource(R.string.search_genre_mystery),
        "Adventure" to stringResource(R.string.search_genre_adventure),
        "Documentaries" to stringResource(R.string.search_genre_documentaries)
    )
    val yearDisplayMap = mapOf(
        "Any year" to stringResource(R.string.search_year_any),
        "Classic" to stringResource(R.string.search_year_classic)
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        val currentTypeLabel = when (selectedType) {
            MediaType.MOVIE -> "Movies"
            MediaType.TV_SERIES -> "Series"
            MediaType.ANIME -> "Anime"
            MediaType.LIVE_TV -> "Live TV"
            null -> "All types"
        }
        SearchGlassDropdown(
            label = stringResource(R.string.search_type_all),
            selectedValue = if (selectedType != null) currentTypeLabel else null,
            options = ALL_TYPE_OPTIONS,
            onSelect = { option ->
                val newType = when (option) {
                    "Movies" -> MediaType.MOVIE
                    "Series" -> MediaType.TV_SERIES
                    "Anime" -> MediaType.ANIME
                    "Live TV" -> MediaType.LIVE_TV
                    else -> null
                }
                onSelectType(newType)
            },
            isExpanded = openDropdown == "type",
            onToggleExpand = { onOpenDropdownChange(if (openDropdown == "type") null else "type") },
            onDismiss = { if (openDropdown == "type") onOpenDropdownChange(null) },
            hazeState = searchHazeState,
            displayMapper = { typeDisplayMap[it] ?: it },
            modifier = Modifier.weight(1f)
        )

        SearchGlassDropdown(
            label = stringResource(R.string.search_genre_label),
            selectedValue = selectedGenre,
            options = GENRE_OPTIONS,
            onSelect = onSelectGenre,
            isExpanded = openDropdown == "genre",
            onToggleExpand = { onOpenDropdownChange(if (openDropdown == "genre") null else "genre") },
            onDismiss = { if (openDropdown == "genre") onOpenDropdownChange(null) },
            hazeState = searchHazeState,
            isCenter = true,
            displayMapper = { genreDisplayMap[it] ?: it },
            modifier = Modifier.weight(1f)
        )

        SearchGlassDropdown(
            label = stringResource(R.string.search_year_label),
            selectedValue = selectedYear,
            options = YEAR_OPTIONS,
            onSelect = onSelectYear,
            isExpanded = openDropdown == "year",
            onToggleExpand = { onOpenDropdownChange(if (openDropdown == "year") null else "year") },
            onDismiss = { if (openDropdown == "year") onOpenDropdownChange(null) },
            hazeState = searchHazeState,
            isTrailing = true,
            displayMapper = { yearDisplayMap[it] ?: it },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SearchBarAndHeadlineHeader(
    isResultsActive: Boolean,
    isCompactHeight: Boolean,
    reduceMotion: Boolean,
    headlineAnim1Value: Float,
    headlineAnim2Value: Float,
    searchBarAnimValue: Float,
    searchBarFocusScale: Float,
    searchHazeState: HazeState,
    isSearchFocused: Boolean,
    query: String,
    textFieldValue: TextFieldValue,
    searchFocusRequester: FocusRequester,
    isRefining: Boolean,
    onBackToSearch: () -> Unit,
    onFocusSearchField: () -> Unit,
    onTextFieldValueChange: (TextFieldValue) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onImeSearch: () -> Unit,
    onClearQuery: () -> Unit,
) {
    // 1. Collapsing Top Headline: "Find\nsomething." (single compact line in compact landscape height)
    AnimatedVisibility(
        visible = !isResultsActive,
        enter = if (reduceMotion) fadeIn(snap()) else (
            fadeIn(animationSpec = tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint)) +
            expandVertically(
                animationSpec = EuthopiarMotionTokens.SpringAccordionSize,
                expandFrom = Alignment.Bottom
            )
        ),
        exit = if (reduceMotion) fadeOut(snap()) else (
            fadeOut(animationSpec = tween(Motion.DurationExit)) +
            shrinkVertically(
                animationSpec = EuthopiarMotionTokens.SpringAccordionSize,
                shrinkTowards = Alignment.Top
            )
        )
    ) {
        if (isCompactHeight) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacing8),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(R.string.search_headline_single),
                    style = SearchTokens.LargeHeadline.copy(fontSize = 26.sp, lineHeight = 30.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        alpha = headlineAnim1Value
                        translationY = (1f - headlineAnim1Value) * 8.dp.toPx()
                    }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.spacing16, bottom = Dimens.spacing8),
                contentAlignment = Alignment.CenterStart
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.search_headline_line1),
                        style = SearchTokens.LargeHeadline,
                        modifier = Modifier.graphicsLayer {
                            alpha = headlineAnim1Value
                            translationY = (1f - headlineAnim1Value) * 12.dp.toPx()
                        }
                    )
                    Text(
                        text = stringResource(R.string.search_headline_line2),
                        style = SearchTokens.LargeHeadline,
                        modifier = Modifier.graphicsLayer {
                            alpha = headlineAnim2Value
                            translationY = (1f - headlineAnim2Value) * 12.dp.toPx()
                        }
                    )
                }
            }
        }
    }

    // 2. SEARCH BAR ROW (GPU focus scale, 48dp touch floor)
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Back button on Results screen (48dp touch floor, 40dp visual glass)
            AnimatedVisibility(
                visible = isResultsActive,
                enter = if (reduceMotion) fadeIn(snap()) else (
                    fadeIn(animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                    scaleIn(initialScale = 0.92f, animationSpec = EuthopiarMotionTokens.SpringSnappy)
                ),
                exit = if (reduceMotion) fadeOut(snap()) else (
                    fadeOut(animationSpec = tween(Motion.DurationExit)) +
                    scaleOut(targetScale = 0.92f, animationSpec = tween(Motion.DurationExit))
                )
            ) {
                Row {
                    val backToSearchDesc = stringResource(R.string.search_back_desc)
                    val backIconDesc = stringResource(R.string.onboarding_back)
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .tvFocusable(shape = ShapeM)
                            .pressable(
                                role = Role.Button,
                                onClickLabel = backToSearchDesc,
                                onClick = onBackToSearch
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.spacing40)
                                .searchGlassSurface(
                                    shape = ShapeM,
                                    hazeState = searchHazeState
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = backIconDesc,
                                tint = TextPrimary,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                }
            }

            // Glass Search Bar (GPU transforms only, no layout-thrashing animateContentSize)
            val searchFieldDesc = stringResource(R.string.search_field_desc)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = searchBarFocusScale
                        scaleY = searchBarFocusScale
                        if (!isResultsActive) {
                            alpha = searchBarAnimValue
                            translationY = (1f - searchBarAnimValue) * 12.dp.toPx()
                        }
                    }
                    .searchGlassSurface(
                        shape = ShapeCard,
                        hazeState = searchHazeState,
                        isActive = isSearchFocused
                    )
                    .pressable(
                        scaleDown = 0.985f,
                        role = Role.Button,
                        onClickLabel = searchFieldDesc,
                        onClick = onFocusSearchField
                    )
                    .padding(start = Dimens.spacing16, end = Dimens.spacing4),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = if (isSearchFocused || query.isNotBlank()) TextPrimary else SearchTokens.TextMuted,
                        modifier = Modifier.size(Dimens.iconM)
                    )

                    Spacer(modifier = Modifier.width(Dimens.spacing12))

                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_placeholder),
                                style = AppTypography.bodyLarge.copy(fontSize = 15.sp, color = SearchTokens.TextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        BasicTextField(
                            value = textFieldValue,
                            onValueChange = onTextFieldValueChange,
                            singleLine = true,
                            textStyle = AppTypography.bodyLarge.copy(fontSize = 15.sp, color = TextPrimary),
                            cursorBrush = SolidColor(TextPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { onFocusChanged(it.isFocused) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onImeSearch() })
                        )
                    }

                    // Trailing slot: 48dp accessible hit target for Clear or Refinement spinner
                    Box(
                        modifier = Modifier.size(Dimens.minTouchTarget),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isRefining) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(Dimens.iconS),
                                color = TextPrimary.copy(alpha = 0.75f),
                                strokeWidth = 2.dp
                            )
                        } else if (query.isNotEmpty()) {
                            val clearSearchDesc = stringResource(R.string.search_clear_desc)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .tvFocusable(shape = ShapeFull)
                                    .pressable(
                                        role = Role.Button,
                                        onClickLabel = clearSearchDesc,
                                        onClick = onClearQuery
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = clearSearchDesc,
                                    tint = SearchTokens.TextMuted,
                                    modifier = Modifier.size(Dimens.iconS)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchDiscoveryPane(
    searchListState: androidx.compose.foundation.lazy.LazyListState,
    listBottomClearance: androidx.compose.ui.unit.Dp,
    query: String,
    localMatches: List<MediaItem>,
    recentSearches: List<String>,
    isClearingRecents: Boolean,
    removingRecentQuery: String?,
    reduceMotion: Boolean,
    contentAnimValue: Float,
    uiState: SearchUiState,
    cachedTrending: List<MediaItem>,
    revealedKeys: MutableSet<Any>,
    onSubmitSearch: (String) -> Unit,
    onMediaClick: (MediaItem) -> Unit,
    onTrendingClick: (MediaItem) -> Unit,
    onClearAllRecents: () -> Unit,
    onRemoveRecent: (String) -> Unit,
) {
    LazyColumn(
        state = searchListState,
        contentPadding = PaddingValues(bottom = listBottomClearance, top = Dimens.spacing8),
        modifier = Modifier.fillMaxSize()
    ) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isNotEmpty()) {
            item(key = "submit_search_row") {
                SearchSubmitActionRow(
                    queryText = trimmedQuery,
                    hazeState = null,
                    onClick = { onSubmitSearch(query) },
                    modifier = Modifier.padding(top = Dimens.spacing4, bottom = Dimens.spacing12)
                )
            }
        }

        if (localMatches.isNotEmpty()) {
            item(key = "instant_matches_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Dimens.spacing4, bottom = Dimens.spacing4)
                ) {
                    Text(
                        text = stringResource(R.string.search_instant_matches),
                        style = SearchTokens.SectionLabel
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    SearchHairlineDivider()
                }
            }

            itemsIndexed(
                items = localMatches,
                key = { _, item -> "instant_${item.type.name}_${item.id}" }
            ) { index, item ->
                TrendingRankedRow(
                    rank = index + 1,
                    item = item,
                    onClick = { onMediaClick(item) },
                    modifier = Modifier.animateItem()
                )
            }

            item(key = "instant_matches_spacer") {
                Spacer(modifier = Modifier.height(Dimens.spacing16))
            }
        }

        item(key = "recent_section") {
            AnimatedVisibility(
                visible = !isClearingRecents && recentSearches.isNotEmpty(),
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationPopoverEnter)) + expandVertically(EuthopiarMotionTokens.SpringAccordionSize),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit)) + shrinkVertically(EuthopiarMotionTokens.SpringAccordionSize)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = contentAnimValue
                            }
                            .padding(top = Dimens.spacing8, bottom = Dimens.spacing4),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.search_recent),
                            style = SearchTokens.SectionLabel
                        )

                        val clearAllRecentsDesc = stringResource(R.string.search_clear_all_recents_desc)
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
                                .tvFocusable(shape = ShapeS)
                                .pressable(
                                    role = Role.Button,
                                    onClickLabel = clearAllRecentsDesc,
                                    onClick = onClearAllRecents
                                )
                                .padding(horizontal = Dimens.spacing8),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Text(
                                text = stringResource(R.string.search_clear_all),
                                style = AppTypography.bodySmall.copy(color = SearchTokens.TextMuted)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    SearchHairlineDivider()

                    recentSearches.take(6).forEachIndexed { _, recent ->
                        val rowVisible = removingRecentQuery != recent
                        AnimatedVisibility(
                            visible = rowVisible,
                            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit)) + shrinkVertically(EuthopiarMotionTokens.SpringAccordionSize)
                        ) {
                            RecentSearchRow(
                                query = recent,
                                onClick = { onSubmitSearch(recent) },
                                onRemove = { onRemoveRecent(recent) },
                                modifier = Modifier.graphicsLayer {
                                    alpha = contentAnimValue
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                }
            }
        }

        item(key = "trending_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = contentAnimValue
                    }
                    .padding(top = Dimens.spacing8, bottom = Dimens.spacing4)
            ) {
                Text(
                    text = stringResource(R.string.search_trending_today),
                    style = SearchTokens.SectionLabel
                )
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                SearchHairlineDivider()
            }
        }

        val trendingList = (uiState as? SearchUiState.Trending)?.items ?: cachedTrending
        if (trendingList.isEmpty() && (uiState as? SearchUiState.Trending)?.isLoading == true) {
            items(5) {
                ResultSkeletonRow(isFirst = false)
            }
        } else {
            itemsIndexed(
                items = trendingList.take(10),
                key = { _, item -> "trending_${item.id}_${item.provider ?: "p"}" }
            ) { index, item ->
                val rowKey = "trending_${item.id}_${item.provider ?: "p"}"
                TrendingRankedRow(
                    rank = index + 1,
                    item = item,
                    onClick = { onTrendingClick(item) },
                    modifier = Modifier
                        .animateItem()
                        .gpuStaggeredEntrance(
                            key = rowKey,
                            index = index,
                            revealedKeys = revealedKeys,
                            translateY = 8.dp
                        )
                )
            }
        }
    }
}

@Composable
private fun SearchResultsPane(
    uiState: SearchUiState,
    query: String,
    submittedQuery: String,
    correctedQuery: String?,
    selectedType: MediaType?,
    selectedGenre: String?,
    selectedYear: String?,
    selectedSort: SearchSortOption,
    isRefining: Boolean,
    canExpandSearch: Boolean,
    reduceMotion: Boolean,
    resultsListState: androidx.compose.foundation.lazy.LazyListState,
    listBottomClearance: androidx.compose.ui.unit.Dp,
    searchHazeState: HazeState,
    openDropdown: String?,
    onOpenDropdownChange: (String?) -> Unit,
    cachedTrending: List<MediaItem>,
    onOpenRecommender: (() -> Unit)?,
    onJumpToAiRecommender: () -> Unit,
    onSubmitSearch: (String) -> Unit,
    onSelectSort: (SearchSortOption) -> Unit,
    onClearFilters: () -> Unit,
    onExpandDeeper: () -> Unit,
    onRetry: () -> Unit,
    onCommitSearch: (String) -> Unit,
    onMediaClick: (MediaItem) -> Unit,
    onPlayMedia: ((MediaItem) -> Unit)?,
) {
    val activeQuery = (uiState as? SearchUiState.Results)?.query?.takeIf { it.isNotBlank() }
        ?: (uiState as? SearchUiState.Empty)?.query?.takeIf { it.isNotBlank() }
        ?: submittedQuery.ifBlank { query }
    val resultsHeadlineAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(activeQuery) {
        if (!reduceMotion) {
            resultsHeadlineAnim.snapTo(0f)
            resultsHeadlineAnim.animateTo(1f, animationSpec = EuthopiarMotionTokens.SpringSheet)
        } else {
            resultsHeadlineAnim.snapTo(1f)
        }
        if (resultsListState.firstVisibleItemIndex > 0 || resultsListState.firstVisibleItemScrollOffset > 0) {
            resultsListState.scrollToItem(0)
        }
    }

    val rawResults = (uiState as? SearchUiState.Results)?.items ?: emptyList()
    val filteredResults = remember(rawResults, selectedType, selectedGenre, selectedYear, selectedSort, activeQuery, correctedQuery) {
        var list = rawResults
        if (selectedType != null) {
            list = list.filter { it.type == selectedType }
        }
        if (!selectedYear.isNullOrBlank() && selectedYear != "Any year") {
            list = list.filter { item ->
                val y = item.year ?: return@filter false
                when (selectedYear) {
                    "2026" -> y == 2026
                    "2025" -> y == 2025
                    "2024" -> y == 2024
                    "2023" -> y == 2023
                    "2022" -> y == 2022
                    "2021" -> y == 2021
                    "2020" -> y == 2020
                    "2010s" -> y in 2010..2019
                    "2000s" -> y in 2000..2009
                    "1990s" -> y in 1990..1999
                    "Classic" -> y < 1990
                    else -> selectedYear.toIntOrNull()?.let { y == it } ?: true
                }
            }
        }
        if (!selectedGenre.isNullOrBlank() && selectedGenre != "All genres") {
            list = list.filter { item ->
                item.genres.any { it.equals(selectedGenre, ignoreCase = true) } ||
                item.title.contains(selectedGenre, ignoreCase = true) ||
                (selectedGenre.equals("Anime", ignoreCase = true) && item.type == MediaType.ANIME)
            }
        }
        when (selectedSort) {
            SearchSortOption.BEST_MATCH -> rankSearchResultsBestMatch(list, activeQuery, correctedQuery)
            SearchSortOption.RATING -> list.sortedByDescending { it.rating?.toFloatOrNull() ?: 0f }
            SearchSortOption.NEWEST -> list.sortedByDescending { it.year ?: 0 }
            SearchSortOption.A_TO_Z -> list.sortedBy { it.title.lowercase() }
        }
    }

    val listAlpha by animateFloatAsState(
        targetValue = if (isRefining) 0.72f else 1f,
        animationSpec = if (reduceMotion) tween(0) else tween(140),
        label = "resultsListDimming"
    )
    val hasActiveFilter = selectedType != null || !selectedGenre.isNullOrBlank() || !selectedYear.isNullOrBlank()

    LazyColumn(
        state = resultsListState,
        contentPadding = PaddingValues(bottom = listBottomClearance, top = 8.dp),
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = listAlpha }
    ) {
        val editedDraft = query.trim()
        if (editedDraft.isNotEmpty() && !editedDraft.equals(activeQuery.trim(), ignoreCase = true)) {
            item(key = "results_submit_search_row") {
                SearchSubmitActionRow(
                    queryText = editedDraft,
                    hazeState = searchHazeState,
                    onClick = { onSubmitSearch(query) },
                    modifier = Modifier.padding(top = Dimens.spacing4, bottom = Dimens.spacing8)
                )
            }
        }

        item(key = "query_headline_section") {
            SearchResultsHeadlineBar(
                activeQuery = activeQuery,
                correctedQuery = correctedQuery,
                uiState = uiState,
                isRefining = isRefining,
                filteredCount = filteredResults.size,
                headlineAnimValue = resultsHeadlineAnim.value,
                selectedSort = selectedSort,
                openDropdown = openDropdown,
                onOpenDropdownChange = onOpenDropdownChange,
                reduceMotion = reduceMotion,
                onSubmitSearch = onSubmitSearch,
                onSelectSort = onSelectSort,
            )
        }

        when (uiState) {
            is SearchUiState.Searching -> {
                items(6) { index ->
                    ResultSkeletonRow(isFirst = index == 0)
                }
            }

            is SearchUiState.Empty -> {
                item(key = "no_results_card") {
                    SearchEmptyStateCard(
                        title = stringResource(R.string.error_no_results_query_title, activeQuery),
                        hint = stringResource(R.string.search_no_results_hint),
                        isLargeTitle = true,
                        showClearFilters = hasActiveFilter,
                        showWiderCatalog = canExpandSearch && !isRefining,
                        showRecommender = onOpenRecommender != null,
                        showTrendingHeader = cachedTrending.isNotEmpty(),
                        searchHazeState = searchHazeState,
                        onClearFilters = onClearFilters,
                        onExpandDeeper = onExpandDeeper,
                        onJumpToAiRecommender = onJumpToAiRecommender,
                    )
                }

                if (cachedTrending.isNotEmpty()) {
                    itemsIndexed(
                        items = cachedTrending.take(6),
                        key = { _, item -> "empty_trending_${item.id}_${item.provider ?: "p"}" }
                    ) { index, item ->
                        TrendingRankedRow(
                            rank = index + 1,
                            item = item,
                            onClick = { onMediaClick(item) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }

            is SearchUiState.Error -> {
                item(key = "error_card") {
                    SearchErrorStateCard(
                        error = uiState.error,
                        searchHazeState = searchHazeState,
                        onRetry = onRetry,
                    )
                }
            }

            is SearchUiState.Results -> {
                if (filteredResults.isEmpty()) {
                    item(key = "no_filtered_results") {
                        SearchEmptyStateCard(
                            title = if (activeQuery.isBlank()) {
                                stringResource(R.string.search_type_to_search)
                            } else {
                                stringResource(R.string.search_no_matching_results)
                            },
                            hint = if (activeQuery.isBlank()) {
                                stringResource(R.string.search_enter_title_hint)
                            } else {
                                stringResource(R.string.search_relax_filters_hint)
                            },
                            isLargeTitle = false,
                            showClearFilters = hasActiveFilter && activeQuery.isNotBlank(),
                            showWiderCatalog = false,
                            showRecommender = onOpenRecommender != null,
                            showTrendingHeader = cachedTrending.isNotEmpty(),
                            searchHazeState = searchHazeState,
                            onClearFilters = onClearFilters,
                            onExpandDeeper = onExpandDeeper,
                            onJumpToAiRecommender = onJumpToAiRecommender,
                        )
                    }

                    if (cachedTrending.isNotEmpty()) {
                        itemsIndexed(
                            items = cachedTrending.take(6),
                            key = { _, item -> "empty_filtered_trending_${item.id}_${item.provider ?: "p"}" }
                        ) { index, item ->
                            TrendingRankedRow(
                                rank = index + 1,
                                item = item,
                                onClick = { onMediaClick(item) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredResults,
                        key = { _, item -> "${item.id}_${item.provider ?: "item"}" }
                    ) { index, item ->
                        val isInitialBatch = remember(activeQuery) {
                            !resultsListState.isScrollInProgress && resultsListState.firstVisibleItemIndex == 0 && index < 5
                        }
                        val rowAnim = remember(item.id, activeQuery) { Animatable(if (reduceMotion || !isInitialBatch) 1f else 0f) }
                        LaunchedEffect(item.id, activeQuery) {
                            if (!reduceMotion && isInitialBatch) {
                                val staggerDelay = index * Motion.DurationStaggerStep
                                delay(staggerDelay.toLong())
                                rowAnim.animateTo(1f, animationSpec = EuthopiarMotionTokens.SpringSheet)
                            } else {
                                rowAnim.snapTo(1f)
                            }
                        }
                        val rowModifier = Modifier
                            .animateItem()
                            .graphicsLayer {
                                alpha = rowAnim.value
                                translationY = (1f - rowAnim.value) * 8.dp.toPx()
                            }

                        if (index == 0) {
                            BestMatchResultRow(
                                item = item,
                                onPlay = {
                                    if (onPlayMedia != null) {
                                        onPlayMedia(item)
                                    } else {
                                        onMediaClick(item)
                                    }
                                },
                                onClick = {
                                    onCommitSearch(activeQuery)
                                    onMediaClick(item)
                                },
                                modifier = rowModifier
                            )
                        } else {
                            CompactResultRow(
                                item = item,
                                onClick = {
                                    onCommitSearch(activeQuery)
                                    onMediaClick(item)
                                },
                                modifier = rowModifier
                            )
                        }
                    }

                    if (canExpandSearch && !isRefining) {
                        item(key = "search_wider_catalog_footer") {
                            val widerLabel = stringResource(R.string.search_wider_catalog)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = Dimens.spacing12, bottom = Dimens.spacing8),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = Dimens.minTouchTarget)
                                        .searchGlassSurface(
                                            shape = ShapeM,
                                            hazeState = null
                                        )
                                        .tvFocusable(shape = ShapeM)
                                        .pressable(
                                            role = Role.Button,
                                            onClickLabel = widerLabel,
                                            onClick = onExpandDeeper
                                        )
                                        .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = widerLabel,
                                        style = AppTypography.labelLarge.copy(fontSize = 13.sp, color = TextPrimary)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {}
        }
    }
}

@Composable
private fun SearchResultsHeadlineBar(
    activeQuery: String,
    correctedQuery: String?,
    uiState: SearchUiState,
    isRefining: Boolean,
    filteredCount: Int,
    headlineAnimValue: Float,
    selectedSort: SearchSortOption,
    openDropdown: String?,
    onOpenDropdownChange: (String?) -> Unit,
    reduceMotion: Boolean,
    onSubmitSearch: (String) -> Unit,
    onSelectSort: (SearchSortOption) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = headlineAnimValue
                translationY = (1f - headlineAnimValue) * 12.dp.toPx()
            }
            .padding(top = 10.dp, bottom = 12.dp)
    ) {
        Text(
            text = activeQuery.ifBlank { stringResource(R.string.search_title) },
            style = SearchTokens.QueryHeadline,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val autoCorrection = correctedQuery?.takeIf {
            it.isNotBlank() && !it.equals(activeQuery.trim(), ignoreCase = true)
        }
        if (autoCorrection != null && uiState is SearchUiState.Results) {
            Spacer(modifier = Modifier.height(6.dp))
            val showingForLabel = stringResource(R.string.search_showing_results_for, autoCorrection)
            Row(
                modifier = Modifier
                    .searchGlassSurface(
                        shape = ShapeFull,
                        hazeState = null
                    )
                    .tvFocusable(shape = ShapeFull)
                    .pressable(
                        scaleDown = 0.98f,
                        role = Role.Button,
                        onClickLabel = showingForLabel,
                        onClick = { onSubmitSearch(autoCorrection) }
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = SearchTokens.TextMuted,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = showingForLabel,
                    style = AppTypography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        color = TextPrimary.copy(alpha = 0.9f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val countText = when (uiState) {
                is SearchUiState.Searching -> stringResource(R.string.search_searching)
                is SearchUiState.Results -> when {
                    isRefining -> stringResource(R.string.search_searching)
                    filteredCount == 1 -> stringResource(R.string.search_result_one)
                    else -> stringResource(R.string.search_results_many, filteredCount)
                }
                is SearchUiState.Empty -> stringResource(R.string.search_results_zero)
                is SearchUiState.Error -> stringResource(R.string.search_error_short)
                else -> ""
            }

            AnimatedContent(
                targetState = countText,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (slideInVertically { height -> height / 2 } + fadeIn(tween(140))) togetherWith
                        (slideOutVertically { height -> -height / 2 } + fadeOut(tween(110)))
                    }
                },
                modifier = Modifier
                    .weight(1f, fill = false)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                label = "resultCountTransition"
            ) { targetCount ->
                Text(
                    text = targetCount,
                    style = AppTypography.bodySmall.copy(color = SearchTokens.TextMuted).tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            SearchSortDropdownControl(
                selectedSort = selectedSort,
                isExpanded = openDropdown == "sort",
                onToggleExpand = { onOpenDropdownChange(if (openDropdown == "sort") null else "sort") },
                onDismiss = { onOpenDropdownChange(null) },
                onSelectSort = onSelectSort,
                reduceMotion = reduceMotion,
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacing8))
        SearchHairlineDivider()
    }
}

@Composable
private fun SearchSortDropdownControl(
    selectedSort: SearchSortOption,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSelectSort: (SearchSortOption) -> Unit,
    reduceMotion: Boolean,
) {
    Box(
        modifier = Modifier.height(Dimens.minTouchTarget),
        contentAlignment = Alignment.Center
    ) {
        var isSortPopupRendered by remember { mutableStateOf(false) }
        val sortPopupAnim = remember { Animatable(0f) }

        val sortChevronAngle by animateFloatAsState(
            targetValue = if (isExpanded) 180f else 0f,
            animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
            label = "sortChevronAngle"
        )

        LaunchedEffect(isExpanded) {
            if (isExpanded) {
                isSortPopupRendered = true
                if (reduceMotion) {
                    sortPopupAnim.snapTo(1f)
                } else {
                    sortPopupAnim.animateTo(1f, EuthopiarMotionTokens.SpringDialogScale)
                }
            } else if (isSortPopupRendered) {
                if (reduceMotion) {
                    sortPopupAnim.snapTo(0f)
                    isSortPopupRendered = false
                } else {
                    sortPopupAnim.animateTo(0f, tween(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint))
                    isSortPopupRendered = false
                }
            }
        }

        var sortTriggerBounds by remember { mutableStateOf<Rect?>(null) }
        val selectedSortLabel = stringResource(selectedSort.labelRes)
        val sortBySelectedDesc = stringResource(R.string.search_sort_by_a11y, selectedSortLabel)

        Box(
            modifier = Modifier
                .width(128.dp)
                .height(Dimens.chipHeight)
                .onGloballyPositioned { sortTriggerBounds = it.boundsInRoot() }
                .searchGlassSurface(
                    shape = ShapeM,
                    hazeState = null,
                    isActive = isExpanded
                )
                .tvFocusable(shape = ShapeM)
                .pressable(
                    role = Role.DropdownList,
                    onClickLabel = sortBySelectedDesc,
                    onClick = onToggleExpand
                )
                .padding(horizontal = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedSortLabel,
                    style = AppTypography.bodySmall.copy(
                        fontWeight = FontWeight.Normal,
                        color = TextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Spacer(modifier = Modifier.width(Dimens.spacing4))

                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = SearchTokens.TextMuted,
                    modifier = Modifier
                        .size(Dimens.iconS)
                        .graphicsLayer { rotationZ = sortChevronAngle }
                )
            }
        }

        if (isSortPopupRendered) {
            val density = LocalDensity.current
            val sortScale = EuthopiarMotionTokens.PopoverInitialScale + ((1f - EuthopiarMotionTokens.PopoverInitialScale) * sortPopupAnim.value)
            val sortAlpha = sortPopupAnim.value
            val sortOffsetY = (1f - sortPopupAnim.value) * (-6f) * density.density

            AnchoredInWindowGlassPopup(
                overlayKey = "search_sort_dropdown",
                visible = true,
                triggerBoundsInRoot = sortTriggerBounds,
                alignment = Alignment.TopEnd,
                verticalOffsetPx = with(density) { Dimens.minTouchTarget.roundToPx() },
                onDismissRequest = onDismiss
            ) { inWindowHaze ->
                val isAmoled = LocalAmoledMode.current
                Box(
                    modifier = Modifier
                        .width(152.dp)
                        .graphicsLayer {
                            scaleX = sortScale
                            scaleY = sortScale
                            alpha = sortAlpha
                            translationY = sortOffsetY
                            transformOrigin = TransformOrigin(1f, 0f)
                        }
                        .euthopiarGlassCard(
                            shape = ShapeCard,
                            hazeState = inWindowHaze,
                            isAmoled = isAmoled,
                            useSpecularBrush = true
                        )
                        .padding(vertical = Dimens.spacing4)
                ) {
                    Column {
                        SearchSortOption.entries.forEachIndexed { idx, opt ->
                            val isPicked = opt == selectedSort
                            val optLabel = stringResource(opt.labelRes)
                            val sortByOptDesc = stringResource(R.string.search_sort_by_a11y, optLabel)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Dimens.minTouchTarget)
                                    .tvFocusable(shape = ShapeS)
                                    .pressable(
                                        role = Role.RadioButton,
                                        onClickLabel = sortByOptDesc,
                                        onClick = {
                                            onSelectSort(opt)
                                            onDismiss()
                                        }
                                    )
                                    .padding(horizontal = Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = optLabel,
                                    style = AppTypography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (isPicked) FontWeight.Medium else FontWeight.Normal,
                                        color = if (isPicked) TextPrimary else SearchTokens.TextMuted
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isPicked) {
                                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = stringResource(R.string.onboarding_selected_desc),
                                        tint = TextPrimary,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                }
                            }

                            if (idx < SearchSortOption.entries.lastIndex) {
                                SearchHairlineDivider(
                                    modifier = Modifier.padding(horizontal = Dimens.spacing12)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchEmptyStateCard(
    title: String,
    hint: String,
    isLargeTitle: Boolean,
    showClearFilters: Boolean,
    showWiderCatalog: Boolean,
    showRecommender: Boolean,
    showTrendingHeader: Boolean,
    searchHazeState: HazeState,
    onClearFilters: () -> Unit,
    onExpandDeeper: () -> Unit,
    onJumpToAiRecommender: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (isLargeTitle) Dimens.spacing24 else Dimens.spacing32),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = if (isLargeTitle) {
                AppTypography.titleMedium.copy(fontWeight = FontWeight.Medium, color = TextPrimary)
            } else {
                AppTypography.titleSmall.copy(fontWeight = FontWeight.Medium, fontSize = 17.sp, color = TextPrimary)
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.spacing8))

        Text(
            text = hint,
            style = AppTypography.bodyMedium.copy(fontSize = 13.sp, color = SearchTokens.TextMuted)
        )

        if (showClearFilters) {
            val clearFiltersLabel = stringResource(R.string.search_clear_filters)
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Box(
                modifier = Modifier
                    .heightIn(min = Dimens.minTouchTarget)
                    .searchGlassSurface(
                        shape = ShapeM,
                        hazeState = searchHazeState
                    )
                    .tvFocusable(shape = ShapeM)
                    .pressable(
                        role = Role.Button,
                        onClickLabel = clearFiltersLabel,
                        onClick = onClearFilters
                    )
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = clearFiltersLabel,
                    style = AppTypography.labelLarge.copy(fontSize = 13.sp, color = TextPrimary)
                )
            }
        }

        if (showWiderCatalog) {
            val widerLabel = stringResource(R.string.search_wider_catalog)
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Box(
                modifier = Modifier
                    .heightIn(min = Dimens.minTouchTarget)
                    .searchGlassSurface(
                        shape = ShapeM,
                        hazeState = searchHazeState
                    )
                    .tvFocusable(shape = ShapeM)
                    .pressable(
                        role = Role.Button,
                        onClickLabel = widerLabel,
                        onClick = onExpandDeeper
                    )
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = widerLabel,
                    style = AppTypography.labelLarge.copy(fontSize = 13.sp, color = TextPrimary)
                )
            }
        }

        if (showRecommender) {
            Spacer(modifier = Modifier.height(Dimens.spacing12))
            AskAiRecommenderGlassButton(
                hazeState = searchHazeState,
                onClick = onJumpToAiRecommender
            )
        }

        if (showTrendingHeader) {
            Spacer(modifier = Modifier.height(Dimens.spacing32))
            Text(
                text = stringResource(R.string.search_trending_today),
                style = SearchTokens.SectionLabel,
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            SearchHairlineDivider()
        }
    }
}

@Composable
private fun SearchErrorStateCard(
    error: UserError,
    searchHazeState: HazeState,
    onRetry: () -> Unit,
) {
    val errLabel = when (error) {
        UserError.Offline -> stringResource(R.string.search_error_offline)
        UserError.Timeout -> stringResource(R.string.search_error_timeout)
        UserError.NoSources -> stringResource(R.string.search_error_no_sources)
        else -> stringResource(R.string.search_error_load_failed)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spacing48),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = errLabel,
            style = AppTypography.titleMedium.copy(fontWeight = FontWeight.Medium, color = TextPrimary)
        )

        Spacer(modifier = Modifier.height(Dimens.spacing16))

        val tryAgainLabel = stringResource(R.string.search_try_again)
        Box(
            modifier = Modifier
                .heightIn(min = Dimens.minTouchTarget)
                .searchGlassSurface(
                    shape = ShapeM,
                    hazeState = searchHazeState
                )
                .tvFocusable(shape = ShapeM)
                .pressable(
                    role = Role.Button,
                    onClickLabel = tryAgainLabel,
                    onClick = onRetry
                )
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = tryAgainLabel,
                style = AppTypography.labelLarge.copy(fontSize = 13.sp, color = TextPrimary)
            )
        }
    }
}

@Composable
private fun SearchSubmitActionRow(
    queryText: String,
    hazeState: HazeState?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val searchSubmitA11y = stringResource(R.string.search_submit_a11y, queryText)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .searchGlassSurface(
                shape = ShapeM,
                hazeState = hazeState
            )
            .tvFocusable(shape = ShapeM)
            .pressable(
                role = Role.Button,
                onClickLabel = searchSubmitA11y,
                onClick = onClick
            )
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(Dimens.iconS)
        )
        Text(
            text = stringResource(R.string.search_submit_row, queryText),
            style = AppTypography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                color = TextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.search_enter_key),
            style = AppTypography.bodySmall.copy(color = SearchTokens.TextMuted),
            maxLines = 1
        )
    }
}

@Composable
private fun AskAiRecommenderGlassButton(
    hazeState: HazeState?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(R.string.search_ask_ai_button)
    Row(
        modifier = modifier
            .heightIn(min = Dimens.minTouchTarget)
            .searchGlassSurface(
                shape = ShapeM,
                hazeState = hazeState
            )
            .tvFocusable(shape = ShapeM)
            .pressable(
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = AppTypography.labelLarge.copy(fontSize = 13.sp, color = TextPrimary),
            maxLines = 1
        )
    }
}
