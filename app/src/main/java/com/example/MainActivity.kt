package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LottoRepository
import com.example.domain.CsvDrawParser
import com.example.domain.CsvLoadResult
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.performSignOut
import com.example.ui.screens.GenerateScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.TicketsScreen
import com.example.ui.theme.AmberDeep
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.IBillLottoTheme
import com.example.ui.theme.Obsidian
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            IBillLottoTheme {
                IBillLottoApp()
            }
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun IBillLottoApp() {
    val context = LocalContext.current
    val csvResult = remember(context) { CsvDrawParser.loadFromAssets(context) }

    // Hard stop if historical draw CSV is missing or corrupted — never invent sample draws
    if (csvResult is CsvLoadResult.MissingOrInvalid) {
        MissingCsvScreen(reason = csvResult.reason)
        return
    }

    val successCsv = csvResult as CsvLoadResult.Success
    val totalUnique = remember(successCsv) { successCsv.drawsByGame.values.sumOf { it.size } }
    val csvSummary = remember(totalUnique, successCsv.duplicateRowsRemoved) {
        "%,d unique draws loaded (%d dupes removed)".format(totalUnique, successCsv.duplicateRowsRemoved)
    }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(
            csvSummary = csvSummary,
            onAuthSuccess = { /* AuthStateListener updates UI cleanly */ }
        )
    } else {
        key(user.uid) {
            AuthenticatedScaffold(
                currentUser = user,
                csvResult = successCsv,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedScaffold(
    currentUser: FirebaseUser,
    csvResult: CsvLoadResult.Success,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: MainViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    repository = LottoRepository(db),
                    csvResult = csvResult,
                    currentUserId = currentUser.uid,
                )
            }
        }
    )

    var activeTab by remember { mutableStateOf<AppTab>(AppTab.Generate) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    if (activeTab != AppTab.Generate) {
        BackHandler { activeTab = AppTab.Generate }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val selectedGame by viewModel.selectedGame.collectAsStateWithLifecycle()
    val ticketFilterGame by viewModel.ticketFilterGame.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val isSavingResult by viewModel.isSavingResult.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()
    val locksState by viewModel.locksState.collectAsStateWithLifecycle()
    val ticketsState by viewModel.ticketsState.collectAsStateWithLifecycle()
    val resultsState by viewModel.resultsState.collectAsStateWithLifecycle()

    val locksMap = (locksState as? UiState.Success)?.data.orEmpty()
    val ticketsList = (ticketsState as? UiState.Success)?.data.orEmpty()
    val resultsList = (resultsState as? UiState.Success)?.data.orEmpty()

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = GraphiteSurface,
            title = { Text("Sign out?", color = TextPrimary) },
            text = {
                Text(
                    text = "You're signed in as ${currentUser.email ?: "Google user"}. Your tickets and 24-hour locks remain safely stored in Firestore.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        performSignOut(credentialManager, scope)
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button"),
                ) {
                    Text(stringResource(R.string.sign_out), color = AmberGold, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    Scaffold(
        containerColor = Obsidian,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Obsidian,
                    titleContentColor = TextPrimary,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, AmberGold.copy(alpha = 0.5f), CircleShape),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_ibill_lotto_mark_1798354462630),
                                contentDescription = "iBILL Lotto logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberGold,
                                maxLines = 1,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showSignOutDialog = true },
                        modifier = Modifier.testTag("sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = "Sign out",
                            tint = TextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = CharcoalSurface,
                contentColor = TextPrimary,
                windowInsets = WindowInsets.navigationBars,
                tonalElevation = 0.dp,
            ) {
                NavigationBarItem(
                    selected = activeTab is AppTab.Generate,
                    onClick = { activeTab = AppTab.Generate },
                    icon = {
                        Icon(
                            imageVector = if (activeTab is AppTab.Generate) Icons.Rounded.Casino else Icons.Outlined.Casino,
                            contentDescription = "Generate",
                        )
                    },
                    label = { Text(stringResource(R.string.nav_generate)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AmberGold,
                        selectedTextColor = AmberGold,
                        indicatorColor = AmberDeep,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                    ),
                    modifier = Modifier.testTag("nav_generate"),
                )
                NavigationBarItem(
                    selected = activeTab is AppTab.Tickets,
                    onClick = { activeTab = AppTab.Tickets },
                    icon = {
                        Icon(
                            imageVector = if (activeTab is AppTab.Tickets) Icons.Rounded.ConfirmationNumber else Icons.Outlined.ConfirmationNumber,
                            contentDescription = "Tickets",
                        )
                    },
                    label = { Text(stringResource(R.string.nav_tickets)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AmberGold,
                        selectedTextColor = AmberGold,
                        indicatorColor = AmberDeep,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                    ),
                    modifier = Modifier.testTag("nav_tickets"),
                )
                NavigationBarItem(
                    selected = activeTab is AppTab.Results,
                    onClick = { activeTab = AppTab.Results },
                    icon = {
                        Icon(
                            imageVector = if (activeTab is AppTab.Results) Icons.Rounded.FactCheck else Icons.Outlined.FactCheck,
                            contentDescription = "Results",
                        )
                    },
                    label = { Text(stringResource(R.string.nav_results)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AmberGold,
                        selectedTextColor = AmberGold,
                        indicatorColor = AmberDeep,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                    ),
                    modifier = Modifier.testTag("nav_results"),
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val contentModifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()

            when (activeTab) {
                AppTab.Generate -> {
                    val latestForSelected = remember(ticketsList, selectedGame) {
                        ticketsList.firstOrNull { it.gameKey == selectedGame.gameKey }
                    }
                    GenerateScreen(
                        selectedGame = selectedGame,
                        drawsAnalyzed = viewModel.drawsCountFor(selectedGame),
                        locksByGame = locksMap,
                        latestTicketForGame = latestForSelected,
                        nowMillis = nowMillis,
                        isGenerating = isGenerating,
                        onSelectGame = viewModel::selectGame,
                        onGenerateClick = viewModel::generatePoolForSelectedGame,
                        onOpenTickets = {
                            viewModel.setTicketFilter(selectedGame)
                            activeTab = AppTab.Tickets
                        },
                        modifier = contentModifier,
                    )
                }

                AppTab.Tickets -> {
                    TicketsScreen(
                        ticketsState = ticketsState,
                        results = resultsList,
                        filterGame = ticketFilterGame,
                        onFilterChange = viewModel::setTicketFilter,
                        bestMatchForTicket = viewModel::bestMatchForTicket,
                        onDeleteTicket = viewModel::deleteTicket,
                        onJumpToGenerate = { activeTab = AppTab.Generate },
                        modifier = contentModifier,
                    )
                }

                AppTab.Results -> {
                    ResultsScreen(
                        resultsState = resultsState,
                        tickets = ticketsList,
                        defaultGame = selectedGame,
                        isSavingResult = isSavingResult,
                        matchesForResult = viewModel::matchesForResult,
                        onAddResult = viewModel::addOfficialResult,
                        onDeleteResult = viewModel::deleteOfficialResult,
                        modifier = contentModifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun MissingCsvScreen(reason: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CharcoalSurface,
            border = BorderStroke(1.dp, OutlineSubtle),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag("missing_csv_screen"),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = "Missing CSV file",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(44.dp),
                )
                Text(
                    text = stringResource(R.string.missing_csv_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
