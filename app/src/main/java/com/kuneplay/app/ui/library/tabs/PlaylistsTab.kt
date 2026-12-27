package com.kuneplay.app.ui.library.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kuneplay.app.R
import com.kuneplay.app.data.repository.Playlist
import com.kuneplay.app.ui.components.EuthopiarGlassDialog
import com.kuneplay.app.ui.library.LibraryColors
import com.kuneplay.app.ui.library.LibraryTypography
import com.kuneplay.app.ui.library.components.CreatePlaylistDialog
import com.kuneplay.app.ui.library.components.LibraryGlassIconTile
import com.kuneplay.app.ui.library.components.LibraryGlassOverflowButton
import com.kuneplay.app.ui.library.components.LibraryGlassPill
import com.kuneplay.app.ui.library.components.PlaylistMosaic
import com.kuneplay.app.ui.library.sanitizeTitle
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalNavigationLayout
import com.kuneplay.app.ui.theme.LocalWindowDimensions
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.gpuStaggeredEntrance
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberAdaptiveHorizontalPadding
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

@Composable
fun PlaylistsTab(
    playlists: List<Playlist>,
    onSelectPlaylist: (Playlist) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    gridState: LazyGridState,
    onDeletePlaylist: ((String) -> Unit)? = null,
    onRenamePlaylist: ((String, String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    val revealedKeys = remember { mutableSetOf<Any>() }

    if (playlistToRename != null && onRenamePlaylist != null) {
        val target = playlistToRename!!
        CreatePlaylistDialog(
            onDismiss = { playlistToRename = null },
            onConfirm = { newTitle ->
                playlistToRename = null
                onRenamePlaylist(target.id, newTitle)
            },
            existingPlaylists = playlists.filter { it.id != target.id && !it.isSystem },
            hazeState = hazeState,
            initialTitle = sanitizeTitle(target.title),
            isRename = true
        )
    }

    if (playlistToDelete != null) {
        val target = playlistToDelete!!
        EuthopiarGlassDialog(
            onDismissRequest = { playlistToDelete = null },
            title = stringResource(R.string.library_delete_playlist_title),
            message = stringResource(R.string.library_delete_playlist_message, sanitizeTitle(target.title)),
            confirmText = stringResource(R.string.library_action_delete),
            dismissText = stringResource(R.string.action_cancel),
            icon = Icons.Outlined.DeleteOutline,
            isDestructive = true,
            hazeState = hazeState,
            onConfirm = {
                val id = target.id
                playlistToDelete = null
                onDeletePlaylist?.invoke(id)
            },
            onDismiss = { playlistToDelete = null }
        )
    }

    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current
    val gridColumns = windowDimensions.posterGridColumns(
        minItemWidth = 165.dp,
        gap = Dimens.spacing16,
        minCols = 2,
        maxCols = 5,
        reservedStartDp = navLayout.sideRailStartClearance
    )

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(gridColumns),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        contentPadding = rememberAdaptiveHorizontalPadding(
            baseStart = windowDimensions.horizontalMargin,
            baseEnd = windowDimensions.horizontalMargin,
            top = Dimens.spacing12,
            bottom = navLayout.recommendedBottomContentPadding
        ),
        modifier = modifier.fillMaxSize()
    ) {
        if (playlists.isEmpty()) {
            item(
                key = "empty_playlists_state",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing48, horizontal = Dimens.spacing24),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LibraryGlassIconTile(
                        icon = Icons.Outlined.VideoLibrary,
                        contentDescription = null,
                        size = Dimens.spacing48,
                        radius = 16.dp,
                        iconSize = Dimens.iconL,
                        hazeState = hazeState
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                    Text(
                        text = stringResource(R.string.library_playlists_empty_title),
                        style = LibraryTypography.title15,
                        color = LibraryColors.TextWhite
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Text(
                        text = stringResource(R.string.library_playlists_empty_subtitle),
                        style = LibraryTypography.metadata11,
                        color = EuthopiarColors.TextWhite54,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = Dimens.spacing24)
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing20))
                    LibraryGlassPill(
                        text = stringResource(R.string.library_create_playlist),
                        icon = Icons.Outlined.Add,
                        isPrimary = true,
                        onClick = onCreatePlaylistClick,
                        hazeState = hazeState
                    )
                }
            }
        }

        itemsIndexed(
            items = playlists,
            key = { _, pl -> "playlist_${pl.id}" }
        ) { index, playlist ->
            StaggeredPlaylistTile(
                index = index,
                playlist = playlist,
                revealedKeys = revealedKeys,
                hazeState = hazeState,
                onClick = { onSelectPlaylist(playlist) },
                onLongClick = if (!playlist.isSystem && onDeletePlaylist != null) {
                    { playlistToDelete = playlist }
                } else null,
                onRenameClick = if (!playlist.isSystem && onRenamePlaylist != null) {
                    { playlistToRename = playlist }
                } else null,
                onDeleteClick = if (!playlist.isSystem && onDeletePlaylist != null) {
                    { playlistToDelete = playlist }
                } else null
            )
        }

        if (playlists.isNotEmpty()) {
            item(key = "new_playlist_tile") {
                NewPlaylistTile(
                    onClick = onCreatePlaylistClick,
                    hazeState = null
                )
            }
        }
    }
}

