package com.kuneplay.app.ui.recommender

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.data.recommender.GeminiModelOption
import com.kuneplay.app.data.recommender.GeminiVaultSnapshot
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

private const val GOOGLE_AI_STUDIO_KEY_URL = "https://aistudio.google.com/apikey"

/**
 * Authentic Euthopiar Liquid / Frosted Glass BYOK setup modal & verified live model selector.
 * Probes all modern Gemini generations (including 3.8 Flash, 4 Hydrogen, 3.x, 2.5, 2.0)
 * and surfaces every model that actually passes live verification on the user's key.
 */
@Composable
fun GeminiKeySetupSheet(
    vaultState: GeminiVaultSnapshot,
    isVerifying: Boolean,
    isRefreshingModels: Boolean,
    errorMessage: String?,
    statusBanner: String?,
    onVerifyAndSave: (String) -> Unit,
    onRefreshModels: () -> Unit,
    onSelectModel: (String) -> Unit,
    onClearKey: () -> Unit,
    onClearFeedback: () -> Unit,
    onDismiss: () -> Unit,
    inlineHazeState: HazeState? = null,
    useInlineOverlay: Boolean = inlineHazeState != null
) {
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current

    var keyInput by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var showKeyForm by remember { mutableStateOf(!vaultState.hasKey) }
    var confirmRemove by remember { mutableStateOf(false) }

    RecommenderAdaptiveSheet(
        onDismiss = onDismiss,
        inlineHazeState = inlineHazeState,
        useInlineOverlay = useInlineOverlay
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing20)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Google AI Studio Key",
                        style = AppTypography.titleMedium.copy(
                            fontSize = 19.sp,
                            color = EuthopiarColors.TextWhite96
                        )
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = if (vaultState.hasKey) {
                            "Key ${vaultState.maskedKey} saved on this phone"
                        } else {
                            "Free with any Google account · No card needed"
                        },
                        style = AppTypography.bodyMedium.copy(
                            fontSize = 13.sp,
                            color = EuthopiarColors.TextWhite54
                        )
                    )
                }

                RecommenderGlassIconTile(
                    onClick = onDismiss,
                    hazeState = null,
                    size = 38.dp,
                    cornerRadius = 11.dp,
                    onClickLabel = "Close"
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = EuthopiarColors.TextWhite88,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Status / Error banners
            if (!statusBanner.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShapeM)
                        .background(Color(0xFF172C20).copy(alpha = 0.82f))
                        .border(Dimens.HairlineWidth, Color(0xFF47A670).copy(alpha = 0.45f), ShapeM)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color(0xFF83DDA7),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = statusBanner,
                        style = AppTypography.bodyMedium.copy(fontSize = 13.sp, color = Color(0xFFD9F5E4))
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShapeM)
                        .background(Color(0xFF2E1618).copy(alpha = 0.84f))
                        .border(Dimens.HairlineWidth, EuthopiarColors.Error.copy(alpha = 0.45f), ShapeM)
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = AppTypography.bodyMedium.copy(fontSize = 13.sp, color = Color(0xFFFFCACA))
                    )
                }
            }

            // Connected: Verified Working Models Picker
            if (vaultState.hasKey) {
                VerifiedModelsSection(
                    vaultState = vaultState,
                    isRefreshing = isRefreshingModels,
                    onSelectModel = onSelectModel,
                    onRefreshModels = onRefreshModels
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RecommenderGlassButton(
                        onClick = {
                            showKeyForm = !showKeyForm
                            confirmRemove = false
                        },
                        hazeState = null,
                        height = 44.dp,
                        cornerRadius = 13.dp,
                        modifier = Modifier.weight(1f),
                        onClickLabel = "Change key"
                    ) {
                        Text(
                            text = if (showKeyForm) "Hide key form" else "Change key",
                            style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite88)
                        )
                    }

                    RecommenderGlassButton(
                        onClick = {
                            if (confirmRemove) {
                                onClearKey()
                                confirmRemove = false
                                showKeyForm = true
                            } else {
                                confirmRemove = true
                            }
                        },
                        hazeState = null,
                        height = 44.dp,
                        cornerRadius = 13.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        onClickLabel = "Remove saved key"
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = if (confirmRemove) Color(0xFFFFA5A5) else EuthopiarColors.TextWhite54,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (confirmRemove) "Confirm" else "Remove",
                                style = AppTypography.labelMedium.copy(
                                    color = if (confirmRemove) Color(0xFFFFB8B8) else EuthopiarColors.TextWhite72
                                )
                            )
                        }
                    }
                }
            }

            // 3-Step Visual Key Entry
            AnimatedVisibility(
                visible = !vaultState.hasKey || showKeyForm,
                enter = if (reduceMotion) fadeIn(snap()) else expandVertically(tween(Motion.DurationEnter)) + fadeIn(),
                exit = if (reduceMotion) fadeOut(snap()) else shrinkVertically(tween(Motion.DurationExit)) + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing16)) {
                    SimpleStepRow(
                        number = "1",
                        title = "Open Google AI Studio",
                        subtitle = "Sign in with Google to get a free key."
                    ) {
                        RecommenderGlassButton(
                            onClick = {
                                try {
                                    uriHandler.openUri(GOOGLE_AI_STUDIO_KEY_URL)
                                } catch (_: Exception) {}
                            },
                            hazeState = null,
                            height = 36.dp,
                            cornerRadius = 10.dp,
                            contentPadding = PaddingValues(horizontal = 13.dp),
                            onClickLabel = "Open Google AI Studio"
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Open",
                                    style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite96)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = EuthopiarColors.TextWhite82,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }

                    SimpleStepRow(
                        number = "2",
                        title = "Tap \"Create API key\" and copy it",
                        subtitle = "Starts with AIza…"
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SimpleStepRow(
                            number = "3",
                            title = "Paste your key",
                            subtitle = "Automatically tests every live Gemini model available on your key."
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(ShapeM)
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(
                                    Dimens.HairlineWidth,
                                    if (keyInput.isNotBlank()) Color.White.copy(alpha = 0.28f) else EuthopiarColors.HairlineDivider,
                                    ShapeM
                                )
                                .padding(start = 14.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (keyInput.isEmpty()) {
                                    Text(
                                        text = "AIzaSy…",
                                        style = AppTypography.bodyMedium.copy(color = EuthopiarColors.TextWhite38)
                                    )
                                }
                                BasicTextField(
                                    value = keyInput,
                                    onValueChange = {
                                        keyInput = it.trim()
                                        onClearFeedback()
                                    },
                                    singleLine = true,
                                    textStyle = AppTypography.bodyMedium.copy(color = EuthopiarColors.TextWhite96),
                                    cursorBrush = SolidColor(Color.White),
                                    visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            IconButton(
                                onClick = { showKeyText = !showKeyText },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (showKeyText) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle key visibility",
                                    tint = EuthopiarColors.TextWhite54,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(ShapeS)
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .adaptiveGlassPressable(
                                        frostedScaleDown = 0.94f,
                                        role = Role.Button,
                                        onClickLabel = "Paste from clipboard",
                                        onClick = {
                                            val clip = clipboard.getText()?.text?.trim()
                                            if (!clip.isNullOrBlank()) {
                                                keyInput = clip
                                                onClearFeedback()
                                                try {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } catch (_: Exception) {}
                                            }
                                        }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentPaste,
                                        contentDescription = null,
                                        tint = EuthopiarColors.TextWhite88,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Paste",
                                        style = AppTypography.labelSmall.copy(
                                            color = EuthopiarColors.TextWhite96,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }

                        val canSubmit = keyInput.trim().length >= 16 && !isVerifying
                        RecommenderGlassButton(
                            onClick = { if (canSubmit) onVerifyAndSave(keyInput.trim()) },
                            hazeState = null,
                            height = 50.dp,
                            cornerRadius = 15.dp,
                            variant = if (canSubmit) LiquidGlassVariant.PROMINENT_LIGHT else LiquidGlassVariant.DARK_CRYSTAL,
                            enabled = canSubmit,
                            modifier = Modifier.fillMaxWidth(),
                            onClickLabel = "Connect key"
                        ) {
                            if (isVerifying) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(17.dp),
                                        strokeWidth = 2.dp,
                                        color = EuthopiarColors.TextWhite96
                                    )
                                    Text(
                                        text = "Testing live models on your key…",
                                        style = AppTypography.labelLarge.copy(color = EuthopiarColors.TextWhite96)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Connect",
                                    style = AppTypography.labelLarge.copy(
                                        color = if (canSubmit) Color(0xFF0A0B0E) else EuthopiarColors.TextWhite45,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite45,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Terenkripsi di ponsel ini saja. Tidak pernah disinkronkan atau dikirim ke Kuneplay.",
                    style = AppTypography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        color = EuthopiarColors.TextWhite45
                    )
                )
            }
        }
    }
}

@Composable
private fun SimpleStepRow(
    number: String,
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val stepShape = RoundedCornerShape(8.dp)
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(stepShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineDivider, stepShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = AppTypography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = EuthopiarColors.TextWhite88
                ).tabularNumbers()
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AppTypography.labelLarge.copy(fontSize = 14.sp, color = EuthopiarColors.TextWhite96)
            )
            Text(
                text = subtitle,
                style = AppTypography.labelSmall.copy(fontSize = 12.sp, color = EuthopiarColors.TextWhite54)
            )
        }

        trailing?.invoke()
    }
}

