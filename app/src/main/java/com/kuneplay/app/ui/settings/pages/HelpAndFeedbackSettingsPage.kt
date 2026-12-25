package com.kuneplay.app.ui.settings.pages

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.core.telemetry.*
import com.kuneplay.app.data.preferences.PreferencesRepository
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import com.kuneplay.app.data.telemetry.AppCrashReporter
import com.kuneplay.app.ui.settings.components.*
import com.kuneplay.app.ui.theme.*
import kotlinx.coroutines.launch

private val StatusAnsweredMint = Color(0xFF6EF2B7)
private val StatusOpenCyan = Color(0xFF46D2FF)
private val StatusErrorRose = Color(0xFFFF7EB6)

/**
 * Settings -> Help & Feedback
 *
 * Monochrome Editorial Liquid Glass surface matching Euthopiar's Settings system:
 * - Guided modal forms for Bug Reports (auto-attaches device/version/plugins), Feature Requests,
 *   and Private Support Tickets.
 * - Live 2-way "My Support Tickets" inbox for signed-in Google users (receives replies sent from
 *   Discord #admin-alerts or Euthopiar Studio directly inside the app).
 * - Transparent Automatic Crash Reporting toggle with zero-PII guarantee.
 * - Live official community links hydrated from Cloudflare Worker `/ecosystem/config`.
 */
