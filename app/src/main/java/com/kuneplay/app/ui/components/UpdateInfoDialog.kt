package com.kuneplay.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kuneplay.app.data.update.ApkDownloadState
import com.kuneplay.app.data.update.AppUpdateManager
import com.kuneplay.app.data.update.ReleaseInfo
import com.kuneplay.app.data.update.isRemoteVersionNewer
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.navigation.LocalNavbarVisible
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.HudExitEasing
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Parsed node representation of a release changelog entry.
 */
sealed interface ChangelogNode {
    data class Header(val title: String) : ChangelogNode
    data class FeatureBullet(val title: String?, val description: String) : ChangelogNode
    data class Paragraph(val text: String) : ChangelogNode
}

/**
 * Parsed changelog containing extracted release photos (1-2 images) and structured text nodes.
 */
data class ParsedChangelog(
    val photos: List<String>,
    val nodes: List<ChangelogNode>
)

/**
 * Intelligently parses raw GitHub release markdown:
 * 1. Extracts photos (markdown images, HTML img tags, standalone image URLs).
 * 2. Structures headers (## Top Features, ## What's New).
 * 3. Highlights bullet headlines (**Title:** Description) in bold with clean spacing.
 */
fun parseReleaseChangelog(rawText: String): ParsedChangelog {
    if (rawText.isBlank()) {
        return ParsedChangelog(
            photos = emptyList(),
            nodes = listOf(
                ChangelogNode.FeatureBullet(
                    title = "Bug Fixes & Improvements",
                    description = "General stability enhancements, playback optimization and performance updates."
                )
            )
        )
    }

    val imgMdRegex = Regex("""!\[.*?\]\((https?://[^\s\)]+)\)""")
    val imgHtmlRegex = Regex("""<img[^>]*src=["'](https?://[^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    val standaloneImgRegex = Regex("""^https?://[^\s]+\.(?:png|jpg|jpeg|webp|gif)(?:\?[^\s]*)?$""", RegexOption.IGNORE_CASE)

    val extractedPhotos = mutableListOf<String>()

    imgMdRegex.findAll(rawText).forEach { m ->
        extractedPhotos.add(m.groupValues[1])
    }
    imgHtmlRegex.findAll(rawText).forEach { m ->
        extractedPhotos.add(m.groupValues[1])
    }

    var cleanText = rawText
    cleanText = imgMdRegex.replace(cleanText, "")
    cleanText = imgHtmlRegex.replace(cleanText, "")

    val nodes = mutableListOf<ChangelogNode>()
    val lines = cleanText.lines()

    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isBlank()) continue

        // Check if standalone image line
        if (standaloneImgRegex.matches(trimmed)) {
            extractedPhotos.add(trimmed)
            continue
        }

        // Section header (## Top Features, ### What's New)
        if (trimmed.startsWith("#")) {
            val headerText = trimmed.trimStart('#').trim().removePrefix("**").removeSuffix("**").trim()
            if (headerText.isNotBlank()) {
                nodes.add(ChangelogNode.Header(headerText))
            }
            continue
        }

        // Bullet item
        var content = trimmed
        var isBullet = false
        val bulletPrefixes = listOf("* ", "- ", "• ", "+ ")
        for (prefix in bulletPrefixes) {
            if (content.startsWith(prefix)) {
                content = content.removePrefix(prefix).trim()
                isBullet = true
                break
            }
        }

        // Pattern 1: **Title:** Description
        val boldMatch = Regex("""^\*\*(.*?)\*\*(.*)$""").find(content)
        if (boldMatch != null) {
            val title = boldMatch.groupValues[1].trim().removeSuffix(":").trim()
            val desc = boldMatch.groupValues[2].trim().removePrefix(":").removePrefix("-").trim()
            nodes.add(ChangelogNode.FeatureBullet(title.ifBlank { null }, desc.ifBlank { content }))
            continue
        }

        // Pattern 2: Title: Description
        val colonIdx = content.indexOf(':')
        if (colonIdx in 2..45) {
            val potentialTitle = content.substring(0, colonIdx).trim().removePrefix("**").removeSuffix("**").trim()
            val potentialDesc = content.substring(colonIdx + 1).trim()
            if (!potentialTitle.startsWith("http", ignoreCase = true) && potentialDesc.isNotBlank()) {
                nodes.add(ChangelogNode.FeatureBullet(potentialTitle, potentialDesc))
                continue
            }
        }

        // Pattern 3: Title - Description
        val dashIdx = content.indexOf(" - ")
        if (dashIdx in 2..45) {
            val potentialTitle = content.substring(0, dashIdx).trim().removePrefix("**").removeSuffix("**").trim()
            val potentialDesc = content.substring(dashIdx + 3).trim()
            if (potentialDesc.isNotBlank()) {
                nodes.add(ChangelogNode.FeatureBullet(potentialTitle, potentialDesc))
                continue
            }
        }

        // Fallback: bullet or paragraph
        if (isBullet) {
            nodes.add(ChangelogNode.FeatureBullet(null, content))
        } else {
            nodes.add(ChangelogNode.Paragraph(content))
        }
    }

    if (nodes.isEmpty()) {
        nodes.add(
            ChangelogNode.FeatureBullet(
                title = "Bug Fixes & Improvements",
                description = "General stability enhancements, playback optimization and performance updates."
            )
        )
    }

    return ParsedChangelog(
        photos = extractedPhotos.distinct().take(2),
        nodes = nodes
    )
}