@Composable
private fun VerifiedModelsSection(
    vaultState: GeminiVaultSnapshot,
    isRefreshing: Boolean,
    onSelectModel: (String) -> Unit,
    onRefreshModels: () -> Unit
) {
    val bestAuto = vaultState.availableModels.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeL)
            .background(Color.White.copy(alpha = 0.045f))
            .border(Dimens.HairlineWidth, EuthopiarColors.HairlineDividerSubtle, ShapeL)
            .padding(Dimens.spacing16),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Working models on your key",
                    style = AppTypography.labelLarge.copy(color = EuthopiarColors.TextWhite96)
                )
                Text(
                    text = if (vaultState.availableModels.isEmpty()) {
                        "Tap Refresh to scan all live models"
                    } else {
                        "${vaultState.availableModels.size} verified models unlocked on your tier"
                    },
                    style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite54).tabularNumbers()
                )
            }

            RecommenderGlassButton(
                onClick = onRefreshModels,
                hazeState = null,
                height = 34.dp,
                cornerRadius = 10.dp,
                enabled = !isRefreshing,
                contentPadding = PaddingValues(horizontal = 12.dp),
                onClickLabel = "Refresh live models"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh models",
                            tint = EuthopiarColors.TextWhite88,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (isRefreshing) "Scanning…" else "Refresh",
                        style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite88)
                    )
                }
            }
        }

        val isAutoSelected = vaultState.preferredModelId == GeminiVaultSnapshot.AUTO_MODEL_ID
        ModelChoiceRow(
            title = "Auto",
            subtitle = bestAuto?.let { "Uses ${it.displayName} (auto-fallback if busy)" }
                ?: "Picks the newest working model automatically",
            badge = "Best",
            selected = isAutoSelected,
            onClick = { onSelectModel(GeminiVaultSnapshot.AUTO_MODEL_ID) }
        )

        vaultState.availableModels.forEach { model: GeminiModelOption ->
            val selected = vaultState.preferredModelId.equals(model.id, ignoreCase = true)
            ModelChoiceRow(
                title = model.displayName,
                subtitle = model.summary,
                badge = model.badge,
                selected = selected,
                onClick = { onSelectModel(model.id) }
            )
        }
    }
}