@Composable
fun HelpAndFeedbackSettingsPage(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember(context) { PreferencesRepository.getInstance(context) }
    val syncManager = remember(context) { SupabaseSyncManager.getInstance(context) }
    val session by syncManager.sessionFlow.collectAsState()
    val crashReportingEnabled by prefsRepo.crashReportingEnabled.collectAsState(initial = true)

    var activeFormKind by remember { mutableStateOf<FeedbackKind?>(null) }
    var selectedTicket by remember { mutableStateOf<UserSupportTicket?>(null) }
    var tickets by remember { mutableStateOf<List<UserSupportTicket>>(emptyList()) }
    var isLoadingTickets by remember { mutableStateOf(false) }
    var ticketsError by remember { mutableStateOf<String?>(null) }
    var ecosystemLinks by remember { mutableStateOf(EcosystemLinks()) }
    var pendingCrashes by remember { mutableIntStateOf(AppCrashReporter.pendingCrashCount(context)) }
    val diagnostics = remember(context) { AppCrashReporter.collectDiagnostics(context) }

    fun openExternalUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            onShowMessage("Could not open link")
        }
    }

    fun reloadTickets() {
        if (session == null) {
            tickets = emptyList()
            ticketsError = null
            return
        }
        scope.launch {
            isLoadingTickets = true
            ticketsError = null
            val token = syncManager.giftClient.getValidAccessToken()
            if (token.isNullOrBlank()) {
                isLoadingTickets = false
                ticketsError = "Sign in again to refresh your support tickets."
                return@launch
            }
            FeedbackHubClient.fetchMyTickets(token)
                .onSuccess { list ->
                    tickets = list
                    selectedTicket?.let { current ->
                        selectedTicket = list.firstOrNull { it.id == current.id } ?: current
                    }
                }
                .onFailure { err ->
                    ticketsError = err.message ?: "Unable to load tickets right now."
                }
            isLoadingTickets = false
        }
    }

    LaunchedEffect(Unit) {
        ecosystemLinks = FeedbackHubClient.fetchEcosystemLinks()
        pendingCrashes = AppCrashReporter.pendingCrashCount(context)
    }

    LaunchedEffect(session?.userId) {
        if (session != null) reloadTickets() else tickets = emptyList()
    }

    SettingsScaffold(
        title = "Help & Feedback",
        onBack = onBack,
        modifier = modifier,
        overlay = {
            activeFormKind?.let { kind ->
                FeedbackComposerDialog(
                    kind = kind,
                    isSignedIn = session != null,
                    diagnostics = diagnostics,
                    onDismiss = { activeFormKind = null },
                    onSubmit = { title, body, steps, contact ->
                        val token = if (session != null) syncManager.giftClient.getValidAccessToken() else null
                        val req = FeedbackSubmitRequest(
                            kind = kind.wireName,
                            title = title,
                            body = body,
                            stepsToReproduce = steps.takeIf { it.isNotBlank() },
                            contactHandle = contact.takeIf { it.isNotBlank() },
                            platform = "mobile",
                            appVersion = diagnostics.appVersion,
                            versionCode = diagnostics.versionCode,
                            deviceModel = diagnostics.deviceModel,
                            androidSdk = diagnostics.androidSdk,
                            activePlugins = diagnostics.activePlugins,
                            breadcrumbs = diagnostics.breadcrumbs,
                            installHash = diagnostics.installHash,
                        )
                        val result = FeedbackHubClient.submitFeedback(req, token)
                        result.onSuccess { resp ->
                            val toast = when (kind) {
                                FeedbackKind.BUG -> "Bug report sent (${resp.shortCode})"
                                FeedbackKind.FEATURE -> "Feature idea posted (${resp.shortCode})"
                                FeedbackKind.TICKET -> "Ticket opened (${resp.shortCode})"
                            }
                            onShowMessage(toast)
                            if (session != null) reloadTickets()
                        }
                        result
                    },
                )
            }

            selectedTicket?.let { ticket ->
                TicketConversationDialog(
                    ticket = ticket,
                    onDismiss = { selectedTicket = null },
                    onSendReply = { message ->
                        val token = syncManager.giftClient.getValidAccessToken()
                            ?: return@TicketConversationDialog Result.failure(IllegalStateException("Please sign in again."))
                        val res = FeedbackHubClient.replyToTicket(ticket.id, message, token)
                        res.onSuccess { reply ->
                            val updated = ticket.copy(
                                status = "open",
                                replies = ticket.replies + reply,
                            )
                            selectedTicket = updated
                            tickets = tickets.map { if (it.id == ticket.id) updated else it }
                        }
                        res
                    },
                )
            }
        },
    ) { hazeState ->
        // Section 1: Guided Feedback & Support Forms
        OpenSettingsSectionHeader(title = "Send Feedback")

        OpenSettingsRow(
            title = "Report a Bug",
            subtitle = "Auto-attaches app version, device & active plugins — posted straight to our bug tracker",
            onClick = { activeFormKind = FeedbackKind.BUG },
            trailingContent = {
                FeedbackRowChevron(icon = Icons.Outlined.BugReport)
            },
        )

        OpenSettingsRow(
            title = "Request a Feature",
            subtitle = "Share an idea directly to Discord #feature-requests with community voting",
            onClick = { activeFormKind = FeedbackKind.FEATURE },
            trailingContent = {
                FeedbackRowChevron(icon = Icons.Outlined.Lightbulb)
            },
        )

        OpenSettingsRow(
            title = "Open Private Support Ticket",
            subtitle = if (session != null) {
                "Private 1-on-1 help for gifts, sync or billing — replies appear right here in-app"
            } else {
                "Bantuan privat untuk hadiah, sinkronisasi, atau akun (hanya terlihat oleh Anda & admin Kuneplay)"
            },
            onClick = { activeFormKind = FeedbackKind.TICKET },
            trailingContent = {
                FeedbackRowChevron(icon = Icons.Outlined.SupportAgent)
            },
        )

        // Section 2: 2-Way In-App Support Tickets
        Spacer(modifier = Modifier.height(Dimens.spacing8))
        OpenSettingsSectionHeader(title = "My Support Tickets")

        if (session == null) {
            OpenSettingsRow(
                title = "Sign in to track replies in-app",
                subtitle = "Signed-in Google accounts can view ticket status and read support replies right here.",
                trailingContent = {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Dimens.spacing8),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        isLoadingTickets -> "Checking for replies…"
                        ticketsError != null -> ticketsError ?: ""
                        tickets.isEmpty() -> "No submissions linked to your account yet"
                        else -> "${tickets.size} submission${if (tickets.size == 1) "" else "s"}"
                    },
                    style = AppGlassTypography.caption.copy(
                        color = if (ticketsError != null) StatusErrorRose else SettingsTokens.TextWhite54,
                    ),
                    modifier = Modifier.weight(1f),
                )
                SettingsPillButton(
                    text = "Refresh",
                    isLoading = isLoadingTickets,
                    onClick = { reloadTickets() },
                )
            }

            if (tickets.isNotEmpty()) {
                tickets.forEach { item ->
                    val statusLabel = when (item.status.lowercase()) {
                        "answered" -> "Replied"
                        "resolved", "closed" -> "Resolved"
                        "in_progress" -> "In Progress"
                        else -> "Open"
                    }
                    val statusColor = when (item.status.lowercase()) {
                        "answered", "resolved" -> StatusAnsweredMint
                        "closed" -> SettingsTokens.TextWhite54
                        else -> StatusOpenCyan
                    }
                    val kindTag = when (item.kind.lowercase()) {
                        "bug" -> "Bug"
                        "feature" -> "Feature"
                        else -> "Ticket"
                    }
                    val replyHint = if (item.replies.isNotEmpty()) {
                        "${item.replies.size} repl${if (item.replies.size == 1) "y" else "ies"}"
                    } else {
                        "Tap to view"
                    }
                    OpenSettingsRow(
                        title = item.title,
                        subtitle = "${item.shortCode} · $kindTag · $replyHint",
                        titleBadge = {
                            StatusDotPill(text = statusLabel, color = statusColor)
                        },
                        onClick = { selectedTicket = item },
                        trailingContent = {
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = SettingsTokens.TextWhite42,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            } else {
                HorizontalDivider(
                    thickness = SettingsTokens.HairlineWidth,
                    color = SettingsTokens.HairlineDivider,
                )
            }
        }

        // Section 3: Automatic Crash Reporting & Privacy
        Spacer(modifier = Modifier.height(Dimens.spacing8))
        OpenSettingsSectionHeader(title = "Diagnostics & Privacy")

        OpenSettingsToggleRow(
            title = "Automatic Crash Reporting",
            subtitle = "Sends anonymous stack traces and screen trail on next launch so crashes get fixed fast. Zero emails, tokens, or watch history ever leave your phone.",
            checked = crashReportingEnabled,
            onCheckedChange = { enabled ->
                AppCrashReporter.setEnabledSync(context, enabled)
                scope.launch {
                    prefsRepo.setCrashReportingEnabled(enabled)
                    if (enabled) {
                        AppCrashReporter.flushPendingAsync(context, initialDelayMs = 200L)
                    }
                }
            },
            hazeState = hazeState,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.spacing12),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsMetadataChip(
                text = if (pendingCrashes == 0) "Crash queue synced" else "$pendingCrashes pending upload",
                hazeState = hazeState,
            )
            SettingsMetadataChip(
                text = "v${diagnostics.appVersion}",
                hazeState = hazeState,
            )
        }

        // Section 4: Official Community Links (Live from /ecosystem/config)
        Spacer(modifier = Modifier.height(Dimens.spacing8))
        OpenSettingsSectionHeader(title = "Community Channels")

        OpenSettingsRow(
            title = "Discord Community",
            subtitle = "Live help, #support-hub forms, releases & Member perks",
            onClick = { openExternalUrl(ecosystemLinks.discord) },
            trailingContent = {
                FeedbackRowChevron(icon = Icons.Outlined.Forum)
            },
        )

        OpenSettingsRow(
            title = "Telegram Channel",
            subtitle = "Release drops & quick announcements (@Euthopiar)",
            onClick = { openExternalUrl(ecosystemLinks.telegram) },
            trailingContent = {
                FeedbackRowChevron(icon = Icons.Outlined.Send)
            },
        )

        OpenSettingsRow(
            title = "GitHub Issues",
            subtitle = "Public technical issue tracker & open-source changelog",
            onClick = { openExternalUrl(ecosystemLinks.githubIssues) },
            trailingContent = {
                FeedbackRowChevron(icon = Icons.Outlined.OpenInNew)
            },
        )
    }
}