/**
 * Uniform Square Playlist tile:
 * - Square cover with 16dp radius and 0.5dp hairline border (clean artwork, no redundant badge duplicate)
 * - 2x2 collage of first 4 posters
 * - Title 15sp Medium white
 * - Subline 12sp tabular muted white
 */
@Composable
private fun StaggeredPlaylistTile(
    index: Int,
    playlist: Playlist,
    revealedKeys: MutableSet<Any>,
    hazeState: HazeState?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onRenameClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null
) {
    val posters = remember(playlist.items) {
        playlist.items.mapNotNull { it.posterUrl ?: it.backdropUrl }.take(4)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .gpuStaggeredEntrance(
                key = "pl_${playlist.id}",
                index = index,
                revealedKeys = revealedKeys
            )
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(ShapeCard)
                .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeCard)
                .background(LibraryColors.Surface)
        ) {
            PlaylistMosaic(
                posters = posters,
                cornerRadius = 0.dp,
                overlayAlpha = 0.28f,
                modifier = Modifier.fillMaxSize()
            )

            if (onRenameClick != null || onDeleteClick != null) {
                var showMenu by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(Dimens.spacing4)
                ) {
                    LibraryGlassOverflowButton(
                        onClick = { showMenu = true },
                        hazeState = hazeState
                    )
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        if (onRenameClick != null) {
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = null,
                                            tint = EuthopiarColors.TextWhite82,
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                                        Text(
                                            text = stringResource(R.string.library_playlist_action_rename),
                                            style = LibraryTypography.metadata11,
                                            color = EuthopiarColors.TextWhite96
                                        )
                                    }
                                },
                                onClick = {
                                    showMenu = false
                                    onRenameClick()
                                }
                            )
                        }
                        if (onDeleteClick != null) {
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = EuthopiarColors.DestructiveText,
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                                        Text(
                                            text = stringResource(R.string.library_playlist_action_delete),
                                            style = LibraryTypography.metadata11,
                                            color = EuthopiarColors.DestructiveText
                                        )
                                    }
                                },
                                onClick = {
                                    showMenu = false
                                    onDeleteClick()
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(Dimens.spacing8))

        Text(
            text = sanitizeTitle(playlist.title),
            style = LibraryTypography.title15,
            color = LibraryColors.TextWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.spacing2))

        val countLabel = if (playlist.items.size == 1) {
            stringResource(R.string.library_titles_one)
        } else {
            stringResource(R.string.library_titles_many, playlist.items.size)
        }
        Text(
            text = countLabel,
            style = LibraryTypography.rowSubline.copy(color = EuthopiarColors.TextWhite54).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Trailing "New playlist" tile with dashed 0.5dp hairline border.
 */
@Composable
private fun NewPlaylistTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val createPlaylistLabel = stringResource(R.string.library_new_playlist_desc)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClickLabel = createPlaylistLabel,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(ShapeCard)
                .background(Color.White.copy(alpha = 0.05f))
                .drawBehind {
                    val strokeWidth = EuthopiarGlassTokens.HairlineWidth.toPx()
                    val cornerRadiusPx = 16.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.25f),
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        ),
                        cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            LibraryGlassIconTile(
                icon = Icons.Outlined.Add,
                contentDescription = null,
                size = Dimens.spacing40,
                radius = 12.dp,
                iconSize = Dimens.iconM,
                hazeState = hazeState
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacing8))

        Text(
            text = stringResource(R.string.library_new_playlist),
            style = LibraryTypography.title15,
            color = LibraryColors.TextWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.spacing2))

        Text(
            text = stringResource(R.string.library_create_collection),
            style = LibraryTypography.rowSubline.copy(color = EuthopiarColors.TextWhite54),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
