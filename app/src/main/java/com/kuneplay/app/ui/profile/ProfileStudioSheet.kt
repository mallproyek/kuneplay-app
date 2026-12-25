package com.kuneplay.app.ui.profile

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.kuneplay.app.data.profile.CustomAvatarRepository
import com.kuneplay.app.data.profile.ProfileManager
import com.kuneplay.app.data.profile.ProfileType
import com.kuneplay.app.data.profile.UserProfile
import com.kuneplay.app.data.profile.defaultAvatarPresets
import com.kuneplay.app.data.profile.hashPin
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.GoldAccent
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeSheet
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import kotlinx.coroutines.launch

/**
 * Screen 3: New Profile / Edit Profile Frosted Glass Bottom Sheet.
 * - Clean sentence-case section labels, tabular counters, >=48dp touch targets
 * - GPU-only sheet slide/drag, origin-aware role dropdown, and [LocalReduceMotion] compliance
 */
@Composable
fun ProfileStudioSheet(
    existingProfile: UserProfile?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, avatarId: String, role: ProfileType, isKids: Boolean, pin: String?, pinHash: String?, pixelBannerKey: String?) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current

    val profileManager = remember { ProfileManager.getInstance(context) }
    val preferencesRepository = remember { com.kuneplay.app.data.preferences.PreferencesRepository.getInstance(context) }
    val entitlements = com.kuneplay.app.data.gifts.LocalEntitlements.current
    val existingProfiles by profileManager.profiles.collectAsState()
    val hiddenDefaultAvatars by preferencesRepository.hiddenDefaultAvatarIds.collectAsState(initial = emptySet())

    val initialName = remember { existingProfile?.name ?: "" }
    val initialAvatarId = remember {
        com.kuneplay.app.data.profile.normalizeProfileAvatarId(existingProfile?.avatarId)
    }
    val initialRole = remember { existingProfile?.type ?: ProfileType.STANDARD }
    val initialIsKids = remember { existingProfile?.isKidsProfile ?: false }
    val initialPinHash = remember { existingProfile?.pinHash }
    val initialPlainPin = remember { existingProfile?.pin }
    val initialBannerKey = remember { existingProfile?.equippedPixelBannerKey() }

    var name by remember { mutableStateOf(initialName) }
    var selectedAvatarId by remember { mutableStateOf(initialAvatarId) }
    var selectedBannerKey by remember { mutableStateOf(initialBannerKey) }
    var selectedRole by remember { mutableStateOf(initialRole) }
    var isKids by remember { mutableStateOf(initialIsKids) }
    var pinHash by remember { mutableStateOf(initialPinHash) }
    var plainPin by remember { mutableStateOf(initialPlainPin) }
    var customizeAvatarRow by remember { mutableStateOf(false) }
    var pendingTransferPrompt by remember { mutableStateOf<Triple<String, String, String>?>(null) } // (slot, key, message)

    val isPinSet = !pinHash.isNullOrBlank() || !plainPin.isNullOrBlank()

    var showPinCreator by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var roleDropdownExpanded by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var avatarError by remember { mutableStateOf<String?>(null) }
    var isNameFocused by remember { mutableStateOf(false) }

    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bitmap = ImageCropUtils.loadBitmapFromUri(context, uri)
            if (bitmap != null) {
                avatarError = null
                pendingCropBitmap = bitmap
            } else {
                avatarError = "Unable to load that image. Choose another photo."
            }
        }
    }

    val hasUnsavedChanges = name.trim() != initialName.trim() ||
        selectedAvatarId != initialAvatarId ||
        selectedBannerKey != initialBannerKey ||
        selectedRole != initialRole ||
        isKids != initialIsKids ||
        pinHash != initialPinHash ||
        plainPin != initialPlainPin

    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    val initialOffsetPx = if (reduceMotion) 0f else (screenHeightPx * 1.15f).coerceAtLeast(2400f)

    val sheetAnimOffsetY = remember { Animatable(initialOffsetPx) }
    val scrimAnimAlpha = remember { Animatable(if (reduceMotion) EuthopiarGlassTokens.ScrimAlpha else 0f) }
    var isClosingSheet by remember { mutableStateOf(false) }
    val velocityTracker = remember { VelocityTracker() }

    LaunchedEffect(Unit) {
        if (!reduceMotion && !isClosingSheet) {
            launch {
                scrimAnimAlpha.animateTo(
                    targetValue = EuthopiarGlassTokens.ScrimAlpha,
                    animationSpec = tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint)
                )
            }
            sheetAnimOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = Motion.DurationSheetEnter, easing = Motion.EaseOutQuint)
            )
        } else {
            scrimAnimAlpha.snapTo(EuthopiarGlassTokens.ScrimAlpha)
            sheetAnimOffsetY.snapTo(0f)
        }
    }

    fun animateDismiss(initialVelocity: Float = 0f, onComplete: () -> Unit) {
        if (isClosingSheet) return
        isClosingSheet = true
        focusManager.clearFocus()
        keyboardController?.hide()
        coroutineScope.launch {
            if (!reduceMotion) {
                val exitTarget = (screenHeightPx * 1.15f).coerceAtLeast(2400f)
                val scrimJob = launch {
                    scrimAnimAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = Motion.DurationExit, easing = LinearEasing)
                    )
                }
                val sheetJob = launch {
                    if (initialVelocity > 0f) {
                        sheetAnimOffsetY.animateTo(
                            targetValue = exitTarget,
                            initialVelocity = initialVelocity,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    } else {
                        sheetAnimOffsetY.animateTo(
                            targetValue = exitTarget,
                            animationSpec = tween(durationMillis = Motion.DurationSheetExit, easing = Motion.DrawerCurve)
                        )
                    }
                }
                scrimJob.join()
                sheetJob.join()
            }
            onComplete()
        }
    }

    fun attemptDismiss(initialVelocity: Float = 0f) {
        if (isClosingSheet) return
        if (hasUnsavedChanges) {
            showDiscardConfirm = true
        } else {
            animateDismiss(initialVelocity = initialVelocity) { onDismiss() }
        }
    }

    BackHandler {
        attemptDismiss()
    }

    fun handleSave() {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            validationError = "Enter a name"
            return
        }

        val isDuplicate = existingProfiles.any {
            it.id != existingProfile?.id && it.name.trim().equals(trimmedName, ignoreCase = true)
        }
        if (isDuplicate) {
            validationError = "That name is already taken"
            return
        }

        validationError = null
        isSaving = true
        animateDismiss {
            onSave(trimmedName, selectedAvatarId, selectedRole, isKids, plainPin, pinHash, selectedBannerKey)
        }
    }

    Dialog(
        onDismissRequest = { attemptDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true
        )
    ) {
        com.kuneplay.app.ui.components.RegisterSeparateOverlayWindow()
        ApplyWindowBlurEffect(dismissing = isClosingSheet)
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val fullHeightPx = constraints.maxHeight.toFloat()
            val effectiveTargetExit = (fullHeightPx * 1.15f).coerceAtLeast(screenHeightPx)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(Color.Black.copy(alpha = scrimAnimAlpha.value))
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { attemptDismiss() }
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                val windowDims = rememberWindowDimensions()
                val sheetBlurEnabled = LocalUiBlurEnabled.current && !LocalContext.current.isLowEndHardware()
                Box(
                    modifier = modifier
                        .adaptiveHorizontalSafePadding(includeRailClearance = false)
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(if (windowDims.isCompactHeight) 0.94f else 0.90f)
                        .graphicsLayer {
                            translationY = sheetAnimOffsetY.value
                        }
                        .euthopiarGlassCard(
                            shape = ShapeSheet,
                            blurRadius = EuthopiarGlassTokens.BlurRadius,
                            useSpecularBrush = true
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .statusBarsPadding()
                        .imePadding()
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // 1. Drag Handle & Header Area
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            velocityTracker.resetTracking()
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            if (isClosingSheet) return@detectVerticalDragGestures
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                            val newY = (sheetAnimOffsetY.value + dragAmount).coerceAtLeast(0f)
                                            coroutineScope.launch {
                                                sheetAnimOffsetY.snapTo(newY)
                                                val dragProgress = (newY / (effectiveTargetExit * 0.40f)).coerceIn(0f, 1f)
                                                scrimAnimAlpha.snapTo((1f - dragProgress) * EuthopiarGlassTokens.ScrimAlpha)
                                            }
                                        },
                                        onDragEnd = {
                                            if (isClosingSheet) return@detectVerticalDragGestures
                                            val velocityY = velocityTracker.calculateVelocity().y
                                            val dismissThresholdPx = with(density) { 110.dp.toPx() }
                                            if (sheetAnimOffsetY.value > dismissThresholdPx || velocityY > 1200f) {
                                                attemptDismiss(initialVelocity = velocityY.coerceAtLeast(0f))
                                            } else {
                                                coroutineScope.launch {
                                                    launch {
                                                        sheetAnimOffsetY.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSheet
                                                        )
                                                    }
                                                    launch {
                                                        scrimAnimAlpha.animateTo(
                                                            targetValue = EuthopiarGlassTokens.ScrimAlpha,
                                                            animationSpec = tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            if (isClosingSheet) return@detectVerticalDragGestures
                                            coroutineScope.launch {
                                                launch {
                                                    sheetAnimOffsetY.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSheet
                                                    )
                                                }
                                                launch {
                                                    scrimAnimAlpha.animateTo(
                                                        targetValue = EuthopiarGlassTokens.ScrimAlpha,
                                                        animationSpec = tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint)
                                                    )
                                                }
                                            }
                                        }
                                    )
                                }
                                .padding(horizontal = Dimens.spacing24)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = Dimens.spacing12, bottom = Dimens.spacing12),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = Dimens.dragHandleWidth, height = Dimens.dragHandleHeight)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.30f))
                                )
                            }

                            Text(
                                text = if (existingProfile != null) "Edit profile" else "New profile",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 26.sp,
                                    lineHeight = 30.sp,
                                    letterSpacing = (-0.02).sp,
                                    color = Color.White
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing4))

                            Text(
                                text = if (existingProfile != null) existingProfile.name else "Customize avatar and preferences",
                                style = AppGlassTypography.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing16))
                        }

                        // 2. Scrollable Middle Body
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = Dimens.spacing24)
                        ) {
                            ProfileStudioLivePreviewCard(
                                name = name,
                                selectedAvatarId = selectedAvatarId,
                                selectedBannerKey = selectedBannerKey,
                                isKids = isKids,
                                selectedRole = selectedRole,
                                isPinSet = isPinSet,
                                reduceMotion = reduceMotion,
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing24))

                            ProfileStudioAvatarAndBannerRails(
                                entitlements = entitlements,
                                defaultAvatarPresets = defaultAvatarPresets,
                                hiddenDefaultAvatars = hiddenDefaultAvatars,
                                selectedAvatarId = selectedAvatarId,
                                selectedBannerKey = selectedBannerKey,
                                customizeAvatarRow = customizeAvatarRow,
                                onToggleCustomizeAvatarRow = { customizeAvatarRow = !customizeAvatarRow },
                                onRestoreDefaultAvatars = {
                                    coroutineScope.launch {
                                        preferencesRepository.resetHiddenDefaultAvatars()
                                    }
                                },
                                onLaunchGallery = { galleryLauncher.launch("image/*") },
                                onHideDefaultAvatar = { id ->
                                    coroutineScope.launch {
                                        preferencesRepository.setDefaultAvatarHidden(id, true)
                                    }
                                },
                                onSelectAvatar = { id ->
                                    selectedAvatarId = id
                                    validationError = null
                                    avatarError = null
                                },
                                onSelectBanner = { key -> selectedBannerKey = key },
                                onRequestTransfer = { slot, key, msg ->
                                    pendingTransferPrompt = Triple(slot, key, msg)
                                },
                                profileManager = profileManager,
                                existingProfileId = existingProfile?.id,
                                avatarError = avatarError,
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing24))

                            ProfileStudioNameFieldSection(
                                name = name,
                                onNameChange = {
                                    if (it.length <= 20) {
                                        name = it
                                        if (validationError != null) validationError = null
                                    }
                                },
                                onClearName = {
                                    name = ""
                                    validationError = null
                                },
                                isNameFocused = isNameFocused,
                                onFocusChanged = { isNameFocused = it },
                                validationError = validationError,
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing24))

                            ProfileStudioRoleSelectorSection(
                                selectedRole = selectedRole,
                                roleDropdownExpanded = roleDropdownExpanded,
                                onToggleDropdown = { roleDropdownExpanded = !roleDropdownExpanded },
                                onDismissDropdown = { roleDropdownExpanded = false },
                                onSelectRole = { roleOption ->
                                    selectedRole = roleOption
                                    isKids = (roleOption == ProfileType.KIDS)
                                    roleDropdownExpanded = false
                                },
                                reduceMotion = reduceMotion,
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing24))

                            ProfileStudioTogglesSection(
                                isKids = isKids,
                                onKidsChange = { checked ->
                                    isKids = checked
                                    selectedRole = if (checked) ProfileType.KIDS else ProfileType.STANDARD
                                },
                                isPinSet = isPinSet,
                                onPinToggle = { checked ->
                                    if (checked) {
                                        showPinCreator = true
                                    } else {
                                        pinHash = null
                                        plainPin = null
                                    }
                                },
                                onChangePin = { showPinCreator = true },
                                onRemovePin = {
                                    pinHash = null
                                    plainPin = null
                                },
                                reduceMotion = reduceMotion,
                                showCosmeticsTease = com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED &&
                                    !entitlements.hasAnyCosmetics &&
                                    com.kuneplay.app.core.BuildConfig.IS_SIDELOAD_BUILD,
                                previewProfileName = name.ifBlank { existingProfile?.name ?: "Your Profile" },
                                onExploreGiftBox = {
                                    animateDismiss {
                                        com.kuneplay.app.data.gifts.GiftManager
                                            .getInstance(context)
                                            .requestOpenGiftBox(null)
                                    }
                                },
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing16))
                        }

                        // 7. Pinned Footer
                        ProfileStudioPinnedFooter(
                            isEditing = existingProfile != null,
                            isSaving = isSaving,
                            canDelete = canDelete,
                            onSave = ::handleSave,
                            onDeleteClick = { showDeleteConfirm = true },
                        )
                    }
                }
            }
        }
    }

    if (showPinCreator) {
        PinCreatorDialog(
            onDismissRequest = { showPinCreator = false },
            onPinConfirmed = { confirmedPin ->
                plainPin = null
                pinHash = hashPin(confirmedPin)
                showPinCreator = false
            }
        )
    }

    pendingCropBitmap?.let { bitmap ->
        DetroitCircleCropDialog(
            sourceBitmap = bitmap,
            onDismissRequest = { pendingCropBitmap = null },
            onCropConfirmed = { cropped ->
                val savedId = CustomAvatarRepository.saveCroppedAvatar(context, cropped)
                selectedAvatarId = savedId
                pendingCropBitmap = null
            }
        )
    }

    pendingTransferPrompt?.let { (slot, cosmeticKey, promptMsg) ->
        GlassConfirmDialog(
            title = "Move gifted look?",
            message = promptMsg,
            confirmText = "Move here",
            cancelText = "Cancel",
            isDestructive = false,
            onConfirm = {
                if (slot == "avatar_preset") {
                    selectedAvatarId = cosmeticKey
                    validationError = null
                    avatarError = null
                } else {
                    selectedBannerKey = cosmeticKey
                }
                pendingTransferPrompt = null
            },
            onDismiss = { pendingTransferPrompt = null }
        )
    }

    if (showDeleteConfirm) {
        GlassConfirmDialog(
            title = "Delete this profile?",
            message = "Watch history and personal settings will be permanently removed. This cannot be undone.",
            confirmText = "Delete",
            cancelText = "Cancel",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                animateDismiss { onDelete() }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (showDiscardConfirm) {
        GlassConfirmDialog(
            title = "Discard changes?",
            message = "You have unsaved changes that will be lost.",
            confirmText = "Keep editing",
            cancelText = "Discard",
            onConfirm = { showDiscardConfirm = false },
            onDismiss = { showDiscardConfirm = false },
            onCancelAction = {
                showDiscardConfirm = false
                animateDismiss { onDismiss() }
            }
        )
    }
}

@Composable
private fun ProfileStudioLivePreviewCard(
    name: String,
    selectedAvatarId: String,
    selectedBannerKey: String?,
    isKids: Boolean,
    selectedRole: ProfileType,
    isPinSet: Boolean,
    reduceMotion: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp)
            .clip(ShapeCard)
            .background(EuthopiarColors.SurfaceLow)
            .border(
                width = EuthopiarGlassTokens.HairlineWidth,
                color = if (!selectedBannerKey.isNullOrBlank()) {
                    GoldAccent.copy(alpha = 0.36f)
                } else {
                    EuthopiarGlassTokens.HairlineBorder
                },
                shape = ShapeCard
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        if (!selectedBannerKey.isNullOrBlank()) {
            Crossfade(
                targetState = selectedBannerKey,
                animationSpec = if (reduceMotion) snap() else tween(200, easing = Motion.EaseOutQuint),
                label = "studioPreviewBanner",
                modifier = Modifier.matchParentSize()
            ) { key ->
                com.kuneplay.app.ui.gifts.PixelArtBannerBackdrop(
                    bannerKey = key,
                    animate = true,
                    topScrimAlpha = 0.24f,
                    bottomScrimAlpha = 0.74f,
                    horizontalLeftScrimAlpha = 0.68f,
                    showBottomAccentHairline = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarWithThinRing(
                avatarId = selectedAvatarId,
                avatarSize = 58.dp,
                ringGap = 3.dp,
                ringBorderWidth = if (selectedAvatarId.startsWith("gift:")) 1.dp else EuthopiarGlassTokens.HairlineWidth,
                ringColor = if (selectedAvatarId.startsWith("gift:")) {
                    GoldAccent.copy(alpha = 0.65f)
                } else {
                    Color.White.copy(alpha = 0.45f)
                }
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (name.isBlank()) "Profile name" else name.trim(),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp,
                        color = if (name.isBlank()) EuthopiarColors.TextWhite42 else Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileGlassChip(
                        text = if (isKids) "Kids" else selectedRole.displayName,
                        showLockIcon = isPinSet
                    )
                    val activeBannerTitle = remember(selectedBannerKey) {
                        selectedBannerKey?.takeIf { it.isNotBlank() }?.let { key ->
                            com.kuneplay.app.data.gifts.PixelArtCatalog.resolveBanner(key).title
                        }
                    }
                    if (!activeBannerTitle.isNullOrBlank()) {
                        Text(
                            text = activeBannerTitle,
                            style = AppGlassTypography.caption.copy(
                                fontSize = 11.sp,
                                color = EuthopiarColors.TextWhite72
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

@Composable
private fun ProfileStudioAvatarAndBannerRails(
    entitlements: com.kuneplay.app.core.gifts.EntitlementSnapshot,
    defaultAvatarPresets: List<com.kuneplay.app.data.profile.ProfileAvatarPreset>,
    hiddenDefaultAvatars: Set<String>,
    selectedAvatarId: String,
    selectedBannerKey: String?,
    customizeAvatarRow: Boolean,
    onToggleCustomizeAvatarRow: () -> Unit,
    onRestoreDefaultAvatars: () -> Unit,
    onLaunchGallery: () -> Unit,
    onHideDefaultAvatar: (String) -> Unit,
    onSelectAvatar: (String) -> Unit,
    onSelectBanner: (String?) -> Unit,
    onRequestTransfer: (slot: String, key: String, promptMsg: String) -> Unit,
    profileManager: ProfileManager,
    existingProfileId: String?,
    avatarError: String?,
) {
    val unlockedGiftAvatars = remember(entitlements) {
        entitlements.unlockedAvatars().distinctBy { it.key.trim().lowercase() }
    }
    val unlockedPixelBanners = remember(entitlements) {
        entitlements.unlockedPixelBanners().distinctBy { it.key.trim().lowercase() }
    }
    val visibleDefaults = remember(defaultAvatarPresets, hiddenDefaultAvatars, selectedAvatarId) {
        defaultAvatarPresets.filter { it.id !in hiddenDefaultAvatars || it.id == selectedAvatarId }
    }
    val isCustomAvatarSelected = selectedAvatarId.startsWith("custom:")
    val totalAvatarSlots = visibleDefaults.size + unlockedGiftAvatars.size

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Avatars",
                style = AppGlassTypography.sectionLabel
            )
            Text(
                text = "${visibleDefaults.size}",
                style = AppGlassTypography.caption.tabularNumbers().copy(
                    fontSize = 11.sp,
                    color = EuthopiarColors.TextWhite45
                )
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hiddenDefaultAvatars.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClick = onRestoreDefaultAvatars
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Restore",
                        style = AppGlassTypography.caption.copy(
                            fontSize = 12.sp,
                            color = EuthopiarColors.TextWhite72
                        )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClick = onToggleCustomizeAvatarRow
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (customizeAvatarRow) "Done" else "Manage",
                    style = AppGlassTypography.caption.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (customizeAvatarRow) Color.White else EuthopiarColors.TextWhite54
                    )
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(Dimens.spacing8))
    HairlineDivider()
    Spacer(modifier = Modifier.height(14.dp))

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(key = "custom_photo_slot") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(62.dp)
            ) {
                Box(
                    modifier = Modifier.size(58.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCustomAvatarSelected) {
                        AvatarWithThinRing(
                            avatarId = selectedAvatarId,
                            avatarSize = 50.dp,
                            ringGap = 3.dp,
                            isSelected = true,
                            showSelectedCheck = true,
                            isAvatarOption = true,
                            onClick = onLaunchGallery
                        )
                    } else {
                        DashedCircleButton(
                            size = 52.dp,
                            iconSize = Dimens.iconM,
                            contentDescription = "Upload custom photo",
                            onClick = onLaunchGallery
                        )
                    }
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = if (isCustomAvatarSelected) "Change" else "Photo",
                    style = AppGlassTypography.caption.copy(
                        fontSize = 10.sp,
                        color = if (isCustomAvatarSelected) Color.White else EuthopiarColors.TextWhite54
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        items(visibleDefaults, key = { it.id }) { preset ->
            val isSelected = selectedAvatarId == preset.id
            val canHideThis = customizeAvatarRow && totalAvatarSlots > 1 && !isSelected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(62.dp)
            ) {
                Box(
                    modifier = Modifier.size(58.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AvatarWithThinRing(
                        avatarId = preset.id,
                        avatarSize = 50.dp,
                        ringGap = 3.dp,
                        isSelected = isSelected && !customizeAvatarRow,
                        showSelectedCheck = true,
                        isAvatarOption = true,
                        modifier = Modifier.graphicsLayer {
                            alpha = if (canHideThis) 0.78f else 1f
                        },
                        onClick = {
                            if (canHideThis) {
                                onHideDefaultAvatar(preset.id)
                            } else {
                                onSelectAvatar(preset.id)
                            }
                        }
                    )
                    if (canHideThis) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(EuthopiarColors.SurfaceHigh)
                                .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Remove,
                                contentDescription = "Hide avatar",
                                tint = EuthopiarColors.DestructiveText,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = if (canHideThis) "Hide" else if (isSelected) "Active" else "",
                    style = AppGlassTypography.caption.copy(
                        fontSize = 10.sp,
                        color = if (canHideThis) EuthopiarColors.DestructiveText else Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (unlockedGiftAvatars.isNotEmpty()) {
        ProfileStudioGiftAvatarsRail(
            unlockedGiftAvatars = unlockedGiftAvatars,
            selectedAvatarId = selectedAvatarId,
            profileManager = profileManager,
            existingProfileId = existingProfileId,
            onSelectAvatar = onSelectAvatar,
            onRequestTransfer = onRequestTransfer,
        )
    }

    if (unlockedPixelBanners.isNotEmpty()) {
        ProfileStudioPixelBannersRail(
            unlockedPixelBanners = unlockedPixelBanners,
            selectedBannerKey = selectedBannerKey,
            profileManager = profileManager,
            existingProfileId = existingProfileId,
            onSelectBanner = onSelectBanner,
            onRequestTransfer = onRequestTransfer,
        )
    }

    if (avatarError != null) {
        Spacer(modifier = Modifier.height(Dimens.spacing8))
        Text(
            text = avatarError,
            style = AppGlassTypography.caption.copy(color = EuthopiarColors.DestructiveText)
        )
    }
}

@Composable
private fun ProfileStudioGiftAvatarsRail(
    unlockedGiftAvatars: List<com.kuneplay.app.core.gifts.UnlockedCosmeticItem>,
    selectedAvatarId: String,
    profileManager: ProfileManager,
    existingProfileId: String?,
    onSelectAvatar: (String) -> Unit,
    onRequestTransfer: (slot: String, key: String, promptMsg: String) -> Unit,
) {
    Spacer(modifier = Modifier.height(18.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(GoldAccent.copy(alpha = 0.85f))
            )
            Text(
                text = "Collector avatars",
                style = AppGlassTypography.sectionLabel
            )
            Text(
                text = "${unlockedGiftAvatars.size}",
                style = AppGlassTypography.caption.tabularNumbers().copy(
                    fontSize = 11.sp,
                    color = GoldAccent.copy(alpha = 0.85f)
                )
            )
        }
        Text(
            text = "1 per profile",
            style = AppGlassTypography.caption.copy(
                fontSize = 11.sp,
                color = EuthopiarColors.TextWhite45
            )
        )
    }
    Spacer(modifier = Modifier.height(10.dp))
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(unlockedGiftAvatars, key = { it.key }) { gifted ->
            val isSelected = selectedAvatarId == gifted.key
            val wornByOther = profileManager.findProfileWearingAvatar(
                avatarKey = gifted.key,
                excludeProfileId = existingProfileId
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(68.dp)
            ) {
                Box(
                    modifier = Modifier.size(62.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AvatarWithThinRing(
                        avatarId = gifted.key,
                        avatarSize = 54.dp,
                        ringGap = 3.dp,
                        ringBorderWidth = if (isSelected) 2.dp else 0.75.dp,
                        ringColor = if (wornByOther != null) {
                            EuthopiarGlassTokens.HairlineBorder
                        } else {
                            GoldAccent.copy(alpha = 0.45f)
                        },
                        isSelected = isSelected,
                        showSelectedCheck = true,
                        isAvatarOption = true,
                        modifier = Modifier.graphicsLayer {
                            alpha = if (wornByOther != null && !isSelected) 0.68f else 1f
                        },
                        onClick = {
                            if (wornByOther != null) {
                                onRequestTransfer(
                                    "avatar_preset",
                                    gifted.key,
                                    "${gifted.label} is currently equipped on ${wornByOther.name}. Move it here? Only one profile can wear a gifted avatar at a time."
                                )
                            } else {
                                onSelectAvatar(gifted.key)
                            }
                        }
                    )
                    if (wornByOther != null && !isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(EuthopiarColors.Background)
                                .border(0.75.dp, GoldAccent.copy(alpha = 0.55f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = "On ${wornByOther.name}",
                                tint = GoldAccent,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = if (wornByOther != null) {
                        "On ${wornByOther.name}"
                    } else {
                        gifted.label.replace("Premium Avatar ", "Edition ")
                    },
                    style = AppGlassTypography.caption.copy(
                        fontSize = 10.sp,
                        color = when {
                            wornByOther != null -> GoldAccent.copy(alpha = 0.90f)
                            isSelected -> Color.White
                            else -> EuthopiarColors.TextWhite54
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ProfileStudioPixelBannersRail(
    unlockedPixelBanners: List<com.kuneplay.app.core.gifts.UnlockedCosmeticItem>,
    selectedBannerKey: String?,
    profileManager: ProfileManager,
    existingProfileId: String?,
    onSelectBanner: (String?) -> Unit,
    onRequestTransfer: (slot: String, key: String, promptMsg: String) -> Unit,
) {
    Spacer(modifier = Modifier.height(Dimens.spacing20))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(GoldAccent.copy(alpha = 0.85f))
            )
            Text(
                text = "Pixel scenes",
                style = AppGlassTypography.sectionLabel
            )
            Text(
                text = "${unlockedPixelBanners.size}",
                style = AppGlassTypography.caption.tabularNumbers().copy(
                    fontSize = 11.sp,
                    color = GoldAccent.copy(alpha = 0.85f)
                )
            )
        }
        val selectedBannerLabel = selectedBannerKey?.let { key ->
            unlockedPixelBanners.firstOrNull { it.key == key }?.label
                ?: com.kuneplay.app.data.gifts.PixelArtCatalog.resolveBanner(key).title
        }
        Text(
            text = selectedBannerLabel ?: "None",
            style = AppGlassTypography.caption.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (selectedBannerKey.isNullOrBlank()) {
                    EuthopiarColors.TextWhite45
                } else {
                    GoldAccent.copy(alpha = 0.92f)
                }
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    Spacer(modifier = Modifier.height(10.dp))

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(key = "none_banner") {
            val noneSelected = selectedBannerKey.isNullOrBlank()
            Column(
                modifier = Modifier
                    .width(104.dp)
                    .clip(ShapeL)
                    .background(Color(0xFF101117))
                    .border(
                        width = if (noneSelected) 1.5.dp else EuthopiarGlassTokens.HairlineWidth,
                        color = if (noneSelected) Color.White else EuthopiarGlassTokens.HairlineBorder,
                        shape = ShapeL
                    )
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClick = { onSelectBanner(null) }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                        .background(EuthopiarColors.SurfaceLow),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Minimal",
                        style = AppGlassTypography.caption.copy(
                            fontSize = 11.sp,
                            color = EuthopiarColors.TextWhite45
                        )
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = "None",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = if (noneSelected) Color.White else EuthopiarColors.TextWhite82
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (noneSelected) "Active" else "Dark chrome",
                        style = AppGlassTypography.caption.copy(
                            fontSize = 10.sp,
                            color = if (noneSelected) GoldAccent else EuthopiarColors.TextWhite45
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        items(unlockedPixelBanners, key = { it.key }) { slotItem ->
            val isBannerSelected = selectedBannerKey == slotItem.key
            val bannerOwner = profileManager.findProfileWearingCosmetic(
                slot = "pixel_banner",
                key = slotItem.key,
                excludeProfileId = existingProfileId
            )
            val resolvedMeta = remember(slotItem.key, slotItem.label) {
                com.kuneplay.app.data.gifts.PixelArtCatalog.resolveBanner(slotItem.key, slotItem.label)
            }
            Column(
                modifier = Modifier
                    .width(216.dp)
                    .clip(ShapeL)
                    .background(Color(0xFF101117))
                    .border(
                        width = if (isBannerSelected) 1.5.dp else EuthopiarGlassTokens.HairlineWidth,
                        color = if (isBannerSelected) Color.White else EuthopiarGlassTokens.HairlineBorder,
                        shape = ShapeL
                    )
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClick = {
                            if (bannerOwner != null) {
                                onRequestTransfer(
                                    "pixel_banner",
                                    slotItem.key,
                                    "${slotItem.label} is currently worn by ${bannerOwner.name}. Move it here? Only one profile can equip a pixel scene at a time."
                                )
                            } else {
                                onSelectBanner(if (isBannerSelected) null else slotItem.key)
                            }
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                ) {
                    com.kuneplay.app.ui.gifts.PixelArtBannerBackdrop(
                        bannerKey = slotItem.key,
                        animate = isBannerSelected,
                        topScrimAlpha = 0.08f,
                        bottomScrimAlpha = 0.22f,
                        horizontalLeftScrimAlpha = 0.14f,
                        showBottomAccentHairline = isBannerSelected,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (isBannerSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Selected",
                                tint = EuthopiarColors.TextDark,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    } else if (bannerOwner != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(ShapeFull)
                                .background(Color.Black.copy(alpha = 0.68f))
                                .border(
                                    EuthopiarGlassTokens.HairlineWidth,
                                    GoldAccent.copy(alpha = 0.50f),
                                    ShapeFull
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "On ${bannerOwner.name}",
                                style = AppGlassTypography.caption.copy(
                                    fontSize = 10.sp,
                                    color = GoldAccent
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = resolvedMeta.title,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = if (isBannerSelected) Color.White else EuthopiarColors.TextWhite88
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isBannerSelected -> "Active on this profile"
                            bannerOwner != null -> "Tap to move here"
                            else -> resolvedMeta.subtitle.removePrefix("Animated ").ifBlank { "Pixel scene" }
                        },
                        style = AppGlassTypography.caption.copy(
                            fontSize = 11.sp,
                            color = if (isBannerSelected) {
                                GoldAccent.copy(alpha = 0.92f)
                            } else {
                                EuthopiarColors.TextWhite54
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

@Composable
private fun ProfileStudioNameFieldSection(
    name: String,
    onNameChange: (String) -> Unit,
    onClearName: () -> Unit,
    isNameFocused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    validationError: String?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Profile name",
            style = AppGlassTypography.sectionLabel
        )

        Text(
            text = "${name.length}/20",
            style = AppGlassTypography.caption.copy(
                fontSize = 11.sp,
                color = EuthopiarColors.TextWhite45
            ).tabularNumbers(),
            modifier = Modifier.semantics {
                this.contentDescription = if (name.length >= 18) {
                    "${name.length} of 20 characters, approaching limit"
                } else {
                    "${name.length} of 20 characters"
                }
            }
        )
    }

    Spacer(modifier = Modifier.height(Dimens.spacing8))

    val fieldBorderColor = when {
        validationError != null -> EuthopiarColors.DestructiveText
        isNameFocused -> EuthopiarColors.HairlineBorderActive
        else -> EuthopiarGlassTokens.HairlineBorder
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.buttonHeight)
            .clip(ShapeM)
            .background(EuthopiarColors.SurfaceSubtle)
            .border(EuthopiarGlassTokens.HairlineWidth, fieldBorderColor, ShapeM)
            .padding(start = Dimens.spacing16, end = Dimens.spacing4),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (name.isEmpty()) {
                    Text(
                        text = "Living Room",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 15.sp,
                            color = EuthopiarColors.TextWhite42
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = onNameChange,
                    singleLine = true,
                    cursorBrush = SolidColor(Color.White),
                    textStyle = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 15.sp,
                        color = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFocusChanged(it.isFocused) }
                )
            }

            if (name.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClickLabel = "Clear text",
                            onClick = onClearName
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear",
                        tint = EuthopiarColors.TextWhite54,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                }
            }
        }
    }

    if (validationError != null) {
        Spacer(modifier = Modifier.height(Dimens.spacing4))
        Text(
            text = validationError,
            style = AppGlassTypography.caption.copy(color = EuthopiarColors.DestructiveText),
            modifier = Modifier.padding(start = Dimens.spacing4)
        )
    }
}

@Composable
private fun ProfileStudioRoleSelectorSection(
    selectedRole: ProfileType,
    roleDropdownExpanded: Boolean,
    onToggleDropdown: () -> Unit,
    onDismissDropdown: () -> Unit,
    onSelectRole: (ProfileType) -> Unit,
    reduceMotion: Boolean,
) {
    val density = LocalDensity.current
    Text(
        text = "Profile role",
        style = AppGlassTypography.sectionLabel
    )

    Spacer(modifier = Modifier.height(Dimens.spacing8))

    var fieldWidthPx by remember { mutableStateOf(0) }
    var isRolePopupRendered by remember { mutableStateOf(false) }
    val rolePopupProgress = remember { Animatable(0f) }

    val chevronRotation by animateFloatAsState(
        targetValue = if (roleDropdownExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
        label = "chevronRotation"
    )

    LaunchedEffect(roleDropdownExpanded, reduceMotion) {
        if (roleDropdownExpanded) {
            isRolePopupRendered = true
            if (reduceMotion) {
                rolePopupProgress.snapTo(1f)
            } else {
                rolePopupProgress.animateTo(1f, EuthopiarMotionTokens.SpringDialogScale)
            }
        } else if (isRolePopupRendered) {
            if (reduceMotion) {
                rolePopupProgress.snapTo(0f)
                isRolePopupRendered = false
            } else {
                rolePopupProgress.animateTo(0f, tween(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint))
                isRolePopupRendered = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.spacing56)
                .onGloballyPositioned { fieldWidthPx = it.size.width }
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    role = Role.DropdownList,
                    onClick = onToggleDropdown
                )
                .clip(ShapeM)
                .background(EuthopiarColors.SurfaceSubtle)
                .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeM)
                .padding(horizontal = Dimens.spacing16),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = selectedRole.displayName,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 18.sp,
                        color = Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing2))
                Text(
                    text = selectedRole.description,
                    style = AppGlassTypography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing8))

            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "Select role",
                tint = EuthopiarColors.TextWhite54,
                modifier = Modifier
                    .size(Dimens.iconM)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }

        if (isRolePopupRendered) {
            val progress = rolePopupProgress.value
            val menuAlpha = progress.coerceIn(0f, 1f)
            val menuScale = if (reduceMotion) 1f else EuthopiarMotionTokens.PopoverInitialScale + (1f - EuthopiarMotionTokens.PopoverInitialScale) * progress
            val menuTranslationY = if (reduceMotion) 0f else (1f - progress) * with(density) { (-6).dp.toPx() }

            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, with(density) { 60.dp.roundToPx() }),
                onDismissRequest = onDismissDropdown,
                properties = PopupProperties(focusable = true)
            ) {
                Box(
                    modifier = Modifier
                        .then(if (fieldWidthPx > 0) Modifier.width(with(density) { fieldWidthPx.toDp() }) else Modifier.fillMaxWidth())
                        .graphicsLayer {
                            alpha = menuAlpha
                            scaleX = menuScale
                            scaleY = menuScale
                            translationY = menuTranslationY
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                        .euthopiarGlassCard(
                            shape = ShapeM,
                            useSpecularBrush = true
                        )
                        .padding(vertical = Dimens.spacing4)
                ) {
                    Column {
                        ProfileType.entries.forEachIndexed { index, roleOption ->
                            val isSelected = selectedRole == roleOption
                            val itemInteractionSource = remember { MutableInteractionSource() }
                            val isItemPressed by itemInteractionSource.collectIsPressedAsState()
                            val itemScale by animateFloatAsState(
                                targetValue = if (isItemPressed && !reduceMotion) 0.98f else 1f,
                                animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
                                label = "roleItemScale_${roleOption.name}"
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .graphicsLayer {
                                        scaleX = itemScale
                                        scaleY = itemScale
                                    }
                                    .clickable(
                                        interactionSource = itemInteractionSource,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = { onSelectRole(roleOption) }
                                    )
                                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = roleOption.displayName,
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.sp,
                                            color = Color.White
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = roleOption.description,
                                        style = AppGlassTypography.caption,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                                    Box(
                                        modifier = Modifier
                                            .size(Dimens.spacing20)
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = EuthopiarColors.TextDark,
                                            modifier = Modifier.size(Dimens.iconXS)
                                        )
                                    }
                                }
                            }

                            if (index < ProfileType.entries.size - 1) {
                                HorizontalDivider(
                                    thickness = EuthopiarGlassTokens.HairlineWidth,
                                    color = EuthopiarGlassTokens.HairlineDivider,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing16)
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
private fun ProfileStudioTogglesSection(
    isKids: Boolean,
    onKidsChange: (Boolean) -> Unit,
    isPinSet: Boolean,
    onPinToggle: (Boolean) -> Unit,
    onChangePin: () -> Unit,
    onRemovePin: () -> Unit,
    reduceMotion: Boolean,
    showCosmeticsTease: Boolean,
    previewProfileName: String,
    onExploreGiftBox: () -> Unit,
) {
    HairlineDivider()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spacing12),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = Dimens.spacing12)
        ) {
            Text(
                text = "Kids profile",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(Dimens.spacing2))
            Text(
                text = "Filter catalog for younger viewers",
                style = AppGlassTypography.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        ProfileGlassToggle(
            checked = isKids,
            onCheckedChange = onKidsChange
        )
    }

    HairlineDivider()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spacing12),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = Dimens.spacing12)
        ) {
            Text(
                text = "PIN lock",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(Dimens.spacing2))
            Text(
                text = "Require a 4-digit PIN to switch in",
                style = AppGlassTypography.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        ProfileGlassToggle(
            checked = isPinSet,
            onCheckedChange = onPinToggle
        )
    }

    AnimatedVisibility(
        visible = isPinSet,
        enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)),
        exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Dimens.spacing12),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            ProfileGlassPill(
                text = "Change PIN",
                onClick = onChangePin,
                visualHeight = Dimens.spacing32,
                fontSize = 12
            )

            ProfileGlassPill(
                text = "Remove PIN",
                onClick = onRemovePin,
                visualHeight = Dimens.spacing32,
                fontSize = 12
            )
        }
    }

    if (showCosmeticsTease) {
        Spacer(modifier = Modifier.height(Dimens.spacing16))
        com.kuneplay.app.ui.gifts.ProfileCosmeticsTeaseBanner(
            previewProfileName = previewProfileName,
            onExploreGiftBox = onExploreGiftBox
        )
    }
}

@Composable
private fun ProfileStudioPinnedFooter(
    isEditing: Boolean,
    isSaving: Boolean,
    canDelete: Boolean,
    onSave: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Dimens.spacing24)
    ) {
        HairlineDivider()

        Spacer(modifier = Modifier.height(Dimens.spacing12))

        ProfileWhitePillButton(
            text = if (isEditing) "Save changes" else "Create profile",
            onClick = onSave,
            isLoading = isSaving
        )

        if (canDelete) {
            Spacer(modifier = Modifier.height(Dimens.spacing8))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                        role = Role.Button,
                        onClickLabel = "Delete profile",
                        onClick = onDeleteClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Delete profile",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        color = EuthopiarColors.DestructiveText
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.spacing20))
    }
}
