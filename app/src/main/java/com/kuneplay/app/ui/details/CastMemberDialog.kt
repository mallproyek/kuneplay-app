package com.kuneplay.app.ui.details

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.ui.components.AppAsyncImage
import com.kuneplay.app.ui.components.formatImdbScoreValue
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.TextSecondary
import com.kuneplay.app.ui.theme.TextTertiary
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch

private class CastDialogStateHolder(var value: CastDialogState? = null)

@Composable
fun CastMemberDialog(
    state: CastDialogState,
    hazeState: HazeState?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSelectTitle: (MediaItem) -> Unit
) {
    val isVisible = state !is CastDialogState.Hidden
    val lastStateHolder = remember { CastDialogStateHolder() }
    if (state !is CastDialogState.Hidden) {
        lastStateHolder.value = state
    }
    val activeCastId = when (state) {
        is CastDialogState.Loading -> state.cast.id
        is CastDialogState.Loaded -> state.cast.id
        is CastDialogState.Unavailable -> state.cast.id
        CastDialogState.Hidden -> null
    }
    val latestCastId by rememberUpdatedState(activeCastId)

    val reduceMotion = LocalReduceMotion.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isAmoled = LocalAmoledMode.current
    val context = LocalContext.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val scope = rememberCoroutineScope()

    val enterProgress = remember { Animatable(if (isVisible && reduceMotion) 1f else 0f) }
    var isClosing by remember(activeCastId) { mutableStateOf(false) }
    var keepMounted by remember { mutableStateOf(isVisible) }

    LaunchedEffect(isVisible, activeCastId, reduceMotion) {
        if (isVisible) {
            keepMounted = true
            isClosing = false
            if (reduceMotion) {
                enterProgress.snapTo(1f)
            } else {
                enterProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = EuthopiarMotionTokens.SpringDialogScale
                )
            }
        } else if (keepMounted) {
            isClosing = true
            if (reduceMotion) {
                enterProgress.snapTo(0f)
            } else if (enterProgress.value > 0.001f) {
                enterProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(Motion.DurationExit, easing = Motion.EaseOutQuint)
                )
            }
            keepMounted = false
            isClosing = false
            lastStateHolder.value = null
        }
    }

    if (!keepMounted && !isVisible) return
    val activeState = (if (state !is CastDialogState.Hidden) state else lastStateHolder.value) ?: return
    if (activeState is CastDialogState.Hidden) return

    fun dismissWithMotion(afterDismiss: (() -> Unit)? = null) {
        if (isClosing) return
        val closingId = activeCastId
        if (reduceMotion) {
            onDismiss()
            afterDismiss?.invoke()
            return
        }
        isClosing = true
        scope.launch {
            enterProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(Motion.DurationExit, easing = Motion.EaseOutQuint)
            )
            if (latestCastId == closingId) {
                onDismiss()
                afterDismiss?.invoke()
            }
        }
    }

    BackHandler(enabled = isVisible) { dismissWithMotion() }

    val cast = when (activeState) {
        is CastDialogState.Loading -> activeState.cast
        is CastDialogState.Loaded -> activeState.cast
        is CastDialogState.Unavailable -> activeState.cast
        CastDialogState.Hidden -> return
    }
    val profile = (activeState as? CastDialogState.Loaded)?.profile
    val cardBg = if (isAmoled) Color(0xFF0A0A0D) else Color(0xFF141418)
    val portraitUrl = profile?.profileUrl ?: cast.profileUrl
    val displayName = profile?.name ?: cast.name
    val roleLine = remember(cast.character, profile?.knownForDepartment) {
        listOfNotNull(
            cast.character?.takeIf { it.isNotBlank() },
            profile?.knownForDepartment?.takeIf { it.isNotBlank() }
        ).distinctBy { it.lowercase() }.joinToString(" · ")
    }
    val lifeLine = remember(profile?.birthday, profile?.deathday, profile?.placeOfBirth) {
        val born = profile?.birthday?.take(4)
        val died = profile?.deathday?.take(4)
        val years = when {
            born != null && died != null -> "$born–$died"
            born != null -> born
            else -> null
        }
        listOfNotNull(years, profile?.placeOfBirth?.takeIf { it.isNotBlank() }).joinToString(" · ")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(90f)
            .drawBehind {
                drawRect(Color.Black.copy(alpha = 0.65f * enterProgress.value.coerceIn(0f, 1f)))
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissWithMotion() }
            )
            .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false),
        contentAlignment = Alignment.Center
    ) {
        val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null
        val cardSurfaceModifier = if (canBlur && hazeState != null) {
            Modifier
                .clip(ShapeDialog)
                .hazeEffect(state = hazeState) {
                    backgroundColor = cardBg
                    blurRadius = 24.dp
                    tints = listOf(HazeTint(cardBg.copy(alpha = 0.84f)))
                }
                .border(0.5.dp, Color.White.copy(alpha = 0.16f), ShapeDialog)
        } else {
            Modifier
                .clip(ShapeDialog)
                .background(cardBg.copy(alpha = 0.96f))
                .border(0.5.dp, Color.White.copy(alpha = 0.14f), ShapeDialog)
        }

        val fixedDialogHeight = minOf(520f, screenHeightDp * 0.76f).dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .height(fixedDialogHeight)
                .graphicsLayer {
                    val p = enterProgress.value
                    val scale = 0.95f + 0.05f * p
                    scaleX = scale
                    scaleY = scale
                    alpha = p.coerceIn(0f, 1f)
                }
                .then(cardSurfaceModifier)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { }
                )
        ) {
            // Fixed Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 14.dp, top = 20.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppAsyncImage(
                    model = portraitUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    titleForFallback = displayName,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .border(0.5.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = AppTypography.titleLarge.copy(
                            fontSize = 19.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.25).sp
                        ),
                        color = EuthopiarColors.TextWhite96,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (roleLine.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = roleLine,
                            style = AppTypography.bodySmall.copy(fontSize = 12.5.sp),
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (lifeLine.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = lifeLine,
                            style = AppTypography.labelSmall.copy(fontSize = 11.5.sp).tabularNumbers(),
                            color = TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .pressable(
                            onClick = { dismissWithMotion() },
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.details_close_cast_desc)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.details_close_cast_desc),
                            tint = EuthopiarColors.TextWhite96,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.10f)
            )

            // Scrollable body inside fixed outer height
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 16.dp, bottom = 22.dp)
            ) {
                AnimatedContent(
                    targetState = activeState,
                    contentKey = { target ->
                        when (target) {
                            is CastDialogState.Loading -> "loading_${target.cast.id}"
                            is CastDialogState.Loaded -> "loaded_${target.profile.id}"
                            is CastDialogState.Unavailable -> "unavailable_${target.cast.id}"
                            CastDialogState.Hidden -> "hidden"
                        }
                    },
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            fadeIn(tween(220, easing = Motion.EaseOutQuint)) togetherWith
                                fadeOut(tween(140, easing = Motion.EaseOutQuint))
                        }
                    },
                    label = "castDialogBodyTransition"
                ) { bodyState ->
                    when (bodyState) {
                        is CastDialogState.Loading -> {
                            CastDialogSkeleton(modifier = Modifier.padding(horizontal = 22.dp))
                        }
                        is CastDialogState.Unavailable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = stringResource(R.string.details_cast_profile_unavailable),
                                    style = AppTypography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 20.sp),
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Box(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.09f))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .pressable(onClick = onRetry, role = Role.Button)
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_retry),
                                        style = AppTypography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = EuthopiarColors.TextWhite96
                                    )
                                }
                            }
                        }
                        is CastDialogState.Loaded -> {
                            val bio = bodyState.profile.biography?.trim()
                            var isBioExpanded by remember(bodyState.profile.id) { mutableStateOf(false) }
                            var hasOverflow by remember(bodyState.profile.id) { mutableStateOf(false) }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 22.dp)
                                        .animateContentSize(
                                            animationSpec = if (reduceMotion) snap() else tween(200, easing = Motion.EaseOutQuint)
                                        )
                                ) {
                                    Text(
                                        text = bio?.takeIf { it.isNotBlank() }
                                            ?: stringResource(R.string.details_cast_bio_empty),
                                        style = AppTypography.bodyMedium.copy(
                                            fontSize = 13.5.sp,
                                            lineHeight = 20.sp
                                        ),
                                        color = if (!bio.isNullOrBlank()) Color.White.copy(alpha = 0.78f) else TextTertiary,
                                        maxLines = if (isBioExpanded) Int.MAX_VALUE else 4,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { result ->
                                            if (!isBioExpanded && result.hasVisualOverflow) {
                                                hasOverflow = true
                                            }
                                        }
                                    )
                                    if (!bio.isNullOrBlank() && (hasOverflow || isBioExpanded)) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(
                                                if (isBioExpanded) R.string.details_cast_show_less
                                                else R.string.details_cast_read_more
                                            ),
                                            style = AppTypography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = EuthopiarColors.TextWhite96,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .pressable(
                                                    onClick = { isBioExpanded = !isBioExpanded },
                                                    role = Role.Button
                                                )
                                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                        )
                                    }
                                }

                                if (bodyState.profile.knownFor.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(20.dp))
                                    Text(
                                        text = stringResource(R.string.details_cast_known_for),
                                        style = AppTypography.titleSmall.copy(
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = TextPrimary,
                                        modifier = Modifier
                                            .padding(horizontal = 22.dp)
                                            .semantics { heading() }
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 22.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(
                                            items = bodyState.profile.knownFor,
                                            key = { "${it.type.name}_${it.id}" }
                                        ) { credit ->
                                            CastCreditPosterCard(
                                                item = credit,
                                                onClick = {
                                                    dismissWithMotion { onSelectTitle(credit) }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        CastDialogState.Hidden -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun CastCreditPosterCard(
    item: MediaItem,
    onClick: () -> Unit
) {
    val posterShape = RoundedCornerShape(10.dp)
    val formattedScore = remember(item.rating) { formatImdbScoreValue(item.rating) }
    Column(
        modifier = Modifier
            .width(92.dp)
            .pressable(
                onClick = onClick,
                role = Role.Button,
                onClickLabel = item.title
            )
    ) {
        AppAsyncImage(
            model = item.posterUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            titleForFallback = item.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(posterShape)
                .border(0.5.dp, Color.White.copy(alpha = 0.12f), posterShape)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = AppTypography.labelSmall.copy(
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (item.year != null || formattedScore != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item.year?.let { year ->
                    Text(
                        text = year.toString(),
                        style = AppTypography.labelSmall.copy(fontSize = 10.5.sp).tabularNumbers(),
                        color = TextTertiary,
                        maxLines = 1
                    )
                }
                if (formattedScore != null) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_imdb_logo_badge),
                        contentDescription = "IMDb",
                        modifier = Modifier.height(10.dp),
                        contentScale = ContentScale.Fit
                    )
                    Text(
                        text = formattedScore,
                        style = AppTypography.labelSmall.copy(fontSize = 10.5.sp).tabularNumbers(),
                        color = TextTertiary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CastDialogSkeleton(modifier: Modifier = Modifier) {
    val reduceMotion = LocalReduceMotion.current
    val shimmerAlpha = if (reduceMotion) {
        0.09f
    } else {
        val transition = rememberInfiniteTransition(label = "castSkeletonPulse")
        val value by transition.animateFloat(
            initialValue = 0.06f,
            targetValue = 0.13f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "castSkeletonAlpha"
        )
        value
    }
    val blockColor = Color.White.copy(alpha = shimmerAlpha)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(blockColor)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(blockColor)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(blockColor)
        )
        Spacer(modifier = Modifier.height(22.dp))
        Box(
            modifier = Modifier
                .width(88.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(blockColor)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .width(92.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(blockColor)
                )
            }
        }
    }
}
