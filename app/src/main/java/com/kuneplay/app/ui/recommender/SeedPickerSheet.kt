package com.kuneplay.app.ui.recommender

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.recommender.SeedMediaItem
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

/**
 * Authentic Liquid / Frosted Glass movie/show reference picker ("Similar to…")
 * backed by live TMDB search and the active profile's library.
 */
@Composable
fun SeedPickerSheet(
    query: String,
    searchResults: List<SeedMediaItem>,
    isSearching: Boolean,
    selectedSeeds: List<SeedMediaItem>,
    historySuggestions: List<SeedMediaItem>,
    onQueryChange: (String) -> Unit,
    onAddSeed: (SeedMediaItem) -> Unit,
    onRemoveSeed: (String) -> Unit,
    onDismiss: () -> Unit,
    inlineHazeState: HazeState? = null,
    useInlineOverlay: Boolean = inlineHazeState != null
) {
    val selectedIds = remember(selectedSeeds) { selectedSeeds.map { it.id }.toSet() }
    val selectedTitles = remember(selectedSeeds) { selectedSeeds.map { it.title.trim().lowercase() }.toSet() }

    RecommenderAdaptiveSheet(
        onDismiss = onDismiss,
        inlineHazeState = inlineHazeState,
        useInlineOverlay = useInlineOverlay,
        scrollable = false,
        contentPadding = PaddingValues(Dimens.spacing20)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing16)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Similar to…",
                        style = AppTypography.titleMedium.copy(color = EuthopiarColors.TextWhite96)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Pick up to 3 titles (${selectedSeeds.size}/3)",
                        style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite54).tabularNumbers()
                    )
                }

                RecommenderGlassIconTile(
                    onClick = onDismiss,
                    hazeState = null,
                    size = 38.dp,
                    cornerRadius = 11.dp,
                    onClickLabel = "Done"
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Done",
                        tint = EuthopiarColors.TextWhite88,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(ShapeM)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(Dimens.HairlineWidth, EuthopiarColors.HairlineDivider, ShapeM)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite54,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search movies, series, anime…",
                            style = AppTypography.bodyMedium.copy(color = EuthopiarColors.TextWhite45)
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = AppTypography.bodyMedium.copy(color = EuthopiarColors.TextWhite96),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isSearching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 1.8.dp,
                        color = EuthopiarColors.TextWhite72
                    )
                } else if (query.isNotEmpty()) {
                    RecommenderGlassIconTile(
                        onClick = { onQueryChange("") },
                        hazeState = null,
                        size = 28.dp,
                        cornerRadius = 8.dp,
                        onClickLabel = "Clear"
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear",
                            tint = EuthopiarColors.TextWhite72,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Always show chosen titles pinned at top so searched seeds are NEVER trapped!
            if (selectedSeeds.isNotEmpty()) {
                val itemShape = RoundedCornerShape(10.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    selectedSeeds.forEach { seed ->
                        Row(
                            modifier = Modifier
                                .clip(itemShape)
                                .background(Color.White.copy(alpha = 0.11f))
                                .border(Dimens.HairlineWidth, Color.White.copy(alpha = 0.24f), itemShape)
                                .adaptiveGlassPressable(
                                    liquidSwellScale = 1.03f,
                                    frostedScaleDown = 0.96f,
                                    role = Role.Button,
                                    onClickLabel = "Remove ${seed.title}",
                                    onClick = { onRemoveSeed(seed.id) }
                                )
                                .padding(start = 6.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 18.dp, height = 25.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                            ) {
                                if (!seed.posterUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(seed.posterUrl)
                                            .size(64, 92)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                            }
                            Text(
                                text = seed.title,
                                style = AppTypography.labelSmall.copy(
                                    fontSize = 12.sp,
                                    color = EuthopiarColors.TextWhite96
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 124.dp)
                            )
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Remove ${seed.title}",
                                tint = EuthopiarColors.TextWhite72,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            val showingSearch = query.trim().length >= 2
            val listItems = if (showingSearch) searchResults else historySuggestions
            val heading = if (showingSearch) {
                if (isSearching) "Searching…" else "Results"
            } else {
                "From your library"
            }

            Text(
                text = heading,
                style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite54)
            )

            if (listItems.isEmpty() && !isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing24),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showingSearch) {
                            "No matches for \"$query\""
                        } else {
                            "Search any title above to add it"
                        },
                        style = AppTypography.bodyMedium.copy(color = EuthopiarColors.TextWhite54)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 4.dp)
                ) {
                    items(
                        items = listItems,
                        key = { "${it.type.name}_${it.id}_${it.title}" }
                    ) { candidate ->
                        val isSelected = candidate.id in selectedIds ||
                            candidate.title.trim().lowercase() in selectedTitles
                        ReferenceTitleRow(
                            item = candidate,
                            isSelected = isSelected,
                            onToggle = {
                                if (isSelected) onRemoveSeed(candidate.id) else onAddSeed(candidate)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceTitleRow(
    item: SeedMediaItem,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(if (isSelected) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.04f))
            .border(
                Dimens.HairlineWidth,
                if (isSelected) Color.White.copy(alpha = 0.30f) else EuthopiarColors.HairlineDividerSubtle,
                ShapeM
            )
            .adaptiveGlassPressable(
                liquidSwellScale = 1.02f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleCard,
                role = Role.Button,
                onClickLabel = if (isSelected) "Remove ${item.title}" else "Add ${item.title}",
                onClick = onToggle
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(58.dp)
                .clip(ShapeS)
                .background(Color.White.copy(alpha = 0.06f))
        ) {
            if (!item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.posterUrl)
                        .size(100, 145)
                        .crossfade(true)
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = AppTypography.labelLarge.copy(fontSize = 14.sp, color = EuthopiarColors.TextWhite96),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val typeTag = when (item.type) {
                MediaType.TV_SERIES -> "Series"
                MediaType.ANIME -> "Anime"
                else -> "Movie"
            }
            val meta = listOfNotNull(
                typeTag,
                item.year?.toString(),
                item.rating?.takeIf { it != "0.0" }?.let { "★ $it" },
                item.sourceHint
            ).joinToString(" · ")
            Text(
                text = meta,
                style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite54).tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val badgeShape = RoundedCornerShape(9.dp)
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(badgeShape)
                .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.08f))
                .border(
                    0.5.dp,
                    if (isSelected) Color.White else Color.White.copy(alpha = 0.14f),
                    badgeShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Outlined.Check else Icons.Outlined.Add,
                contentDescription = null,
                tint = if (isSelected) Color(0xFF0A0B0E) else EuthopiarColors.TextWhite88,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
