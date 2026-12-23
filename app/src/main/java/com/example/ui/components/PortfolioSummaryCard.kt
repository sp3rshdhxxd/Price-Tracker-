package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.PriceTrackerThemeTokens
import com.example.ui.theme.TabularPriceHero
import com.example.ui.theme.TabularPriceSubtle
import com.example.ui.viewmodel.PortfolioSummary
import com.example.ui.viewmodel.RefreshAllProgress
import com.example.util.IndianCurrencyFormatter
import kotlin.math.abs

@Composable
fun PortfolioSummaryCard(
    summary: PortfolioSummary,
    refreshProgress: RefreshAllProgress,
    onRefreshAll: () -> Unit,
    onCancelRefresh: () -> Unit,
    scopeLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val extended = PriceTrackerThemeTokens.extended
    val shape = RoundedCornerShape(24.dp)

    val isPriceUp = summary.netChangeInr > 0.005
    val isPriceDown = summary.netChangeInr < -0.005

    val deltaPillBg = when {
        isPriceUp -> extended.heroPriceUpBg
        isPriceDown -> extended.heroPriceDownBg
        else -> extended.heroChipSurface
    }
    val deltaPillText = when {
        isPriceUp -> extended.heroPriceUpText
        isPriceDown -> extended.heroPriceDownText
        else -> extended.heroOnSecondary
    }
    val deltaIcon = when {
        isPriceUp -> Icons.AutoMirrored.Rounded.TrendingUp
        isPriceDown -> Icons.AutoMirrored.Rounded.TrendingDown
        else -> Icons.AutoMirrored.Rounded.TrendingFlat
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .drawBehind {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(extended.heroStart, extended.heroEnd),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            extended.heroGlow.copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.08f),
                        radius = size.width * 0.72f,
                    ),
                    center = Offset(size.width * 0.92f, size.height * 0.08f),
                    radius = size.width * 0.72f,
                )
            }
            .padding(20.dp)
            .testTag("portfolio_summary_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top eyebrow + item count chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val eyebrowText = if (!scopeLabel.isNullOrBlank()) {
                    "${scopeLabel.uppercase()} • ${stringResource(R.string.summary_current_total).uppercase()}"
                } else {
                    stringResource(R.string.summary_current_total).uppercase()
                }
                Text(
                    text = eyebrowText,
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.heroOnSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = extended.heroChipSurface,
                ) {
                    val countText = if (summary.itemCount == 1) {
                        stringResource(R.string.summary_one_item_tracked)
                    } else {
                        stringResource(R.string.summary_items_tracked, summary.itemCount)
                    }
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.heroOnPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Current Total + Net Change badge
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = IndianCurrencyFormatter.formatInr(summary.currentTotalInr),
                    style = TabularPriceHero,
                    color = extended.heroOnPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("summary_current_total_value"),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = deltaPillBg,
                        modifier = Modifier.testTag("summary_net_change_badge"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = deltaIcon,
                                contentDescription = null,
                                tint = deltaPillText,
                                modifier = Modifier.size(16.dp),
                            )
                            val deltaLabel = if (abs(summary.netChangeInr) < 0.005) {
                                "${IndianCurrencyFormatter.formatInr(0.0)} (0.0%)"
                            } else {
                                "${IndianCurrencyFormatter.formatSignedDelta(summary.netChangeInr)} (${IndianCurrencyFormatter.formatSignedPercent(summary.netChangePercent)})"
                            }
                            Text(
                                text = deltaLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = deltaPillText,
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.summary_net_change),
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.heroOnSecondary,
                    )
                }
            }

            HorizontalDivider(color = extended.heroDivider, thickness = 1.dp)

            // Original Total baseline row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.summary_original_total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.heroOnSecondary,
                )
                Text(
                    text = IndianCurrencyFormatter.formatInr(summary.originalTotalInr),
                    style = TabularPriceSubtle,
                    color = extended.heroOnPrimary,
                    modifier = Modifier.testTag("summary_original_total_value"),
                )
            }

            // Refresh All action or sequential progress bar
            if (refreshProgress.isRefreshing) {
                val targetProgress = if (refreshProgress.totalCount > 0) {
                    refreshProgress.currentIndex.toFloat() / refreshProgress.totalCount.toFloat()
                } else {
                    0f
                }
                val animatedProgress by animateFloatAsState(
                    targetValue = targetProgress,
                    animationSpec = spring(),
                    label = "refresh_progress",
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extended.heroChipSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = extended.heroGlow,
                                )
                                Column {
                                    Text(
                                        text = stringResource(
                                            R.string.refresh_progress_label,
                                            refreshProgress.currentIndex,
                                            refreshProgress.totalCount,
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = extended.heroOnPrimary,
                                        modifier = Modifier.testTag("refresh_all_progress_text"),
                                    )
                                    AnimatedVisibility(visible = refreshProgress.currentProductName.isNotBlank()) {
                                        Text(
                                            text = refreshProgress.currentProductName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extended.heroOnSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = onCancelRefresh,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("cancel_refresh_all_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_cancel_refresh),
                                    tint = extended.heroOnSecondary,
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(50)),
                            color = extended.heroGlow,
                            trackColor = extended.heroDivider,
                            strokeCap = StrokeCap.Round,
                        )
                    }
                }
            } else {
                Button(
                    onClick = onRefreshAll,
                    enabled = summary.itemCount > 0,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 13.dp, horizontal = 18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extended.heroGlow,
                        contentColor = extended.heroStart,
                        disabledContainerColor = extended.heroChipSurface,
                        disabledContentColor = extended.heroOnSecondary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("refresh_all_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_refresh_all),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
