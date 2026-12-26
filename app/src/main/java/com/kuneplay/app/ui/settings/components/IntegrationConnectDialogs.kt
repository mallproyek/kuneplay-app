package com.kuneplay.app.ui.settings.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.R
import com.kuneplay.app.core.sync.simkl.SimklClient
import com.kuneplay.app.core.sync.trakt.TraktClient
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.preferences.PreferencesRepository
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.pressable
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

@Immutable
private data class OAuthTrackerDialogSpec(
    val trackerName: String,
    val subtitle: String,
    val browserHelperCopy: String,
    val inputLabel: String,
    val inputPlaceholder: String,
    val accentColor: Color,
    val headerBrandMark: @Composable () -> Unit
)

/**
 * Vector emblem representing the Trakt checkmark badge.
 */
@Composable
fun TraktBrandEmblem(
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = CornerRadius(w * 0.26f, h * 0.26f)

        drawRoundRect(
            color = Color(0xFFED1C24),
            size = this.size,
            cornerRadius = corner
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(w * 0.02f, h * 0.02f),
            size = Size(w * 0.96f, h * 0.96f),
            cornerRadius = CornerRadius(w * 0.24f, h * 0.24f),
            style = Stroke(width = (w * 0.04f).coerceAtLeast(1f))
        )

        drawCircle(
            color = Color.White,
            radius = w * 0.27f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = Stroke(width = w * 0.085f)
        )

        val checkPath = Path().apply {
            moveTo(w * 0.37f, h * 0.51f)
            lineTo(w * 0.47f, h * 0.60f)
            lineTo(w * 0.65f, h * 0.40f)
        }
        drawPath(
            path = checkPath,
            color = Color.White,
            style = Stroke(
                width = w * 0.095f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/**
 * Crisp emblem + monochrome wordmark lockup for Trakt.tv cards and dialogs.
 */
@Composable
fun TraktBrandWordmark(
    emblemSize: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        TraktBrandEmblem(size = emblemSize)
        Text(
            text = "Trakt",
            style = AppTypography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.02).em,
                color = EuthopiarColors.TextWhite96
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Crisp monochrome white Simkl wordmark without artificial color gradients.
 */
@Composable
fun SimklGradientWordmark(
    height: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.ic_simkl_wordmark),
        contentDescription = "Simkl",
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(EuthopiarColors.TextWhite96),
        modifier = modifier
            .height(height)
            .aspectRatio(720f / 176f)
    )
}

@Composable
fun TraktConnectDialog(
    hazeState: HazeState? = null,
    isTraktValidating: Boolean = false,
    traktAuthError: String? = null,
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit,
    onClearError: () -> Unit = {}
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()
    var localConfigError by remember { mutableStateOf<String?>(null) }

    val spec = remember {
        OAuthTrackerDialogSpec(
            trackerName = "Trakt",
            subtitle = "OAuth 2.0 PKCE",
            browserHelperCopy = "Masuk ke Trakt di browser untuk kembali otomatis dan mengizinkan Kuneplay.",
            inputLabel = "Atau tempel URL redirect / kode",
            inputPlaceholder = "Tempel URL redirect atau kode…",
            accentColor = Color(0xFFED1C24),
            headerBrandMark = { TraktBrandWordmark(emblemSize = Dimens.iconM) }
        )
    }

    OAuthTrackerConnectDialog(
        spec = spec,
        hazeState = hazeState,
        isValidating = isTraktValidating,
        authError = localConfigError ?: traktAuthError,
        onLaunchBrowser = {
            localConfigError = null
            val client = TraktClient.getInstance()
            val authUrl = client.getAuthorizationUrl()
            if (authUrl.isBlank()) {
                localConfigError = if (TraktClient.DEFAULT_CLIENT_ID.isBlank()) {
                    "Integrasi Trakt belum dikonfigurasi (TRAKT_CLIENT_ID belum diisi)."
                } else {
                    "Redirect URI Trakt belum dikonfigurasi (TRAKT_REDIRECT_URI belum diisi)."
                }
                return@OAuthTrackerConnectDialog
            }
            val verifier = client.pendingCodeVerifier
            if (!verifier.isNullOrBlank()) {
                context.getSharedPreferences("trakt_auth_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("pending_code_verifier", verifier)
                    .commit()
                coroutineScope.launch {
                    PreferencesRepository.getInstance(context).setTraktCodeVerifier(verifier)
                }
            }
            runCatching { uriHandler.openUri(authUrl) }
                .onFailure { localConfigError = "Tidak dapat membuka browser untuk autentikasi Trakt." }
        },
        onDismiss = onDismiss,
        onConnect = onConnect,
        onClearError = {
            localConfigError = null
            onClearError()
        }
    )
}

@Composable
fun SimklConnectDialog(
    hazeState: HazeState? = null,
    isSimklValidating: Boolean = false,
    simklAuthError: String? = null,
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit,
    onClearError: () -> Unit = {}
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()
    var localConfigError by remember { mutableStateOf<String?>(null) }

    val spec = remember {
        OAuthTrackerDialogSpec(
            trackerName = "Simkl",
            subtitle = "OAuth 2.0 PKCE",
            browserHelperCopy = "Masuk ke Simkl di browser untuk kembali otomatis dengan sesi Anda.",
            inputLabel = "Atau tempel URL redirect / kode",
            inputPlaceholder = "Tempel URL redirect atau kode…",
            accentColor = Color(0xFF38BDF8),
            headerBrandMark = { SimklGradientWordmark(height = 17.dp) }
        )
    }

    OAuthTrackerConnectDialog(
        spec = spec,
        hazeState = hazeState,
        isValidating = isSimklValidating,
        authError = localConfigError ?: simklAuthError,
        onLaunchBrowser = {
            localConfigError = null
            val client = SimklClient.getInstance()
            val authUrl = client.getAuthorizationUrl()
            if (authUrl.isBlank()) {
                localConfigError = "Integrasi Simkl belum dikonfigurasi (SIMKL_CLIENT_ID belum diisi)."
                return@OAuthTrackerConnectDialog
            }
            val verifier = client.pendingCodeVerifier
            if (!verifier.isNullOrBlank()) {
                context.getSharedPreferences("simkl_auth_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("pending_code_verifier", verifier)
                    .commit()
                coroutineScope.launch {
                    PreferencesRepository.getInstance(context).setSimklCodeVerifier(verifier)
                }
            }
            runCatching { uriHandler.openUri(authUrl) }
                .onFailure { localConfigError = "Tidak dapat membuka browser untuk autentikasi Simkl." }
        },
        onDismiss = onDismiss,
        onConnect = onConnect,
        onClearError = {
            localConfigError = null
            onClearError()
        }
    )
}

@Composable
private fun OAuthTrackerConnectDialog(
    spec: OAuthTrackerDialogSpec,
    hazeState: HazeState?,
    isValidating: Boolean,
    authError: String?,
    onLaunchBrowser: () -> Unit,
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit,
    onClearError: () -> Unit
) {
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var tokenInput by remember { mutableStateOf("") }
    var isInputFocused by remember { mutableStateOf(false) }

    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    var entered by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) {
        entered = true
    }

    val initialScale = if (isLiquidGlass) EuthopiarMotionTokens.LiquidDialogInitialScale else EuthopiarMotionTokens.DialogInitialScale
    val cardScale by animateFloatAsState(
        targetValue = if (entered) 1f else initialScale,
        animationSpec = when {
            reduceMotion -> snap()
            isLiquidGlass -> EuthopiarMotionTokens.SpringLiquidDialogEnter
            else -> EuthopiarMotionTokens.SpringDialogScale
        },
        label = "oauthDialogScale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
        label = "oauthDialogAlpha"
    )

    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(authError, reduceMotion) {
        if (!authError.isNullOrBlank() && !reduceMotion) {
            val basePx = with(density) { Dimens.spacing8.toPx() }
            for (factor in listOf(-1f, 1f, -0.6f, 0.6f, -0.25f, 0f)) {
                shakeOffset.animateTo(
                    targetValue = factor * basePx,
                    animationSpec = tween(durationMillis = 36)
                )
            }
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    val inputBorderColor by animateColorAsState(
        targetValue = when {
            !authError.isNullOrBlank() -> EuthopiarColors.Error.copy(alpha = 0.65f)
            isInputFocused -> EuthopiarColors.HairlineBorderActive
            else -> EuthopiarColors.HairlineBorder
        },
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationPopoverExit),
        label = "oauthInputBorder"
    )

    val extractAndSubmit = {
        val raw = tokenInput.trim()
        if (raw.isNotEmpty() && !isValidating) {
            val code = Regex("""code=([^&#]+)""").find(raw)?.groupValues?.get(1) ?: raw
            onConnect(code)
        }
    }

    Dialog(
        onDismissRequest = { if (!isValidating) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ApplyWindowBlurEffect(blurRadiusPx = 56)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    (if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimTint else Color.Black)
                        .copy(alpha = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimAlpha else EuthopiarGlassTokens.ScrimAlpha)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !isValidating,
                    onClick = onDismiss
                )
                .imePadding()
                .adaptiveHorizontalSafePadding(
                    baseStart = Dimens.spacing20,
                    baseEnd = Dimens.spacing20,
                    includeRailClearance = false
                )
                .padding(vertical = Dimens.spacing24),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                        translationX = shakeOffset.value
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .glassElevationShadow(
                        cornerRadius = EuthopiarGlassTokens.RadiusDialog,
                        elevationAlpha = if (isLiquidGlass) 0.36f else 0.22f,
                        ambientBlur = 20.dp,
                        ambientDrop = 10.dp
                    )
                    .euthopiarGlassCard(
                        shape = RoundedCornerShape(EuthopiarGlassTokens.RadiusDialog),
                        hazeState = hazeState,
                        isAmoled = isAmoled,
                        borderWidth = EuthopiarGlassTokens.HairlineWidth,
                        borderColor = EuthopiarGlassTokens.HairlineBorder
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing20)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                    ) {
                        spec.headerBrandMark()
                        Text(
                            text = spec.subtitle,
                            style = AppGlassTypography.caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .pressable(
                                enabled = !isValidating,
                                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                onClick = onDismiss
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(EuthopiarColors.SurfaceSubtle)
                                .border(
                                    width = EuthopiarGlassTokens.HairlineWidth,
                                    color = EuthopiarGlassTokens.HairlineBorder,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close ${spec.trackerName} sign-in",
                                tint = EuthopiarColors.TextWhite82,
                                modifier = Modifier.size(Dimens.iconS)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing16))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Dimens.buttonHeight)
                        .clip(CircleShape)
                        .background(Color.White)
                        .pressable(
                            enabled = !isValidating,
                            scaleDown = EuthopiarMotionTokens.PressScaleCard,
                            pressedAlpha = 0.90f,
                            role = Role.Button,
                            onClick = onLaunchBrowser
                        )
                        .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = EuthopiarColors.TextDark,
                            modifier = Modifier.size(Dimens.iconS)
                        )
                        Text(
                            text = "Continue in browser",
                            style = AppGlassTypography.primaryButton,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing12))

                Text(
                    text = spec.browserHelperCopy,
                    style = AppGlassTypography.caption
                )

                Spacer(modifier = Modifier.height(Dimens.spacing16))

                HorizontalDivider(
                    thickness = Dimens.HairlineWidth,
                    color = EuthopiarColors.HairlineDivider
                )

                Spacer(modifier = Modifier.height(Dimens.spacing16))

                Text(
                    text = spec.inputLabel,
                    style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite72)
                )

                Spacer(modifier = Modifier.height(Dimens.spacing8))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Dimens.minTouchTarget)
                        .clip(ShapeM)
                        .background(EuthopiarColors.SurfaceSubtle)
                        .border(
                            width = if (isInputFocused || !authError.isNullOrBlank()) Dimens.StrokeWidth else Dimens.HairlineWidth,
                            color = inputBorderColor,
                            shape = ShapeM
                        )
                        .padding(start = Dimens.spacing16, end = Dimens.spacing4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (tokenInput.isEmpty()) {
                            Text(
                                text = spec.inputPlaceholder,
                                style = AppTypography.bodyMedium.copy(color = EuthopiarColors.TextWhite42),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        BasicTextField(
                            value = tokenInput,
                            onValueChange = { updated ->
                                tokenInput = updated
                                if (!authError.isNullOrBlank()) {
                                    onClearError()
                                }
                            },
                            enabled = !isValidating,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Normal,
                                fontSize = 13.sp,
                                color = EuthopiarColors.TextWhite96
                            ),
                            cursorBrush = SolidColor(spec.accentColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isInputFocused = it.isFocused }
                        )
                    }

                    if (tokenInput.isNotEmpty() && !isValidating) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .pressable(
                                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                    onClick = {
                                        tokenInput = ""
                                        if (!authError.isNullOrBlank()) {
                                            onClearError()
                                        }
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear field",
                                tint = EuthopiarColors.TextWhite54,
                                modifier = Modifier.size(Dimens.iconS)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .pressable(
                                enabled = !isValidating,
                                scaleDown = EuthopiarMotionTokens.PressScaleCard,
                                onClick = {
                                    val pasted = clipboardManager.getText()?.text?.trim()
                                    if (!pasted.isNullOrEmpty()) {
                                        tokenInput = pasted
                                        if (!authError.isNullOrBlank()) {
                                            onClearError()
                                        }
                                        try {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } catch (_: Exception) {}
                                    }
                                }
                            )
                            .padding(horizontal = Dimens.spacing4),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(ShapeS)
                                .background(EuthopiarColors.SurfaceElevated)
                                .border(
                                    width = Dimens.HairlineWidth,
                                    color = EuthopiarColors.HairlineBorder,
                                    shape = ShapeS
                                )
                                .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = "Paste code",
                                tint = EuthopiarColors.TextWhite82,
                                modifier = Modifier.size(Dimens.iconS)
                            )
                            Text(
                                text = "Paste",
                                style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite82),
                                maxLines = 1
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !authError.isNullOrBlank(),
                    enter = if (reduceMotion) {
                        fadeIn(snap())
                    } else {
                        expandVertically(spring(dampingRatio = 1.0f, stiffness = 440f)) +
                            fadeIn(tween(durationMillis = Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint))
                    },
                    exit = if (reduceMotion) {
                        fadeOut(snap())
                    } else {
                        shrinkVertically(spring(dampingRatio = 1.0f, stiffness = 460f)) +
                            fadeOut(tween(durationMillis = Motion.DurationPopoverExit))
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Dimens.spacing12)
                            .clip(ShapeM)
                            .background(EuthopiarColors.DestructiveSurface)
                            .border(
                                width = Dimens.HairlineWidth,
                                color = EuthopiarColors.DestructiveText.copy(alpha = 0.35f),
                                shape = ShapeM
                            )
                            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = EuthopiarColors.DestructiveText,
                            modifier = Modifier.size(Dimens.iconS)
                        )
                        Text(
                            text = authError.orEmpty(),
                            style = AppTypography.bodySmall.copy(
                                fontWeight = FontWeight.Normal,
                                color = EuthopiarColors.DestructiveText
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing20))

                val canSubmit = tokenInput.trim().isNotEmpty() && !isValidating
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.40f)
                            .defaultMinSize(minHeight = Dimens.buttonHeight)
                            .clip(CircleShape)
                            .background(EuthopiarColors.SurfaceSubtle)
                            .border(
                                width = Dimens.HairlineWidth,
                                color = EuthopiarColors.HairlineBorder,
                                shape = CircleShape
                            )
                            .pressable(
                                enabled = !isValidating,
                                scaleDown = EuthopiarMotionTokens.PressScaleCard,
                                role = Role.Button,
                                onClick = onDismiss
                            )
                            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Cancel",
                            style = AppGlassTypography.secondaryButton,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.60f)
                            .defaultMinSize(minHeight = Dimens.buttonHeight)
                            .clip(CircleShape)
                            .background(
                                if (canSubmit || isValidating) {
                                    Color.White
                                } else {
                                    EuthopiarColors.SurfaceSelected
                                }
                            )
                            .pressable(
                                enabled = canSubmit,
                                scaleDown = EuthopiarMotionTokens.PressScaleCard,
                                pressedAlpha = 0.90f,
                                role = Role.Button,
                                onClick = extractAndSubmit
                            )
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isValidating) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(Dimens.iconS),
                                    color = EuthopiarColors.TextDark,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Verifying…",
                                    style = AppGlassTypography.primaryButton,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Text(
                                text = "Verify & link",
                                style = AppGlassTypography.primaryButton.copy(
                                    color = if (canSubmit) {
                                        EuthopiarColors.TextDark
                                    } else {
                                        EuthopiarColors.TextWhite42
                                    }
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
