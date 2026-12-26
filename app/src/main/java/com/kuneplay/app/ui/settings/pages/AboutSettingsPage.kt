package com.kuneplay.app.ui.settings.pages

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.R
import com.kuneplay.app.data.common.DonationConfig
import com.kuneplay.app.data.update.AppUpdateConfig
import com.kuneplay.app.ui.settings.components.*
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers

/**
 * Redesigned "About Euthopiar" Settings Screen.
 *
 * Strict High-Fidelity Design Specifications:
 * - Editorial Top Bar with 40x40dp glass back button & crossfading collapsed title.
 * - Bold 32sp Medium headline ("About Euthopiar").
 * - Hero Brand Block: 52x52dp glass emblem with 24dp pure white outline heart,
 *   EUTHOPIAR brand typography, and dynamic version glass chip.
 * - Open hairline-divided sections (COMMUNITY & SOURCE, ENGINE & BUILD STACK) with zero boxed cards.
 * - Non-colliding right-side glass chips ("Media3", "Compose", "Multi-device") with min 16dp spacing.
 * - Pure monochrome aesthetics, 98% (0.98x) tactile press scale, and accessibility font scaling.
 */
@Composable
fun AboutSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToUpdates: (() -> Unit)? = null,
    onNavigateToSupporters: (() -> Unit)? = null,
    onNavigateToHelpFeedback: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showSupportSheet by remember { mutableStateOf(false) }

    val versionName = remember(context) {
        try {
            val name = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
            "v$name (Production)"
        } catch (_: Exception) {
            "v1.0.0 (Production)"
        }
    }

    fun openUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }

    SettingsScaffold(
        title = stringResource(id = R.string.settings_page_about_title),
        onBack = onBack,
        modifier = modifier,
        overlay = { hazeState ->
            if (DonationConfig.DONATIONS_ENABLED && showSupportSheet) {
                SupportEuthopiarSheet(
                    onDismiss = { showSupportSheet = false },
                    hazeState = hazeState
                )
            }
        }
    ) { hazeState ->

        // Hero Brand Block
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 22.dp)
                .drawBehind {
                    // 0.5dp white 14% hairline divider along the bottom edge
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
        ) {
            // Emblem Tile + Brand Title Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // 52x52dp Glass Emblem Tile
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .settingsGlass(
                            shape = RoundedCornerShape(SettingsTokens.RadiusTileEmblem),
                            hazeState = hazeState,
                            blurRadius = 18.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.kuneplay_mark_transparent),
                        contentDescription = stringResource(id = R.string.app_name),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Brand Title Column
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(id = R.string.app_name),
                        style = AppTypography.titleLarge.copy(
                            fontWeight = FontWeight.Medium,
                            color = EuthopiarColors.TextWhite96
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "STREAMING",
                        style = AppTypography.bodySmall.copy(
                            color = EuthopiarColors.TextWhite54
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            // Metadata Chips Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsMetadataChip(
                    text = versionName,
                    hazeState = hazeState
                )
                SettingsMetadataChip(
                    text = "Build 2026.10",
                    hazeState = hazeState
                )
            }
        }

        // Section 1: Community & Source
        OpenSettingsSectionHeader(title = "Aplikasi & Lisensi")

        if (DonationConfig.DONATIONS_ENABLED) {
            OpenSettingsRow(
                title = "Support Euthopiar",
                subtitle = "Support via Ko-fi, Buy Me a Coffee, or GitHub Sponsors to keep Euthopiar free",
                onClick = { showSupportSheet = true },
                trailingContent = {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }

        if (DonationConfig.DONATIONS_ENABLED && onNavigateToHelpFeedback != null) {
            OpenSettingsRow(
                title = "Help & Feedback",
                subtitle = "Report bugs, suggest features, open private tickets & manage crash logs",
                onClick = onNavigateToHelpFeedback,
                trailingContent = {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }

        if (DonationConfig.DONATIONS_ENABLED && onNavigateToSupporters != null) {
            OpenSettingsRow(
                title = "Supporters Wall",
                subtitle = "Members and donators supporting Euthopiar",
                onClick = onNavigateToSupporters,
                trailingContent = {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }

        OpenSettingsRow(
            title = "Pembaruan Aplikasi",
            subtitle = "Periksa versi terbaru dan lihat catatan perubahan",
            onClick = { onNavigateToUpdates?.invoke() },
            trailingContent = {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = SettingsTokens.TextWhite42,
                    modifier = Modifier.size(16.dp)
                )
            }
        )

        if (DonationConfig.DONATIONS_ENABLED) {
            OpenSettingsRow(
                title = "GitHub Repository",
                subtitle = "Source code, issue tracking & release notes",
                onClick = { openUrl(AppUpdateConfig.GITHUB_REPO_URL) },
                trailingContent = {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }

        OpenSettingsRow(
            title = "Lisensi Sumber Terbuka",
            subtitle = "ExoPlayer, Jetpack Compose, Coil, Haze, Material3",
            onClick = { showLicensesDialog = true },
            trailingContent = {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = SettingsTokens.TextWhite42,
                    modifier = Modifier.size(16.dp)
                )
            }
        )

        OpenSettingsRow(
            title = "Arsitektur Privasi",
            subtitle = "Tanpa pelacakan, kunci terenkripsi lokal, tanpa log terpusat",
            onClick = { showPrivacyDialog = true },
            trailingContent = {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = SettingsTokens.TextWhite42,
                    modifier = Modifier.size(16.dp)
                )
            }
        )

        // Section 2: Engine & Build Stack
        OpenSettingsSectionHeader(title = "Mesin & Teknologi")

        OpenSettingsRow(
            title = "Mesin Media",
            subtitle = "Media3 ExoPlayer v1.5 dengan akselerasi GPU perangkat keras",
            trailingContent = {
                SettingsMetadataChip(
                    text = "Media3",
                    hazeState = hazeState
                )
            }
        )

        OpenSettingsRow(
            title = "Antarmuka",
            subtitle = "100% Kotlin Jetpack Compose Material3 dengan animasi halus",
            trailingContent = {
                SettingsMetadataChip(
                    text = "Compose",
                    hazeState = hazeState
                )
            }
        )

        OpenSettingsRow(
            title = "Platform",
            subtitle = "Responsif untuk ponsel, tablet, perangkat lipat, dan Android TV",
            trailingContent = {
                SettingsMetadataChip(
                    text = "Multi-perangkat",
                    hazeState = hazeState
                )
            }
        )

        // Section 3: Atribusi Data (TMDB)
        OpenSettingsSectionHeader(title = "Atribusi Data")

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.spacing12)
                .clip(ShapeM)
                .background(EuthopiarColors.SurfaceLow.copy(alpha = 0.72f))
                .border(
                    width = Dimens.HairlineWidth,
                    color = EuthopiarColors.HairlineBorder,
                    shape = ShapeM
                )
                .padding(Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_tmdb_logo),
                contentDescription = stringResource(id = R.string.tmdb_logo_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(74.dp)
                    .height(32.dp)
            )
            Text(
                text = stringResource(id = R.string.tmdb_attribution_notice),
                style = AppTypography.bodySmall.copy(
                    color = EuthopiarColors.TextWhite72
                ),
                modifier = Modifier.weight(1f)
            )
        }

        // In-App Open-Source Licenses Glass Dialog
        if (showLicensesDialog) {
            AboutGlassInfoDialog(
                icon = Icons.Outlined.Description,
                title = "Lisensi Sumber Terbuka",
                subtitle = "Pustaka Pihak Ketiga & Pemberitahuan",
                intro = "Dibangun menggunakan perangkat lunak sumber terbuka berlisensi Apache 2.0 dan MIT:",
                items = listOf(
                    "TMDB API" to stringResource(id = R.string.tmdb_attribution_notice),
                    "Jetpack Compose & Material 3" to "Google LLC — Apache License 2.0",
                    "Media3 ExoPlayer v1.5" to "Google LLC — Apache License 2.0",
                    "Haze Glass Blur Library" to "Chris Banes — Apache License 2.0",
                    "Coil 3 Async Image Loader" to "Coil Contributors — Apache License 2.0",
                    "KotlinX Coroutines & Serialization" to "JetBrains s.r.o. — Apache License 2.0",
                    "OkHttp HTTP/3 Client" to "Square, Inc. — Apache License 2.0"
                ),
                secondaryActionText = if (DonationConfig.DONATIONS_ENABLED) "View on GitHub" else null,
                onSecondaryAction = if (DonationConfig.DONATIONS_ENABLED) {
                    {
                        try {
                            openUrl("${AppUpdateConfig.GITHUB_REPO_URL}/blob/main/LICENSE")
                        } catch (_: Exception) {}
                    }
                } else null,
                primaryActionText = "Tutup",
                onDismiss = { showLicensesDialog = false },
                reduceMotion = reduceMotion
            )
        }

        // In-App Privacy Architecture Glass Dialog
        if (showPrivacyDialog) {
            AboutGlassInfoDialog(
                icon = Icons.Outlined.Security,
                title = "Arsitektur Privasi",
                subtitle = "Tanpa pelacakan & penyimpanan lokal",
                intro = "Dirancang dengan isolasi data lokal terlebih dahulu:",
                items = listOf(
                    "Tanpa Telemetri" to "Tidak ada SDK pelacak, analitik, maupun log crash terpusat.",
                    "Basis Data Lokal" to "Riwayat tontonan, bookmark, dan daftar putar tetap di perangkat Anda.",
                    "Autentikasi Langsung" to "Kredensial terhubung langsung ke Trakt, Simkl, dan Debrid melalui HTTPS.",
                    "Penyimpanan Terisolasi" to "Kunci API dan preferensi disimpan di DataStore terpisah pada perangkat."
                ),
                secondaryActionText = if (DonationConfig.DONATIONS_ENABLED) "Read PRIVACY.md" else null,
                onSecondaryAction = if (DonationConfig.DONATIONS_ENABLED) {
                    {
                        try {
                            openUrl("${AppUpdateConfig.GITHUB_REPO_URL}/blob/main/PRIVACY.md")
                        } catch (_: Exception) {}
                    }
                } else null,
                primaryActionText = "Mengerti",
                onDismiss = { showPrivacyDialog = false },
                reduceMotion = reduceMotion
            )
        }
    }
}

@Composable
private fun AboutGlassInfoDialog(
    icon: ImageVector,
    title: String,
    subtitle: String,
    intro: String,
    items: List<Pair<String, String>>,
    secondaryActionText: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    primaryActionText: String,
    onDismiss: () -> Unit,
    reduceMotion: Boolean
) {
    val isAmoled = LocalAmoledMode.current
    val windowDims = rememberWindowDimensions()
    var dialogVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { dialogVisible = true }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (dialogVisible) EuthopiarGlassTokens.ScrimAlpha else 0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter),
        label = "aboutDialogScrim"
    )
    val cardScale by animateFloatAsState(
        targetValue = if (dialogVisible) 1f else EuthopiarMotionTokens.DialogInitialScale,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringDialogScale,
        label = "aboutDialogScale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (dialogVisible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter),
        label = "aboutDialogAlpha"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyWindowBlurEffect()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = Dimens.spacing24),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = Dimens.maxDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = windowDims.dialogMaxHeight())
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .euthopiarGlassCard(shape = ShapeDialog, isAmoled = isAmoled)
                    .padding(Dimens.spacing24)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing16)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.spacing40)
                                .clip(ShapeM)
                                .background(EuthopiarColors.SurfaceLow)
                                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeM),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = EuthopiarColors.TextWhite96,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = AppGlassTypography.sectionTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing2))
                            Text(
                                text = subtitle,
                                style = AppGlassTypography.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = intro,
                        style = AppTypography.bodySmall.copy(color = EuthopiarColors.TextWhite72)
                    )

                    Column(modifier = Modifier.fillMaxWidth()) {
                        items.forEachIndexed { index, (heading, desc) ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Dimens.spacing8),
                                verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                            ) {
                                Text(
                                    text = heading,
                                    style = AppTypography.bodySmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        color = EuthopiarColors.TextWhite96
                                    ).tabularNumbers()
                                )
                                Text(
                                    text = desc,
                                    style = AppTypography.labelSmall.copy(
                                        color = EuthopiarColors.TextWhite54
                                    )
                                )
                            }
                            if (index < items.lastIndex) {
                                HorizontalDivider(
                                    thickness = Dimens.HairlineWidth,
                                    color = EuthopiarColors.HairlineDividerSubtle
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (secondaryActionText != null && onSecondaryAction != null) {
                            SettingsPillButton(
                                text = secondaryActionText,
                                isSolidWhite = false,
                                onClick = onSecondaryAction
                            )
                        }

                        SettingsPillButton(
                            text = primaryActionText,
                            isSolidWhite = true,
                            onClick = onDismiss
                        )
                    }
                }
            }
        }
    }
}
