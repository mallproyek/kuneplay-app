package com.kuneplay.app.ui.gifts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable

internal fun openSupportUrlWithClipboardFallback(
    context: Context,
    url: String,
    clipboardLabel: String,
    onMessage: (String) -> Unit,
) {
    val cleanUrl = url.trim()
    if (cleanUrl.isEmpty()) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(clipboardLabel, cleanUrl))
            onMessage("Support link copied to clipboard")
        }.onFailure {
            onMessage("Unable to open support link")
        }
    }
}

/**
 * Delegates directly to the unified fixed-height Glass V2 [PremiereSupportDialog]
 * so every support entry point shares identical visuals and real payment verification.
 */
@Composable
fun SupportProviderChooserDialog(
    userEmail: String? = null,
    onDismiss: () -> Unit,
    onProviderOpened: (() -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null,
) {
    PremiereSupportDialog(
        isReminderMode = false,
        userEmailOverride = userEmail,
        onDismiss = onDismiss,
        onProviderOpened = onProviderOpened,
        onShowMessage = onShowMessage,
    )
}

