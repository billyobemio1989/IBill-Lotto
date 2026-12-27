package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.OfficialResultDocument
import com.example.data.TicketDocument
import com.example.domain.LottoGame
import com.example.ui.MainViewModel
import com.example.ui.TicketMatchSummary
import com.example.ui.UiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GameSelectorWrap
import com.example.ui.components.MatchCountBadge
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
    resultsState: UiState<List<OfficialResultDocument>>,
    tickets: List<TicketDocument>,
    defaultGame: LottoGame,
    isSavingResult: Boolean,
    matchesForResult: (OfficialResultDocument, List<TicketDocument>) -> List<TicketMatchSummary>,
    onAddResult: (LottoGame, String, List<Int>, String?, () -> Unit) -> Unit,
    onDeleteResult: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var pendingDeleteResult by remember { mutableStateOf<OfficialResultDocument?>(null) }

    pendingDeleteResult?.let { res ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_result_title),
            message = stringResource(R.string.delete_result_message),
            onConfirm = {
                onDeleteResult(res.id)
                pendingDeleteResult = null
            },
            onDismiss = { pendingDeleteResult = null },
        )
    }

    if (showAddSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = sheetState,
            containerColor = CharcoalSurface,
        ) {
            AddResultSheetContent(
                initialGame = defaultGame,
                isSaving = isSavingResult,
                onSubmit = { game, dateIso, numbers, notes ->
                    onAddResult(game, dateIso, numbers, notes) {
                        showAddSheet = false
                    }
                },
            )
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "OFFICIAL PCSO RESULTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Button(
                    onClick = { showAddSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberGold,
                        contentColor = AmberInk,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("add_official_result_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.add_official_result),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        when (resultsState) {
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
                            text = "Loading official results…",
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
                            text = resultsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            is UiState.Success -> {
                if (resultsState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.FactCheck,
                            title = "No official results added yet",
                            subtitle = "Enter the 6 winning numbers from a PCSO draw by hand to check matches against your saved System 12 tickets.",
                            actionLabel = "Add First Result",
                            onAction = { showAddSheet = true },
                        )
                    }
                } else {
                    items(resultsState.data, key = { it.id }) { result ->
                        val game = LottoGame.fromGameKey(result.gameKey)
                        val matchSummaries = remember(result, tickets) {
                            matchesForResult(result, tickets)
                        }
                        var expanded by remember(result.id) { mutableStateOf(true) }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = CharcoalSurface,
                            border = BorderStroke(1.dp, OutlineSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("result_card_${result.id}"),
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
                                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.5f)),
                                        ) {
                                            Text(
                                                text = game?.shortLabel ?: result.gameKey,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = AmberBright,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = result.drawDate,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                color = TextPrimary,
                                            )
                                            Text(
                                                text = game?.drawSchedule ?: "9 PM PHT",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                                color = TextSecondary,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteResult = result },
                                        modifier = Modifier.testTag("delete_result_${result.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Delete result",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }

                                // 6 winning balls — responsive row fits 375 px with zero horizontal scroll
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    result.winningInts().forEach { num ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .background(Brush.verticalGradient(listOf(AmberBright, AmberGold)))
                                                .border(1.5.dp, AmberBright, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "%02d".format(num),
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = AmberInk,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }

                                if (!result.notes.isNullOrBlank()) {
                                    Text(
                                        text = result.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }

                                // Expandable ticket matches
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = GraphiteSurface,
                                    border = BorderStroke(1.dp, OutlineSubtle),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { expanded = !expanded },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Ticket Matches (${matchSummaries.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                        )
                                        Icon(
                                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (expanded) "Collapse matches" else "Expand matches",
                                            tint = AmberGold,
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = expanded) {
                                    if (matchSummaries.isEmpty()) {
                                        Text(
                                            text = "No saved ${game?.shortLabel ?: ""} tickets yet to compare against this result.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            matchSummaries.forEach { summary ->
                                                val matchedSet = summary.match.matchedNumbers.toSet()
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                    border = BorderStroke(1.dp, OutlineSubtle),
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Text(
                                                                text = summary.ticket.generatedAt?.toDate()?.time?.let {
                                                                    MainViewModel.formatManilaDateTime(it)
                                                                } ?: "Saved ticket",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = TextSecondary,
                                                            )
                                                            MatchCountBadge(matchCount = summary.match.matchCount)
                                                        }
                                                        @OptIn(ExperimentalLayoutApi::class)
                                                        FlowRow(
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                                        ) {
                                                            summary.ticket.sortedInts().forEach { num ->
                                                                val hit = num in matchedSet
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(32.dp)
                                                                        .clip(CircleShape)
                                                                        .background(if (hit) AmberGold else GraphiteSurface)
                                                                        .border(
                                                                            1.dp,
                                                                            if (hit) AmberBright else OutlineSubtle,
                                                                            CircleShape
                                                                        ),
                                                                    contentAlignment = Alignment.Center,
                                                                ) {
                                                                    Text(
                                                                        text = "%02d".format(num),
                                                                        fontFamily = JetBrainsMonoFamily,
                                                                        fontWeight = if (hit) FontWeight.Bold else FontWeight.Medium,
                                                                        fontSize = 11.sp,
                                                                        color = if (hit) AmberInk else TextSecondary,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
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
private fun AddResultSheetContent(
    initialGame: LottoGame,
    isSaving: Boolean,
    onSubmit: (LottoGame, String, List<Int>, String?) -> Unit,
) {
    var selectedGame by remember { mutableStateOf(initialGame) }
    var drawDateText by remember { mutableStateOf(MainViewModel.todayManilaIso()) }
    var numbersText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val previewParsed = remember(numbersText, selectedGame) {
        numbersText.split(Regex("[^0-9]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { it.toIntOrNull() }
            .take(6)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Add Official Result",
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
        )
        Text(
            text = "Enter the 6 official winning numbers exactly as announced by PCSO.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )

        GameSelectorWrap(
            selectedGame = selectedGame,
            lockedGames = emptySet(),
            onSelectGame = {
                selectedGame = it
                validationError = null
            },
        )

        OutlinedTextField(
            value = drawDateText,
            onValueChange = {
                drawDateText = it
                validationError = null
            },
            label = { Text("Draw Date (YYYY-MM-DD)") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AmberGold,
                unfocusedBorderColor = OutlineStrong,
                focusedLabelColor = AmberBright,
                cursorColor = AmberGold,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("result_date_input"),
        )

        OutlinedTextField(
            value = numbersText,
            onValueChange = {
                numbersText = it
                validationError = null
            },
            label = { Text("6 Winning Numbers (1–${selectedGame.maxNumber})") },
            placeholder = { Text("e.g. 5-12-19-28-34-41") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AmberGold,
                unfocusedBorderColor = OutlineStrong,
                focusedLabelColor = AmberBright,
                cursorColor = AmberGold,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("result_numbers_input"),
        )

        if (previewParsed.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                previewParsed.forEach { num ->
                    val valid = num in 1..selectedGame.maxNumber
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (valid) AmberDeep else MaterialTheme.colorScheme.errorContainer)
                            .border(
                                1.dp,
                                if (valid) AmberGold else MaterialTheme.colorScheme.error,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "%02d".format(num),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (valid) AmberBright else MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = notesText,
            onValueChange = {
                if (it.length <= 240) notesText = it
            },
            label = { Text("Notes (optional)") },
            supportingText = { Text("${notesText.length}/240") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AmberGold,
                unfocusedBorderColor = OutlineStrong,
                focusedLabelColor = AmberBright,
                cursorColor = AmberGold,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("result_notes_input"),
        )

        if (validationError != null) {
            Text(
                text = validationError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("result_validation_error"),
            )
        }

        Button(
            onClick = {
                if (!MainViewModel.isValidIsoDate(drawDateText)) {
                    validationError = "Please enter a valid date in YYYY-MM-DD format."
                    return@Button
                }
                val parsed = MainViewModel.parseResultNumbersInput(numbersText, selectedGame.maxNumber)
                parsed.fold(
                    onSuccess = { nums ->
                        onSubmit(selectedGame, drawDateText.trim(), nums, notesText.trim().ifEmpty { null })
                    },
                    onFailure = { e ->
                        validationError = e.message
                    }
                )
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AmberGold,
                contentColor = AmberInk,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_official_result_button"),
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    color = AmberInk,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(
                    text = "Save Result & Check Matches",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}
