package com.kuneplay.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kuneplay.app.ui.gifts.PremiereSupportOverlayContent
import dev.chrisbanes.haze.HazeState

/**
 * 6-Hour Home Donation Reminder Popup backed by the unified fixed-height
 * Glass V2 [PremiereSupportOverlayContent] dialog with live payment verification.
 * Automatically suppressed on Home for active supporters.
 */
@Composable
fun DonationReminderDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onDismiss() }
        return
    }
    PremiereSupportOverlayContent(
        isReminderMode = true,
        hazeState = hazeState,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