@Composable
private fun ModelChoiceRow(
    title: String,
    subtitle: String,
    badge: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(if (selected) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.03f))
            .border(
                Dimens.HairlineWidth,
                if (selected) Color.White.copy(alpha = 0.30f) else EuthopiarColors.HairlineDividerSubtle,
                ShapeM
            )
            .adaptiveGlassPressable(
                liquidSwellScale = 1.02f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleCard,
                role = Role.RadioButton,
                onClickLabel = "Select $title",
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val checkShape = RoundedCornerShape(6.dp)
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(checkShape)
                .background(if (selected) Color.White else Color.Transparent)
                .border(
                    1.2.dp,
                    if (selected) Color.White else EuthopiarColors.TextWhite45,
                    checkShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = Color(0xFF0A0B0E),
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = AppTypography.labelLarge.copy(fontSize = 13.5.sp, color = EuthopiarColors.TextWhite96),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val tagShape = RoundedCornerShape(6.dp)
                Box(
                    modifier = Modifier
                        .clip(tagShape)
                        .background(Color.White.copy(alpha = 0.075f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.14f), tagShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badge,
                        style = AppTypography.labelSmall.copy(fontSize = 10.sp, color = EuthopiarColors.TextWhite72)
                    )
                }
            }
            Text(
                text = subtitle,
                style = AppTypography.labelSmall.copy(fontSize = 11.5.sp, color = EuthopiarColors.TextWhite54),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
