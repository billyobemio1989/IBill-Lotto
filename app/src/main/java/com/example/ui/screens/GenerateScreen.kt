package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LockDocument
import com.example.data.TicketDocument
import com.example.domain.LottoGame
import com.example.domain.PoolGenerator
import com.example.ui.MainViewModel
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.GameSelectorWrap
import com.example.ui.components.ShuffledPoolGrid
import com.example.ui.components.SortedLineBox
import com.example.ui.components.System12NoticeCard
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberDeep
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberInk
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GenerateScreen(
    selectedGame: LottoGame,
    drawsAnalyzed: Int,
    locksByGame: Map<LottoGame, LockDocument>,
    latestTicketForGame: TicketDocument?,
    nowMillis: Long,
    isGenerating: Boolean,
    onSelectGame: (LottoGame) -> Unit,
    onGenerateClick: () -> Unit,
    onOpenTickets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lockedGames = locksByGame.entries
        .filter { (_, lock) ->
            PoolGenerator.isLockActive(lock.lockedAt?.toDate()?.time, nowMillis)
        }
        .map { it.key }
        .toSet()

    val currentLock = locksByGame[selectedGame]
    val remainingMillis = PoolGenerator.remainingLockMillis(
        lockedAtMillis = currentLock?.lockedAt?.toDate()?.time,
        nowMillis = nowMillis,
    )
    val isLocked = remainingMillis > 0L
    val shuffled = latestTicketForGame?.shuffledInts()
    val sorted = latestTicketForGame?.sortedInts().orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Wrapped game selector — zero horizontal scrolling at 375 px
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "SELECT PCSO GAME",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            GameSelectorWrap(
                selectedGame = selectedGame,
                lockedGames = lockedGames,
                onSelectGame = onSelectGame,
            )
        }

        // Draw schedule metadata line
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = CharcoalSurface,
            border = BorderStroke(1.dp, OutlineSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedGame.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = selectedGame.drawSchedule,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GraphiteSurface,
                    border = BorderStroke(1.dp, OutlineSubtle),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = "%,d".format(drawsAnalyzed),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AmberBright,
                        )
                        Text(
                            text = "draws loaded",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = TextSecondary,
                        )
                    }
                }
            }
        }

        // Hero System 12 Pool Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(AmberGold.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.35f),
                            radius = size.width * 0.65f,
                        )
                    )
                }
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = CharcoalSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (shuffled != null) AmberGold.copy(alpha = 0.45f) else OutlineSubtle,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pool_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (shuffled != null) "LATEST POOL · SHUFFLED" else "READY TO GENERATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (shuffled != null) AmberGold else TextSecondary,
                            )
                            Text(
                                text = if (shuffled != null) {
                                    latestTicketForGame?.generatedAt?.toDate()?.time?.let {
                                        MainViewModel.formatManilaDateTime(it)
                                    } ?: "Just now"
                                } else {
                                    "12 unique numbers (1–${selectedGame.maxNumber})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = GraphiteSurface,
                        ) {
                            Text(
                                text = "SYS 12",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = AmberBright,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + scaleIn(initialScale = 0.96f),
                    ) {
                        ShuffledPoolGrid(numbers = shuffled)
                    }

                    if (sorted.isNotEmpty()) {
                        SortedLineBox(
                            sortedNumbers = sorted,
                            modifier = Modifier.testTag("sorted_line_box"),
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, OutlineSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Weighted sampling (all draws + last 100) via SecureRandom. Past 6-number winners are excluded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        // System 12 Cost Notice
        System12NoticeCard()

        // Generate Action or 24h Lock Panel
        if (isLocked) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AmberDeep.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lock_status_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = AmberGold,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${selectedGame.shortLabel} locked for 24 hours",
                            style = MaterialTheme.typography.titleSmall,
                            color = AmberBright,
                        )
                    }
                    Text(
                        text = PoolGenerator.formatCountdown(remainingMillis),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        color = TextPrimary,
                        modifier = Modifier.testTag("lock_countdown_text"),
                    )
                    Text(
                        text = "One pool per game per 24 hours, enforced on the server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    OutlinedButton(
                        onClick = onOpenTickets,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .height(48.dp)
                            .testTag("view_in_tickets_button"),
                    ) {
                        Text(
                            text = "View in My Tickets",
                            color = AmberBright,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = AmberBright,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        } else {
            Button(
                onClick = onGenerateClick,
                enabled = !isGenerating && drawsAnalyzed > 0,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberGold,
                    contentColor = AmberInk,
                    disabledContainerColor = GraphiteSurface,
                    disabledContentColor = TextSecondary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("generate_pool_button"),
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        color = AmberInk,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.generating_cta),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Casino,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.generate_cta),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        // Compact method summary card (no LLM claim)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = CharcoalSurface,
            border = BorderStroke(1.dp, OutlineSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = AmberGold,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp),
                )
                Text(
                    text = "p = 6/${selectedGame.maxNumber} · Smoothed rate (all + last 100, prior 50p) · Weighted sample without replacement · Redraws if any past 6-number win is inside the pool.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        DisclaimerBanner()
        Spacer(modifier = Modifier.height(8.dp))
    }
}
