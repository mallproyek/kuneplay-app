package com.kuneplay.app.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.core.sync.supabase.SupabaseSignUpResult
import com.kuneplay.app.data.auth.AuthAccessGate
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.util.findActivity
import kotlinx.coroutines.launch

private enum class AuthTab {
    SIGN_IN,
    SIGN_UP,
    FORGOT_PASSWORD
}

@Composable
fun AuthScreen(
    onAuthenticated: () -> Unit,
    onContinueAsGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val syncManager = remember { SupabaseSyncManager.getInstance(context) }

    val isSupabaseConfigured = remember(syncManager) { syncManager.isConfigured() }
    // Google Sign-In button is strictly hidden (not an error) when GOOGLE_WEB_CLIENT_ID is blank.
    val showGoogleButton = remember(syncManager) { syncManager.isGoogleSignInConfigured() }
    val statusBanner by AuthAccessGate.statusBannerMessage.collectAsState()

    var currentTab by remember { mutableStateOf(AuthTab.SIGN_IN) }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    val submit: () -> Unit = {
        focusManager.clearFocus()
        errorMessage = null
        successMessage = null
        AuthAccessGate.consumeStatusBanner()

        val cleanEmail = email.trim()
        when (currentTab) {
            AuthTab.SIGN_IN -> {
                if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
                    errorMessage = "Masukkan alamat email yang valid."
                } else if (password.isBlank()) {
                    errorMessage = "Masukkan kata sandi Anda."
                } else {
                    isLoading = true
                    scope.launch {
                        val res = syncManager.signInWithEmail(cleanEmail, password)
                        isLoading = false
                        res.fold(
                            onSuccess = { onAuthenticated() },
                            onFailure = { errorMessage = it.message ?: "Gagal masuk. Periksa kembali email dan kata sandi Anda." }
                        )
                    }
                }
            }
            AuthTab.SIGN_UP -> {
                if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
                    errorMessage = "Masukkan alamat email yang valid."
                } else if (password.length < 6) {
                    errorMessage = "Kata sandi minimal 6 karakter."
                } else if (password != confirmPassword) {
                    errorMessage = "Konfirmasi kata sandi tidak cocok."
                } else {
                    isLoading = true
                    scope.launch {
                        val res = syncManager.signUpWithEmail(cleanEmail, password, displayName.trim().ifBlank { null })
                        isLoading = false
                        res.fold(
                            onSuccess = { outcome ->
                                when (outcome) {
                                    is SupabaseSignUpResult.Authenticated -> onAuthenticated()
                                    is SupabaseSignUpResult.ConfirmationRequired -> {
                                        successMessage = "Akun berhasil dibuat. Periksa email ${outcome.email} untuk konfirmasi sebelum masuk."
                                        currentTab = AuthTab.SIGN_IN
                                        password = ""
                                        confirmPassword = ""
                                    }
                                }
                            },
                            onFailure = { errorMessage = it.message ?: "Gagal membuat akun baru." }
                        )
                    }
                }
            }
            AuthTab.FORGOT_PASSWORD -> {
                if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
                    errorMessage = "Masukkan alamat email akun Anda yang valid."
                } else {
                    isLoading = true
                    scope.launch {
                        val res = syncManager.requestPasswordReset(cleanEmail)
                        isLoading = false
                        res.fold(
                            onSuccess = {
                                successMessage = "Tautan reset kata sandi telah dikirim ke $cleanEmail. Buka tautan tersebut untuk membuat kata sandi baru."
                            },
                            onFailure = { errorMessage = it.message ?: "Gagal mengirim tautan reset kata sandi." }
                        )
                    }
                }
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = EuthopiarColors.TextWhite96,
        unfocusedTextColor = EuthopiarColors.TextWhite96,
        focusedBorderColor = EuthopiarColors.HairlineBorderActive,
        unfocusedBorderColor = EuthopiarColors.HairlineBorder,
        focusedContainerColor = EuthopiarColors.SurfaceSubtle,
        unfocusedContainerColor = EuthopiarColors.SurfaceSubtle,
        cursorColor = Color.White,
        focusedLabelColor = EuthopiarColors.TextWhite82,
        unfocusedLabelColor = EuthopiarColors.TextWhite54,
        focusedLeadingIconColor = EuthopiarColors.TextWhite82,
        unfocusedLeadingIconColor = EuthopiarColors.TextWhite54,
        focusedTrailingIconColor = EuthopiarColors.TextWhite82,
        unfocusedTrailingIconColor = EuthopiarColors.TextWhite54
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0A0D),
                        Color(0xFF050507),
                        Color.Black
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Official Brand Header (monochrome white K monogram, no recolor)
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(EuthopiarColors.SurfaceLow)
                        .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.kuneplay_mark_transparent),
                        contentDescription = stringResource(id = R.string.app_name),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(Dimens.spacing16))

                Text(
                    text = stringResource(id = R.string.app_name),
                    style = AppTypography.headlineSmall.copy(
                        color = EuthopiarColors.TextWhite96,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )
                )
                Text(
                    text = "STREAMING",
                    style = AppTypography.labelSmall.copy(
                        color = EuthopiarColors.TextWhite54,
                        letterSpacing = 3.sp
                    )
                )

                Spacer(modifier = Modifier.height(Dimens.spacing24))

                // Main Auth Glass Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShapeL)
                        .background(EuthopiarColors.SurfaceLow.copy(alpha = 0.88f))
                        .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeL)
                        .padding(Dimens.spacing20),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                ) {
                    if (currentTab != AuthTab.FORGOT_PASSWORD) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ShapeM)
                                .background(EuthopiarColors.SurfaceSubtle)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AuthModeSegment(
                                text = "Masuk",
                                selected = currentTab == AuthTab.SIGN_IN,
                                testTag = "auth_tab_sign_in",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    currentTab = AuthTab.SIGN_IN
                                    errorMessage = null
                                    successMessage = null
                                }
                            )
                            AuthModeSegment(
                                text = "Daftar",
                                selected = currentTab == AuthTab.SIGN_UP,
                                testTag = "auth_tab_sign_up",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    currentTab = AuthTab.SIGN_UP
                                    errorMessage = null
                                    successMessage = null
                                }
                            )
                        }
                    } else {
                        Text(
                            text = "Lupa Kata Sandi",
                            style = AppTypography.titleMedium.copy(
                                color = EuthopiarColors.TextWhite96,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "Masukkan email akun Anda. Kami akan mengirimkan tautan untuk mengatur ulang kata sandi.",
                            style = AppTypography.bodySmall.copy(color = EuthopiarColors.TextWhite72)
                        )
                    }

                    // Session expired / status notice
                    val bannerText = statusBanner
                    AnimatedVisibility(visible = !bannerText.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                        AuthFeedbackBanner(
                            message = bannerText.orEmpty(),
                            isError = false
                        )
                    }

                    AnimatedVisibility(visible = !errorMessage.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                        AuthFeedbackBanner(
                            message = errorMessage.orEmpty(),
                            isError = true
                        )
                    }

                    AnimatedVisibility(visible = !successMessage.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                        AuthFeedbackBanner(
                            message = successMessage.orEmpty(),
                            isError = false
                        )
                    }

                    if (!isSupabaseConfigured) {
                        AuthFeedbackBanner(
                            message = "Autentikasi Supabase belum dikonfigurasi. Anda tetap dapat melanjutkan sebagai Tamu.",
                            isError = true
                        )
                    }

                    if (currentTab == AuthTab.SIGN_UP) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Nama tampilan (opsional)") },
                            leadingIcon = { Icon(Icons.Outlined.PersonOutline, contentDescription = null) },
                            singleLine = true,
                            enabled = !isLoading && !isGoogleLoading,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            colors = fieldColors,
                            shape = ShapeM,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_name_input")
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                        },
                        label = { Text("Email") },
                        leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                        singleLine = true,
                        enabled = !isLoading && !isGoogleLoading,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = if (currentTab == AuthTab.FORGOT_PASSWORD) ImeAction.Done else ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { if (currentTab == AuthTab.FORGOT_PASSWORD) submit() }
                        ),
                        colors = fieldColors,
                        shape = ShapeM,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_email_input")
                    )

                    if (currentTab != AuthTab.FORGOT_PASSWORD) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                errorMessage = null
                            },
                            label = { Text("Kata sandi") },
                            leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier.testTag("auth_password_visibility_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (passwordVisible) "Sembunyikan kata sandi" else "Tampilkan kata sandi"
                                    )
                                }
                            },
                            singleLine = true,
                            enabled = !isLoading && !isGoogleLoading,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = if (currentTab == AuthTab.SIGN_IN) ImeAction.Done else ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { if (currentTab == AuthTab.SIGN_IN) submit() }
                            ),
                            colors = fieldColors,
                            shape = ShapeM,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_password_input")
                        )
                    }

                    if (currentTab == AuthTab.SIGN_UP) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                errorMessage = null
                            },
                            label = { Text("Konfirmasi kata sandi") },
                            leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                            singleLine = true,
                            enabled = !isLoading && !isGoogleLoading,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            colors = fieldColors,
                            shape = ShapeM,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_confirm_password_input")
                        )
                    }

                    if (currentTab == AuthTab.SIGN_IN) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            TextButton(
                                onClick = {
                                    currentTab = AuthTab.FORGOT_PASSWORD
                                    errorMessage = null
                                    successMessage = null
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("auth_forgot_password_button")
                            ) {
                                Text(
                                    text = "Lupa kata sandi?",
                                    style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite72)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = submit,
                        enabled = !isLoading && !isGoogleLoading && isSupabaseConfigured,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = EuthopiarColors.TextDark,
                            disabledContainerColor = Color.White.copy(alpha = 0.25f),
                            disabledContentColor = EuthopiarColors.TextWhite54
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("auth_submit_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = EuthopiarColors.TextDark,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = when (currentTab) {
                                    AuthTab.SIGN_IN -> "Masuk"
                                    AuthTab.SIGN_UP -> "Daftar Akun"
                                    AuthTab.FORGOT_PASSWORD -> "Kirim Tautan Reset"
                                },
                                style = AppTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    if (currentTab == AuthTab.FORGOT_PASSWORD) {
                        TextButton(
                            onClick = {
                                currentTab = AuthTab.SIGN_IN
                                errorMessage = null
                                successMessage = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("auth_back_to_signin_button")
                        ) {
                            Text(
                                text = "Kembali ke halaman Masuk",
                                style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite82)
                            )
                        }
                    }

                    // Google button is strictly hidden when GOOGLE_WEB_CLIENT_ID is empty (not an error).
                    if (showGoogleButton && currentTab != AuthTab.FORGOT_PASSWORD) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f), color = EuthopiarColors.HairlineDividerSubtle)
                            Text("atau", style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite54))
                            HorizontalDivider(modifier = Modifier.weight(1f), color = EuthopiarColors.HairlineDividerSubtle)
                        }

                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                successMessage = null
                                if (activity == null) {
                                    errorMessage = "Tidak dapat membuka login Google di layar ini."
                                    return@OutlinedButton
                                }
                                isGoogleLoading = true
                                scope.launch {
                                    val res = syncManager.signInWithGoogle(activity)
                                    isGoogleLoading = false
                                    res.fold(
                                        onSuccess = { onAuthenticated() },
                                        onFailure = { errorMessage = it.message ?: "Gagal masuk dengan Google." }
                                    )
                                }
                            },
                            enabled = !isLoading && !isGoogleLoading,
                            shape = CircleShape,
                            border = androidx.compose.foundation.BorderStroke(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("auth_google_button")
                        ) {
                            if (isGoogleLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_google_logo),
                                    contentDescription = "Google",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(Dimens.spacing8))
                                Text(
                                    text = "Lanjutkan dengan Google",
                                    style = AppTypography.labelLarge.copy(color = EuthopiarColors.TextWhite96)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing16))

                TextButton(
                    onClick = {
                        errorMessage = null
                        successMessage = null
                        AuthAccessGate.consumeStatusBanner()
                        scope.launch {
                            syncManager.enterGuestMode()
                            onContinueAsGuest()
                        }
                    },
                    enabled = !isLoading && !isGoogleLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("auth_guest_button")
                ) {
                    Text(
                        text = "Lanjutkan sebagai Tamu",
                        style = AppTypography.labelLarge.copy(
                            color = EuthopiarColors.TextWhite82,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }

                Text(
                    text = "Mode Tamu hanya dapat menjelajahi beranda, pencarian, dan halaman detail. Data tamu hanya tersimpan lokal.",
                    style = AppTypography.bodySmall.copy(
                        color = EuthopiarColors.TextWhite42,
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier.padding(horizontal = Dimens.spacing12)
                )
            }
        }
    }
}

@Composable
private fun AuthModeSegment(
    text: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(ShapeM)
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = AppTypography.labelLarge.copy(
                color = if (selected) EuthopiarColors.TextDark else EuthopiarColors.TextWhite72,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}

@Composable
private fun AuthFeedbackBanner(
    message: String,
    isError: Boolean
) {
    val bgColor = if (isError) EuthopiarColors.DestructiveSurface else Color(0xFF132A20)
    val fgColor = if (isError) EuthopiarColors.DestructiveText else Color(0xFF6EE7B7)
    val icon = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircleOutline

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(bgColor)
            .border(Dimens.HairlineWidth, fgColor.copy(alpha = 0.35f), ShapeM)
            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = message,
            style = AppTypography.bodySmall.copy(color = fgColor),
            modifier = Modifier.weight(1f)
        )
    }
}