/**
 * Release Media Showcase for 1 or 2 photos:
 * - 1 Photo: Premium 16:9 hero preview card with frosted glass hairline border.
 * - 2 Photos: Emil Kowalski swipeable pager with fluid animated pill dot indicators.
 */
@Composable
private fun ReleasePhotoShowcase(
    photos: List<String>,
    modifier: Modifier = Modifier
) {
    if (photos.isEmpty()) return

    if (photos.size == 1) {
        // Single Hero Image Card
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(ShapeCard)
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeCard)
        ) {
            AppAsyncImage(
                model = photos.first(),
                contentDescription = "Release Preview",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    } else {
        // 2-Photo Horizontal Pager Carousel
        val pagerState = rememberPagerState(pageCount = { photos.size })
        val density = LocalDensity.current
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = Dimens.spacing2)
                        .clip(ShapeCard)
                        .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeCard)
                ) {
                    AppAsyncImage(
                        model = photos[page],
                        contentDescription = "Release Preview ${page + 1}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            // GPU Canvas pager dot indicator pills (zero per-frame relayout)
            val gapPx = with(density) { Dimens.spacing8.toPx() }
            val dotHeightPx = with(density) { 4.dp.toPx() }
            val activeWidthPx = with(density) { Dimens.spacing20.toPx() }
            val inactiveWidthPx = with(density) { 4.dp.toPx() }
            val cornerRadius = CornerRadius(dotHeightPx / 2f, dotHeightPx / 2f)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
            ) {
                val count = photos.size
                val continuousPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (count - 1).toFloat())
                var totalWidthPx = (count - 1) * gapPx
                val widths = FloatArray(count)
                val alphas = FloatArray(count)
                for (i in 0 until count) {
                    val sel = (1f - abs(i - continuousPage)).coerceIn(0f, 1f)
                    widths[i] = inactiveWidthPx + (activeWidthPx - inactiveWidthPx) * sel
                    alphas[i] = 0.28f + (1f - 0.28f) * sel
                    totalWidthPx += widths[i]
                }
                var startX = (size.width - totalWidthPx) / 2f
                for (i in 0 until count) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = alphas[i]),
                        topLeft = Offset(startX, 0f),
                        size = Size(widths[i], dotHeightPx),
                        cornerRadius = cornerRadius
                    )
                    startX += widths[i] + gapPx
                }
            }
        }
    }
}

