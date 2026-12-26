package com.kuneplay.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.data.auth.ProtectedAction
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import kotlinx.coroutines.launch

@Composable
fun GuestSignInPromptDialog(
    action: ProtectedAction,
    onSignInClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = Dimens.spacing24)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .clip(ShapeL)
                .background(EuthopiarColors.SurfaceLow)
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeL)
                .padding(Dimens.spacing20)
                .testTag("guest_signin_prompt_dialog"),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = action.title,
                style = AppTypography.titleMedium.copy(
                    color = EuthopiarColors.TextWhite96,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Text(
                text = action.message,
                style = AppTypography.bodyMedium.copy(
                    color = EuthopiarColors.TextWhite72
                )
            )
            Spacer(modifier = Modifier.height(Dimens.spacing4))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("guest_prompt_dismiss_button")
                ) {
                    Text(
                        text = "Nanti Saja",
                        style = AppTypography.labelLarge.copy(color = EuthopiarColors.TextWhite72)
                    )
                }
                Button(
                    onClick = onSignInClick,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = EuthopiarColors.TextDark
                    ),
                    modifier = Modifier.testTag("guest_prompt_signin_button")
                ) {
                    Text(
                        text = "Masuk / Daftar",
                        style = AppTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
fun ResetPasswordDialog(
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syncManager = remember { SupabaseSyncManager.getInstance(context) }

    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = EuthopiarColors.TextWhite96,
        unfocusedTextColor = EuthopiarColors.TextWhite96,
        focusedBorderColor = EuthopiarColors.HairlineBorderActive,
        unfocusedBorderColor = EuthopiarColors.HairlineBorder,
        focusedContainerColor = EuthopiarColors.SurfaceSubtle,
        unfocusedContainerColor = EuthopiarColors.SurfaceSubtle,
        cursorColor = Color.White,
        focusedLabelColor = EuthopiarColors.TextWhite82,
        unfocusedLabelColor = EuthopiarColors.TextWhite54
    )

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = Dimens.spacing24)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .clip(ShapeL)
                .background(EuthopiarColors.SurfaceLow)
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeL)
                .padding(Dimens.spacing20)
                .testTag("reset_password_dialog"),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Icon(
                imageVector = Icons.Outlined.LockReset,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "Buat Kata Sandi Baru",
                style = AppTypography.titleMedium.copy(
                    color = EuthopiarColors.TextWhite96,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Text(
                text = "Masukkan kata sandi baru minimal 6 karakter untuk akun Kuneplay Anda.",
                style = AppTypography.bodySmall.copy(color = EuthopiarColors.TextWhite72)
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = AppTypography.bodySmall.copy(color = EuthopiarColors.DestructiveText)
                )
            }

            OutlinedTextField(
                value = newPassword,
                onValueChange = {
                    newPassword = it
                    errorMessage = null
                },
                label = { Text("Kata sandi baru") },
                singleLine = true,
                enabled = !isSaving,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showPassword) "Sembunyikan kata sandi" else "Tampilkan kata sandi"
                        )
                    }
                },
                colors = fieldColors,
                shape = ShapeM,
                modifier = Modifier.fillMaxWidth().testTag("reset_new_password_input")
            )

            OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    errorMessage = null
                },
                label = { Text("Konfirmasi kata sandi baru") },
                singleLine = true,
                enabled = !isSaving,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = fieldColors,
                shape = ShapeM,
                modifier = Modifier.fillMaxWidth().testTag("reset_confirm_password_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSaving
                ) {
                    Text("Batal", style = AppTypography.labelLarge.copy(color = EuthopiarColors.TextWhite72))
                }
                Button(
                    onClick = {
                        when {
                            newPassword.length < 6 -> errorMessage = "Kata sandi minimal 6 karakter."
                            newPassword != confirmPassword -> errorMessage = "Konfirmasi kata sandi tidak cocok."
                            else -> {
                                isSaving = true
                                errorMessage = null
                                scope.launch {
                                    val res = syncManager.completePasswordReset(newPassword)
                                    isSaving = false
                                    res.fold(
                                        onSuccess = { onSuccess() },
                                        onFailure = { errorMessage = it.message ?: "Gagal memperbarui kata sandi." }
                                    )
                                }
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = EuthopiarColors.TextDark
                    ),
                    modifier = Modifier.testTag("reset_password_submit_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = EuthopiarColors.TextDark,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Simpan", style = AppTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}
