package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.OfficialResultDocument
import com.example.data.TicketDocument
import com.example.domain.LottoGame
import com.example.domain.MatchResult
import com.example.ui.MainViewModel
import com.example.ui.UiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MatchCountBadge
import com.example.ui.components.ShuffledPoolGrid
import com.example.ui.components.SortedLineBox
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberDeep
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TicketsScreen(
    ticketsState: UiState<List<TicketDocument>>,
    results: List<OfficialResultDocument>,
    filterGame: LottoGame?,
    onFilterChange: (LottoGame?) -> Unit,
    bestMatchForTicket: (TicketDocument, List<OfficialResultDocument>) -> Pair<OfficialResultDocument, MatchResult>?,
    onDeleteTicket: (String) -> Unit,
    onJumpToGenerate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDeleteTicket by remember { mutableStateOf<TicketDocument?>(null) }

    pendingDeleteTicket?.let { ticket ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_ticket_title),
            message = stringResource(R.string.delete_ticket_message),
            onConfirm = {
                onDeleteTicket(ticket.id)
                pendingDeleteTicket = null
            },
            onDismiss = { pendingDeleteTicket = null },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "MY SYSTEM 12 TICKETS",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChipButton(
                        label = "All",
                        selected = filterGame == null,
                        onClick = { onFilterChange(null) },
                        testTag = "ticket_filter_all",
                    )
                    LottoGame.entries.forEach { game ->
                        FilterChipButton(
                            label = game.shortLabel,
                            selected = filterGame == game,
                            onClick = { onFilterChange(game) },
                            testTag = "ticket_filter_${game.gameKey}",
                        )
                    }
                }
            }
        }

        when (ticketsState) {
            is UiState.Loading -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = AmberGold)
                        Text(
                            text = "Loading saved tickets…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = ticketsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            is UiState.Success -> {
                val filtered = if (filterGame == null) {
                    ticketsState.data
                } else {
                    ticketsState.data.filter { it.gameKey == filterGame.gameKey }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.ConfirmationNumber,
                            title = if (filterGame == null) "No saved tickets yet" else "No ${filterGame.shortLabel} tickets yet",
                            subtitle = "Generate your daily System 12 pool and it will appear here synced to Cloud Firestore.",
                            actionLabel = "Go to Generate",
                            onAction = onJumpToGenerate,
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { ticket ->
                        val game = LottoGame.fromGameKey(ticket.gameKey)
                        val best = bestMatchForTicket(ticket, results)
                        val matchedSet = best?.second?.matchedNumbers?.toSet().orEmpty()

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = CharcoalSurface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if ((best?.second?.matchCount ?: 0) >= 3) AmberGold.copy(alpha = 0.6f) else OutlineSubtle,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ticket_card_${ticket.id}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = AmberDeep,
                                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
                                        ) {
                                            Text(
                                                text = game?.shortLabel ?: ticket.gameKey,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = AmberBright,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = ticket.generatedAt?.toDate()?.time?.let {
                                                    MainViewModel.formatManilaDateTime(it)
                                                } ?: "Pending sync",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                            )
                                            Text(
                                                text = "System 12 · 924 combos · ~₱23,100",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                                color = TextSecondary.copy(alpha = 0.8f),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteTicket = ticket },
                                        modifier = Modifier.testTag("delete_ticket_${ticket.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Delete ticket",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }

                                ShuffledPoolGrid(
                                    numbers = ticket.shuffledInts(),
                                    matchedSet = matchedSet,
                                    compact = true,
                                )

                                SortedLineBox(
                                    sortedNumbers = ticket.sortedInts(),
                                    matchedSet = matchedSet,
                                )

                                if (best != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Best vs ${best.first.drawDate}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                        )
                                        MatchCountBadge(matchCount = best.second.matchCount)
                                    }
                                } else {
                                    Text(
                                        text = "Add an official ${game?.shortLabel ?: ""} draw result on the Results tab to check matches.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            DisclaimerBanner()
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FilterChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AmberDeep else CharcoalSurface,
        border = BorderStroke(1.dp, if (selected) AmberGold else OutlineSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            color = if (selected) AmberBright else TextPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}