/**
 * Modern Software Update Popup Dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpdateInfoDialog(
    release: ReleaseInfo,
    currentVersion: String,
    downloadState: ApkDownloadState,
    onDismiss: () -> Unit,
    onDownloadAndInstall: (ReleaseInfo) -> Unit,
    onTriggerInstall: (File, String) -> Unit,
    onSkipVersion: (String) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val primaryFocusRequester = remember { FocusRequester() }
    val isNewerUpdate = remember(currentVersion, release.tagName) {
        isRemoteVersionNewer(currentVersion, release.tagName)
    }

    val formattedSize = remember(release.apkSizeBytes) {
        if (release.apkSizeBytes > 0L) {
            String.format(Locale.US, "%.1f MB", release.apkSizeBytes / (1024.0 * 1024.0))
        } else null
    }

    val parsedChangelog = remember(release.changelog) {
        parseReleaseChangelog(release.changelog)
    }

    val coroutineScope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val windowDimensions = rememberWindowDimensions()
    val navbarVisible = LocalNavbarVisible.current

    DisposableEffect(Unit) {
        navbarVisible.value = false
        onDispose {
            navbarVisible.value = true
        }
    }

    val dialogProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            dialogProgress.snapTo(1f)
        } else {
            dialogProgress.animateTo(
                targetValue = 1f,
                animationSpec = EuthopiarMotionTokens.SpringDialogScale
            )
        }
        delay(60L)
        try {
            primaryFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    val dismissWithAnim: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            coroutineScope.launch {
                if (reduceMotion) {
                    onDismiss()
                } else {
                    dialogProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = Motion.DurationExit, easing = HudExitEasing)
                    )
                    onDismiss()
                }
            }
        }
    }

    BackHandler { dismissWithAnim() }

    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val animValue = dialogProgress.value
    val targetScrim = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimAlpha else EuthopiarGlassTokens.ScrimAlpha
    val scrimTint = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimTint else Color.Black
    val scrimAlpha = if (reduceMotion) targetScrim else (targetScrim * animValue).coerceIn(0f, targetScrim)
    val initialScale = if (isLiquidGlass) EuthopiarMotionTokens.LiquidDialogInitialScale else EuthopiarMotionTokens.DialogInitialScale
    val cardScale = if (reduceMotion) 1f else initialScale + (1f - initialScale) * animValue
    val cardTranslationY = if (reduceMotion) 0f else (1f - animValue) * (if (isLiquidGlass) 28f else 24f)
    val cardAlpha = if (reduceMotion) 1f else animValue.coerceIn(0f, 1f)

    val cardFill = EuthopiarGlassTokens.cardFill(isAmoled)
    val isDownloading = downloadState is ApkDownloadState.Downloading
    val isReadyToInstall = downloadState is ApkDownloadState.ReadyToInstall

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(100f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismissWithAnim
            ),
        contentAlignment = Alignment.Center
    ) {
        // Scrim backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimTint.copy(alpha = scrimAlpha))
        )

        // Modal Dialog Card wrapped with full safeDrawing insets & outer margin
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing20),
            contentAlignment = Alignment.Center
        ) {
            val maxCardHeight = (windowDimensions.heightDp * if (windowDimensions.isCompactHeight) 0.88f else 0.78f)
                .coerceAtLeast(260.dp)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        translationY = cardTranslationY
                        alpha = cardAlpha
                    }
                    .widthIn(max = if (windowDimensions.isWideViewport) 520.dp else 400.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxCardHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { /* prevent modal dismiss on card click */ }
                    )
                    .glassElevationShadow(
                        cornerRadius = EuthopiarGlassTokens.RadiusDialog,
                        elevationAlpha = if (isLiquidGlass) 0.36f else 0.22f,
                        ambientBlur = 20.dp,
                        ambientDrop = 10.dp
                    )
                    .euthopiarGlassCard(
                        shape = ShapeDialog,
                        hazeState = hazeState,
                        isAmoled = isAmoled,
                        useSpecularBrush = true
                    )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Header Block
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing16),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Software Update",
                            style = AppGlassTypography.sheetTitle,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing4))

                        val subtitleText = buildString {
                            if (isNewerUpdate) {
                                append("Kuneplay ${release.versionName} tersedia untuk diunduh.")
                            } else {
                                append("Kuneplay ${release.tagName}")
                            }
                            if (formattedSize != null) {
                                append(" · $formattedSize")
                            }
                        }

                        Text(
                            text = subtitleText,
                            style = AppGlassTypography.sheetSubtitle.tabularNumbers(),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Subtle Hairline Divider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.HairlineWidth)
                            .background(EuthopiarColors.HairlineDivider)
                    )

                    // Scrollable Changelog Body (properly bounded above the action dock)
                    UpdateInfoChangelogBody(
                        parsedChangelog = parsedChangelog,
                        scrollState = scrollState,
                        modifier = Modifier.weight(1f, fill = false),
                    )

                    // Hairline Divider separating changelog from action dock
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.HairlineWidth)
                            .background(EuthopiarColors.HairlineDivider)
                    )

                    // Non-overlapping Bottom Action Dock
                    UpdateInfoActionDock(
                        release = release,
                        isNewerUpdate = isNewerUpdate,
                        downloadState = downloadState,
                        isDownloading = isDownloading,
                        isReadyToInstall = isReadyToInstall,
                        isLiquidGlass = isLiquidGlass,
                        cardFill = cardFill,
                        primaryFocusRequester = primaryFocusRequester,
                        onDownloadAndInstall = onDownloadAndInstall,
                        onTriggerInstall = onTriggerInstall,
                        onSkipVersion = onSkipVersion,
                        onDismissWithAnim = dismissWithAnim,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateInfoChangelogBody(
    parsedChangelog: ParsedChangelog,
    scrollState: androidx.compose.foundation.ScrollState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing16)
    ) {
        if (parsedChangelog.photos.isNotEmpty()) {
            ReleasePhotoShowcase(
                photos = parsedChangelog.photos,
                modifier = Modifier.padding(bottom = Dimens.spacing12)
            )
        }

        parsedChangelog.nodes.forEach { node ->
            when (node) {
                is ChangelogNode.Header -> {
                    Text(
                        text = node.title,
                        style = AppGlassTypography.sectionTitle,
                        modifier = Modifier.padding(top = Dimens.spacing12, bottom = Dimens.spacing8)
                    )
                }
                is ChangelogNode.FeatureBullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Dimens.spacing4),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = AppTypography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EuthopiarColors.TextWhite72,
                            modifier = Modifier.padding(end = Dimens.spacing8)
                        )
                        val annotated = buildAnnotatedString {
                            if (!node.title.isNullOrBlank()) {
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.SemiBold,
                                        color = EuthopiarColors.TextWhite96
                                    )
                                ) {
                                    append(node.title)
                                    append(": ")
                                }
                            }
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Normal,
                                    color = EuthopiarColors.TextWhite72
                                )
                            ) {
                                append(node.description)
                            }
                        }
                        Text(
                            text = annotated,
                            style = AppGlassTypography.body
                        )
                    }
                }
                is ChangelogNode.Paragraph -> {
                    Text(
                        text = node.text,
                        style = AppGlassTypography.body,
                        modifier = Modifier.padding(vertical = Dimens.spacing4)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateInfoActionDock(
    release: ReleaseInfo,
    isNewerUpdate: Boolean,
    downloadState: ApkDownloadState,
    isDownloading: Boolean,
    isReadyToInstall: Boolean,
    isLiquidGlass: Boolean,
    cardFill: Color,
    primaryFocusRequester: FocusRequester,
    onDownloadAndInstall: (ReleaseInfo) -> Unit,
    onTriggerInstall: (File, String) -> Unit,
    onSkipVersion: (String) -> Unit,
    onDismissWithAnim: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isLiquidGlass) Color.Black.copy(alpha = 0.16f)
                else cardFill.copy(alpha = 0.36f)
            )
            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing16),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (downloadState is ApkDownloadState.Downloading) {
            val percent = (downloadState.progressFraction * 100).toInt()
            val curMb = downloadState.downloadedBytes / (1024.0 * 1024.0)
            val totMb = downloadState.totalBytes / (1024.0 * 1024.0)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Dimens.spacing8),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Downloading update: $percent%",
                    style = AppTypography.labelMedium.tabularNumbers(),
                    color = EuthopiarColors.TextWhite82,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (downloadState.totalBytes > 0L) {
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    Text(
                        text = String.format(Locale.US, "%.1f / %.1f MB", curMb, totMb),
                        style = AppTypography.labelSmall.tabularNumbers(),
                        color = EuthopiarColors.TextWhite54,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            LinearProgressIndicator(
                progress = { downloadState.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.spacing4)
                    .clip(ShapeFull),
                color = Color.White,
                trackColor = EuthopiarColors.SurfaceSelected
            )

            Spacer(modifier = Modifier.height(Dimens.spacing12))
        }

        if (downloadState is ApkDownloadState.Error) {
            Text(
                text = "Download issue: ${downloadState.message}",
                style = AppGlassTypography.caption,
                color = EuthopiarColors.DestructiveText,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Dimens.spacing8)
            )
        }

        val primaryText = when {
            isDownloading -> "Downloading update"
            isReadyToInstall -> "Install Update"
            release.apkDownloadUrl != null && isNewerUpdate -> "Download Now"
            release.apkDownloadUrl != null -> "Download APK"
            else -> "View on GitHub"
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.buttonHeight)
                .focusRequester(primaryFocusRequester)
                .adaptiveGlassPressable(
                    enabled = !isDownloading,
                    liquidSwellScale = 1.03f,
                    frostedScaleDown = 0.98f,
                    onClickLabel = primaryText,
                    onClick = {
                        if (isReadyToInstall) {
                            onTriggerInstall((downloadState as ApkDownloadState.ReadyToInstall).apkFile, release.htmlUrl)
                        } else {
                            onDownloadAndInstall(release)
                        }
                    }
                )
                .clip(ShapeFull)
                .background(
                    when {
                        isDownloading -> Color.White.copy(alpha = 0.50f)
                        isLiquidGlass -> Color.White.copy(alpha = 0.95f)
                        else -> Color.White
                    }
                )
                .tvFocusable(
                    shape = ShapeFull,
                    focusedScale = 1.02f,
                    focusedBorderColor = Accent,
                    enabled = !isDownloading
                )
                .padding(horizontal = Dimens.spacing16),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Dimens.iconS),
                        color = EuthopiarColors.TextDark,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                }
                Text(
                    text = primaryText,
                    style = AppGlassTypography.primaryButton,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.spacing4))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
                    .clip(ShapeS)
                    .pressable(
                        scaleDown = 0.98f,
                        onClickLabel = if (isNewerUpdate) "Remind Me Later" else "Close",
                        onClick = onDismissWithAnim
                    )
                    .tvFocusable(shape = ShapeS, focusedScale = 1.02f)
                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isNewerUpdate) "Remind Me Later" else "Close",
                    style = AppGlassTypography.secondaryButton,
                    color = EuthopiarColors.TextWhite72,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isNewerUpdate) {
                Text(
                    text = "·",
                    style = AppGlassTypography.caption,
                    color = EuthopiarColors.TextWhite42,
                    modifier = Modifier.padding(horizontal = Dimens.spacing2)
                )

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
                        .clip(ShapeS)
                        .pressable(
                            scaleDown = 0.98f,
                            onClickLabel = "Skip Version",
                            onClick = {
                                onSkipVersion(release.versionName)
                                onDismissWithAnim()
                            }
                        )
                        .tvFocusable(shape = ShapeS, focusedScale = 1.02f)
                        .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Skip Version",
                        style = AppGlassTypography.caption,
                        color = EuthopiarColors.TextWhite54,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
