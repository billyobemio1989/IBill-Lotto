package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.LottoGame
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberDeep
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberInk
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OutlineStrong
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LottoBall(
    number: Int?,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    muted: Boolean = false,
    diameter: Dp = 48.dp,
    fontSize: TextUnit = 17.sp,
) {
    val label = number?.let { "%02d".format(it) } ?: "—"
    val bgBrush = when {
        highlighted -> Brush.verticalGradient(listOf(AmberBright, AmberGold))
        number == null -> Brush.verticalGradient(listOf(CharcoalSurface, CharcoalSurface))
        muted -> Brush.verticalGradient(listOf(GraphiteSurface, CharcoalSurface))
        else -> Brush.verticalGradient(listOf(GraphiteSurface.copy(alpha = 0.95f), CharcoalSurface))
    }
    val borderColor = when {
        highlighted -> AmberBright
        number == null -> OutlineSubtle
        muted -> OutlineSubtle
        else -> AmberGold.copy(alpha = 0.55f)
    }
    val textColor = when {
        highlighted -> AmberInk
        number == null -> TextSecondary.copy(alpha = 0.45f)
        muted -> TextSecondary
        else -> TextPrimary
    }

    Box(
        modifier = modifier
            .size(diameter)
            .clip(CircleShape)
            .background(bgBrush)
            .border(if (highlighted) 2.dp else 1.5.dp, borderColor, CircleShape)
            .semantics {
                contentDescription = if (number == null) {
                    "Empty slot"
                } else if (highlighted) {
                    "Matched number $number"
                } else {
                    "Number $number"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = fontSize,
            color = textColor,
            maxLines = 1,
        )
    }
}

/**
 * Responsive 4x3 grid of System 12 balls that fits cleanly on 375 px widths with zero horizontal scroll.
 */
@Composable
fun ShuffledPoolGrid(
    numbers: List<Int>?,
    matchedSet: Set<Int> = emptySet(),
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val items: List<Int?> = if (numbers != null && numbers.size == LottoGame.POOL_SIZE) {
        numbers
    } else {
        List(LottoGame.POOL_SIZE) { null }
    }
    val rows = items.chunked(4)
    val gap = if (compact) 8.dp else 12.dp
    val fontSize = if (compact) 14.sp else 18.sp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowItems.forEach { num ->
                    val isMatched = num != null && num in matchedSet
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        val ballShapeModifier = if (compact) {
                            Modifier
                                .fillMaxWidth(0.86f)
                                .aspectRatio(1f)
                        } else {
                            Modifier
                                .fillMaxWidth(0.82f)
                                .aspectRatio(1f)
                        }
                        val bgBrush = when {
                            isMatched -> Brush.verticalGradient(listOf(AmberBright, AmberGold))
                            num == null -> Brush.verticalGradient(listOf(CharcoalSurface, CharcoalSurface))
                            matchedSet.isNotEmpty() -> Brush.verticalGradient(listOf(GraphiteSurface, CharcoalSurface))
                            else -> Brush.verticalGradient(listOf(GraphiteSurface, CharcoalSurface))
                        }
                        val borderColor = when {
                            isMatched -> AmberBright
                            num == null -> OutlineSubtle
                            matchedSet.isNotEmpty() -> OutlineSubtle
                            else -> AmberGold.copy(alpha = 0.6f)
                        }
                        val textColor = when {
                            isMatched -> AmberInk
                            num == null -> TextSecondary.copy(alpha = 0.4f)
                            matchedSet.isNotEmpty() -> TextSecondary
                            else -> TextPrimary
                        }
                        Box(
                            modifier = ballShapeModifier
                                .clip(CircleShape)
                                .background(bgBrush)
                                .border(if (isMatched) 2.dp else 1.5.dp, borderColor, CircleShape)
                                .semantics {
                                    contentDescription = when {
                                        num == null -> "Empty number slot"
                                        isMatched -> "Matched number $num"
                                        else -> "Number $num"
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = num?.let { "%02d".format(it) } ?: "—",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = if (isMatched) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = fontSize,
                                color = textColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SortedLineBox(
    sortedNumbers: List<Int>,
    matchedSet: Set<Int> = emptySet(),
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, OutlineSubtle),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "SORTED ORDER",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                sortedNumbers.forEachIndexed { idx, num ->
                    val isMatched = num in matchedSet
                    val suffix = if (idx < sortedNumbers.lastIndex) " ·" else ""
                    Text(
                        text = "%02d%s".format(num, suffix),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (isMatched) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp,
                        color = if (isMatched) AmberBright else TextPrimary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameSelectorWrap(
    selectedGame: LottoGame,
    lockedGames: Set<LottoGame>,
    onSelectGame: (LottoGame) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LottoGame.entries.forEach { game ->
            val selected = game == selectedGame
            val isLocked = game in lockedGames
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.02f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "gamePillScale",
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) AmberDeep else CharcoalSurface,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) AmberGold else OutlineSubtle,
                ),
                modifier = Modifier
                    .scale(scale)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectGame(game) }
                    .testTag("game_chip_${game.gameKey}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = game.shortLabel,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (selected) AmberBright else TextPrimary,
                        maxLines = 1,
                    )
                    if (isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = if (selected) AmberGold else TextSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun System12NoticeCard(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmberDeep.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Paid,
                contentDescription = null,
                tint = AmberGold,
                modifier = Modifier.size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = stringResource(R.string.system_12_notice_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = AmberBright,
                )
                Text(
                    text = stringResource(R.string.system_12_notice_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                )
            }
        }
    }
}

@Composable
fun DisclaimerBanner(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CharcoalSurface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, OutlineSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("odds_disclaimer_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp),
            )
            Text(
                text = stringResource(R.string.odds_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CharcoalSurface,
        border = BorderStroke(1.dp, OutlineSubtle),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(GraphiteSurface)
                    .border(1.dp, OutlineStrong, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AmberGold,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberGold,
                        contentColor = AmberInk,
                    ),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_delete_button"),
            ) {
                Text(
                    text = "Delete",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel", color = TextSecondary)
            }
        },
    )
}

@Composable
fun MatchCountBadge(matchCount: Int, modifier: Modifier = Modifier) {
    val strong = matchCount >= 3
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (strong) AmberDeep else GraphiteSurface,
        border = BorderStroke(1.dp, if (strong) AmberGold else OutlineSubtle),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$matchCount/6",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (strong) AmberBright else TextPrimary,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (matchCount == 1) "match" else "matches",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MaterialTheme.typography.bodySmall.fontFamily),
                color = if (strong) AmberBright else TextSecondary,
            )
        }
    }
}
