package com.kuneplay.app.ui.settings.pages

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kuneplay.app.ui.components.LocalSnackbarController
import com.kuneplay.app.ui.settings.components.OpenSettingsSectionHeader
import com.kuneplay.app.ui.settings.components.SettingsScaffold
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.tv.TvCompanionPanel

@Composable
fun TvCompanionSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarController = LocalSnackbarController.current

    SettingsScaffold(
        title = "Kuneplay TV",
        onBack = onBack,
        modifier = modifier
    ) { _ ->
        OpenSettingsSectionHeader(title = "TV Companion & Remote")

        Spacer(modifier = Modifier.height(Dimens.spacing12))

        TvCompanionPanel(
            onShowMessage = { msg -> snackbarController.show(msg) }
        )

        Spacer(modifier = Modifier.height(Dimens.spacing24))
    }
}
