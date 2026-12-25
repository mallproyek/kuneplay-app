package com.kuneplay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.kuneplay.app.data.preferences.SectionLabelStyle
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.ShapeXS
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.TextSecondary
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions

/**
 * Modern Multi-Style Section Header supporting AccentBar, Eyebrow, and RuleLine styles.
 * Dynamically adapts its vertical rhythm and typography across all 3 CardScaleMode sizes.
 */
@Composable
fun SectionHeader(
    title: String,
    style: SectionLabelStyle,
    subtitle: String? = null,
    eyebrow: String? = null,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
    actionLabel: String = androidx.compose.ui.res.stringResource(com.kuneplay.app.R.string.action_see_all)
) {
    val windowDimensions = rememberWindowDimensions()
    val scaleMode = LocalCardScaleMode.current

    val topSpacing = CardDimensions.railTopSpacing(scaleMode)
    val bottomSpacing = CardDimensions.headerToCardsSpacing(scaleMode)
    val titleFontSize = CardDimensions.sectionTitleFontSize(scaleMode)
    val subtitleFontSize = CardDimensions.sectionSubtitleFontSize(scaleMode)
    val hasSubtitle = !subtitle.isNullOrBlank()
    val accentBarHeight = CardDimensions.sectionAccentBarHeight(scaleMode, hasSubtitle)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .adaptiveHorizontalSafePadding(
                baseStart = windowDimensions.horizontalMargin,
                baseEnd = windowDimensions.horizontalMargin
            )
            .padding(top = topSpacing, bottom = bottomSpacing),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (style) {
            SectionLabelStyle.AccentBar -> {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(Dimens.spacing4)
                            .height(accentBarHeight)
                            .clip(ShapeXS)
                            .background(Accent)
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing12))
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = title,
                            style = AppTypography.titleLarge.copy(
                                fontSize = titleFontSize,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.015).em
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (hasSubtitle) {
                            Spacer(modifier = Modifier.height(Dimens.spacing2))
                            Text(
                                text = subtitle.orEmpty(),
                                style = AppTypography.bodySmall.copy(fontSize = subtitleFontSize),
                                color = EuthopiarColors.TextWhite72,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (onSeeAll != null) {
                    SectionHeaderSeeAllButton(actionLabel = actionLabel, title = title, onSeeAll = onSeeAll)
                }
            }

            SectionLabelStyle.Eyebrow -> {
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.Center
                ) {
                    if (!eyebrow.isNullOrBlank()) {
                        Text(
                            text = eyebrow,
                            style = AppTypography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(Dimens.spacing2))
                    }
                    Text(
                        text = title,
                        style = AppTypography.titleLarge.copy(
                            fontSize = titleFontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.015).em
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (hasSubtitle) {
                        Spacer(modifier = Modifier.height(Dimens.spacing2))
                        Text(
                            text = subtitle.orEmpty(),
                            style = AppTypography.bodySmall.copy(fontSize = subtitleFontSize),
                            color = EuthopiarColors.TextWhite72,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (onSeeAll != null) {
                    SectionHeaderSeeAllButton(actionLabel = actionLabel, title = title, onSeeAll = onSeeAll)
                }
            }

            SectionLabelStyle.RuleLine -> {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = AppTypography.titleLarge.copy(
                                fontSize = titleFontSize,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.015).em
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { heading() }
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing12))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(Dimens.StrokeWidth)
                                .clip(ShapeXS)
                                .background(EuthopiarColors.HairlineDivider)
                        )
                        if (onSeeAll != null) {
                            Spacer(modifier = Modifier.width(Dimens.spacing12))
                            SectionHeaderSeeAllButton(actionLabel = actionLabel, title = title, onSeeAll = onSeeAll)
                        }
                    }
                    if (hasSubtitle) {
                        Spacer(modifier = Modifier.height(Dimens.spacing2))
                        Text(
                            text = subtitle.orEmpty(),
                            style = AppTypography.bodySmall.copy(fontSize = subtitleFontSize),
                            color = EuthopiarColors.TextWhite72,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Backward-compatible SectionHeader overload.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
    actionLabel: String = androidx.compose.ui.res.stringResource(com.kuneplay.app.R.string.action_see_all)
) {
    SectionHeader(
        title = title,
        style = SectionLabelStyle.AccentBar,
        subtitle = null,
        eyebrow = null,
        modifier = modifier,
        onSeeAll = onSeeAll,
        actionLabel = actionLabel
    )
}

@Composable
private fun SectionHeaderSeeAllButton(
    actionLabel: String,
    title: String,
    onSeeAll: () -> Unit
) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .clip(ShapeS)
            .tvFocusable(shape = ShapeS)
            .pressable(
                role = Role.Button,
                onClickLabel = "$actionLabel $title",
                onClick = onSeeAll
            )
            .padding(horizontal = Dimens.spacing4),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = actionLabel,
            style = AppTypography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