@Composable
private fun FeedbackRowChevron(icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SettingsTokens.TextWhite54,
            modifier = Modifier.size(18.dp),
        )
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = SettingsTokens.TextWhite42,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun StatusDotPill(text: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .border(0.5.dp, color.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = text,
            style = AppGlassTypography.caption.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = color,
            ),
        )
    }
}

@Composable
private fun FeedbackComposerDialog(
    kind: FeedbackKind,
    isSignedIn: Boolean,
    diagnostics: com.kuneplay.app.data.telemetry.AppDiagnosticsSnapshot,
    onDismiss: () -> Unit,
    onSubmit: suspend (title: String, body: String, steps: String, contact: String) -> Result<FeedbackSubmitResponse>,
) {
    val scope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submittedCode by remember { mutableStateOf<String?>(null) }

    val heading = when (kind) {
        FeedbackKind.BUG -> "Report a Bug"
        FeedbackKind.FEATURE -> "Request a Feature"
        FeedbackKind.TICKET -> "Open Private Support Ticket"
    }
    val titlePlaceholder = when (kind) {
        FeedbackKind.BUG -> "e.g. Player stalls when switching audio track"
        FeedbackKind.FEATURE -> "e.g. Sleep timer inside the video player"
        FeedbackKind.TICKET -> "e.g. Missing supporter badge or sync issue"
    }
    val bodyPlaceholder = when (kind) {
        FeedbackKind.BUG -> "Describe what happened and what you expected…"
        FeedbackKind.FEATURE -> "Why would this help and how should it work?"
        FeedbackKind.TICKET -> "Share details privately (only visible to you & admins)…"
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ApplyWindowBlurEffect(enabled = !isAmoled)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20)
                .widthIn(max = 460.dp)
                .euthopiarGlassCard(shape = ShapeDialog)
                .padding(Dimens.spacing20),
        ) {
            if (submittedCode != null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = StatusAnsweredMint,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "Submitted · $submittedCode",
                            style = AppTypography.titleMedium.copy(
                                fontWeight = FontWeight.Medium,
                                color = EuthopiarColors.TextWhite96,
                            ),
                        )
                    }
                    Text(
                        text = when (kind) {
                            FeedbackKind.BUG -> "Your bug report and device diagnostics are logged for triage and synced to Discord #bug-reports."
                            FeedbackKind.FEATURE -> "Your idea is live in Discord #feature-requests so the community can upvote it."
                            FeedbackKind.TICKET -> if (isSignedIn) {
                                "Tiket privat Anda telah diteruskan ke Dukungan Kuneplay. Cek Tiket Dukungan Saya di sini untuk melihat balasan."
                            } else {
                                "Tiket privat Anda telah diteruskan ke Dukungan Kuneplay."
                            }
                        },
                        style = AppTypography.bodySmall.copy(color = SettingsTokens.TextWhite72),
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    SettingsPillButton(
                        text = "Done",
                        isSolidWhite = true,
                        fillMaxWidth = true,
                        onClick = onDismiss,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                ) {
                    Text(
                        text = heading,
                        style = AppTypography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = EuthopiarColors.TextWhite96,
                        ),
                    )

                    if (kind != FeedbackKind.FEATURE) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(0.5.dp, SettingsTokens.HairlineDivider, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = SettingsTokens.TextWhite54,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Auto-attached: ${diagnostics.shortSummaryLabel()}",
                                style = AppGlassTypography.caption.copy(color = SettingsTokens.TextWhite72),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    GlassInputField(
                        label = "Title",
                        value = title,
                        onValueChange = { title = it.take(100); errorMsg = null },
                        placeholder = titlePlaceholder,
                        singleLine = true,
                    )

                    GlassInputField(
                        label = "Details",
                        value = body,
                        onValueChange = { body = it.take(2000); errorMsg = null },
                        placeholder = bodyPlaceholder,
                        singleLine = false,
                        minLines = 3,
                    )

                    if (kind == FeedbackKind.BUG) {
                        GlassInputField(
                            label = "Steps to Reproduce (Optional)",
                            value = steps,
                            onValueChange = { steps = it.take(1000) },
                            placeholder = "1. Open…  2. Tap…",
                            singleLine = false,
                            minLines = 2,
                        )
                    }

                    if (kind == FeedbackKind.TICKET && !isSignedIn) {
                        GlassInputField(
                            label = "Discord @handle or Email (Optional)",
                            value = contact,
                            onValueChange = { contact = it.take(100) },
                            placeholder = "How should we reach back out?",
                            singleLine = true,
                        )
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg!!,
                            style = AppGlassTypography.caption.copy(color = StatusErrorRose),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    ) {
                        SettingsPillButton(
                            text = "Cancel",
                            enabled = !isSubmitting,
                            modifier = Modifier.weight(1f),
                            fillMaxWidth = true,
                            onClick = onDismiss,
                        )
                        SettingsPillButton(
                            text = when (kind) {
                                FeedbackKind.BUG -> "Send Bug"
                                FeedbackKind.FEATURE -> "Post Idea"
                                FeedbackKind.TICKET -> "Open Ticket"
                            },
                            isSolidWhite = true,
                            isLoading = isSubmitting,
                            enabled = !isSubmitting,
                            modifier = Modifier.weight(1f),
                            fillMaxWidth = true,
                            onClick = {
                                val t = title.trim()
                                val b = body.trim()
                                if (t.length < 3 || b.length < 5) {
                                    errorMsg = "Please add a short title and a few words describing the issue."
                                    return@SettingsPillButton
                                }
                                scope.launch {
                                    isSubmitting = true
                                    errorMsg = null
                                    onSubmit(t, b, steps.trim(), contact.trim())
                                        .onSuccess { resp -> submittedCode = resp.shortCode }
                                        .onFailure { err -> errorMsg = err.message ?: "Submission failed. Please try again." }
                                    isSubmitting = false
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketConversationDialog(
    ticket: UserSupportTicket,
    onDismiss: () -> Unit,
    onSendReply: suspend (String) -> Result<TicketReplyItem>,
) {
    val scope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current
    var replyText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ApplyWindowBlurEffect(enabled = !isAmoled)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20)
                .widthIn(max = 460.dp)
                .heightIn(max = 580.dp)
                .euthopiarGlassCard(shape = ShapeDialog)
                .padding(Dimens.spacing20),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ticket.title,
                        style = AppTypography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = EuthopiarColors.TextWhite96,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${ticket.shortCode} · ${ticket.status.replaceFirstChar { it.uppercaseChar() }}",
                        style = AppGlassTypography.caption.copy(color = SettingsTokens.TextWhite54),
                    )
                }
                SettingsPillButton(text = "Close", onClick = onDismiss)
            }

            HorizontalDivider(thickness = SettingsTokens.HairlineWidth, color = SettingsTokens.HairlineDivider)

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            ) {
                ConversationBubble(
                    sender = "You",
                    message = ticket.body,
                    isAdmin = false,
                )
                ticket.replies.forEach { reply ->
                    ConversationBubble(
                        sender = if (reply.senderRole == "admin") reply.senderLabel.ifBlank { "Dukungan Kuneplay" } else "You",
                        message = reply.message,
                        isAdmin = reply.senderRole == "admin",
                    )
                }
                if (ticket.replies.isEmpty()) {
                    Text(
                        text = "Menunggu balasan dari Dukungan Kuneplay. Anda dapat menambahkan detail kapan saja.",
                        style = AppGlassTypography.caption.copy(color = SettingsTokens.TextWhite54),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            if (ticket.status.lowercase() != "closed") {
                GlassInputField(
                    label = "Add Follow-Up",
                    value = replyText,
                    onValueChange = { replyText = it.take(1200); sendError = null },
                    placeholder = "Write a reply…",
                    singleLine = false,
                    minLines = 2,
                )
                if (!sendError.isNullOrBlank()) {
                    Text(
                        text = sendError!!,
                        style = AppGlassTypography.caption.copy(color = StatusErrorRose),
                    )
                }
                SettingsPillButton(
                    text = "Send Reply",
                    isSolidWhite = true,
                    isLoading = isSending,
                    enabled = !isSending && replyText.trim().length >= 2,
                    fillMaxWidth = true,
                    onClick = {
                        val msg = replyText.trim()
                        if (msg.length < 2) return@SettingsPillButton
                        scope.launch {
                            isSending = true
                            sendError = null
                            onSendReply(msg)
                                .onSuccess { replyText = "" }
                                .onFailure { err -> sendError = err.message ?: "Could not send reply." }
                            isSending = false
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ConversationBubble(
    sender: String,
    message: String,
    isAdmin: Boolean,
) {
    val bg = if (isAdmin) StatusAnsweredMint.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.06f)
    val border = if (isAdmin) StatusAnsweredMint.copy(alpha = 0.30f) else SettingsTokens.HairlineDivider
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(0.5.dp, border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = sender,
            style = AppGlassTypography.caption.copy(
                fontWeight = FontWeight.Medium,
                color = if (isAdmin) StatusAnsweredMint else SettingsTokens.TextWhite72,
            ),
        )
        Text(
            text = message,
            style = AppTypography.bodySmall.copy(color = EuthopiarColors.TextWhite96),
        )
    }
}

@Composable
private fun GlassInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    minLines: Int = 1,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = AppGlassTypography.caption.copy(
                fontWeight = FontWeight.Medium,
                color = SettingsTokens.TextWhite72,
            ),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(0.5.dp, SettingsTokens.HairlineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = AppTypography.bodySmall.copy(color = SettingsTokens.TextWhite42),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = if (singleLine) 1 else 6,
                textStyle = AppTypography.bodySmall.copy(color = EuthopiarColors.TextWhite96),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
