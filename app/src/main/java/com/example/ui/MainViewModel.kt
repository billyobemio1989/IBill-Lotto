package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LockDocument
import com.example.data.LottoRepository
import com.example.data.OfficialResultDocument
import com.example.data.TicketDocument
import com.example.domain.CsvLoadResult
import com.example.domain.LottoGame
import com.example.domain.MatchResult
import com.example.domain.PoolGenerator
import com.example.domain.SimpleDate
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AppTab {
    data object Generate : AppTab
    data object Tickets : AppTab
    data object Results : AppTab
}

data class TicketMatchSummary(
    val ticket: TicketDocument,
    val match: MatchResult,
)

class MainViewModel(
    private val repository: LottoRepository,
    val csvResult: CsvLoadResult,
    private val currentUserId: String,
) : ViewModel() {

    private val _selectedGame = MutableStateFlow(LottoGame.GAME_6_42)
    val selectedGame: StateFlow<LottoGame> = _selectedGame.asStateFlow()

    private val _ticketFilterGame = MutableStateFlow<LottoGame?>(null)
    val ticketFilterGame: StateFlow<LottoGame?> = _ticketFilterGame.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _isSavingResult = MutableStateFlow(false)
    val isSavingResult: StateFlow<Boolean> = _isSavingResult.asStateFlow()

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val locksState: StateFlow<UiState<Map<LottoGame, LockDocument>>> =
        repository.observeLocks(currentUserId)
            .map<List<LockDocument>, UiState<Map<LottoGame, LockDocument>>> { list ->
                val map = buildMap {
                    for (lock in list) {
                        val game = LottoGame.fromGameKey(lock.gameKey.ifBlank { lock.id })
                        if (game != null) put(game, lock)
                    }
                }
                UiState.Success(map)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing locks", root)
                emit(UiState.Error(root.message ?: "Failed to load lock status."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val ticketsState: StateFlow<UiState<List<TicketDocument>>> =
        repository.observeTickets(currentUserId)
            .map<List<TicketDocument>, UiState<List<TicketDocument>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing tickets", root)
                emit(UiState.Error(root.message ?: "Failed to load tickets."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val resultsState: StateFlow<UiState<List<OfficialResultDocument>>> =
        repository.observeResults(currentUserId)
            .map<List<OfficialResultDocument>, UiState<List<OfficialResultDocument>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing results", root)
                emit(UiState.Error(root.message ?: "Failed to load official results."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    init {
        viewModelScope.launch {
            while (true) {
                _nowMillis.value = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    fun selectGame(game: LottoGame) {
        _selectedGame.value = game
    }

    fun setTicketFilter(game: LottoGame?) {
        _ticketFilterGame.value = game
    }

    fun drawsCountFor(game: LottoGame): Int {
        return when (csvResult) {
            is CsvLoadResult.Success -> csvResult.drawsByGame[game]?.size ?: 0
            is CsvLoadResult.MissingOrInvalid -> 0
        }
    }

    fun generatePoolForSelectedGame() {
        val successCsv = csvResult as? CsvLoadResult.Success ?: run {
            _events.tryEmit("Historical draw CSV is unavailable. Pool generation stopped.")
            return
        }
        if (_isGenerating.value) return

        val game = _selectedGame.value
        val existingLock = (locksState.value as? UiState.Success)?.data?.get(game)
        val lockedAtMillis = existingLock?.lockedAt?.toDate()?.time
        val remaining = PoolGenerator.remainingLockMillis(lockedAtMillis, System.currentTimeMillis())
        if (remaining > 0L) {
            _events.tryEmit(
                "${game.shortLabel} is locked. Next pool in ${PoolGenerator.formatCountdown(remaining)}."
            )
            return
        }

        val draws = successCsv.drawsByGame[game].orEmpty()
        if (draws.isEmpty()) {
            _events.tryEmit("No historical draws found for ${game.shortLabel}.")
            return
        }

        viewModelScope.launch {
            _isGenerating.value = true
            try {
                val pool = withContext(Dispatchers.Default) {
                    PoolGenerator.generateSystem12Pool(game = game, drawsChronological = draws)
                }
                val result = repository.saveGeneratedTicketWithLock(
                    userId = currentUserId,
                    pool = pool,
                    hasExistingLockHint = existingLock != null,
                )
                result.fold(
                    onSuccess = {
                        val redrawNote = if (pool.redrawAttempts > 1) {
                            " (redrawn ${pool.redrawAttempts - 1}× to exclude past winners)"
                        } else {
                            ""
                        }
                        _events.tryEmit("Saved ${game.shortLabel} System 12 pool$redrawNote.")
                    },
                    onFailure = { error ->
                        val msg = if (error is FirebaseFirestoreException &&
                            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                        ) {
                            "${game.shortLabel} lock is still active on the server. Try again after 24 hours."
                        } else {
                            error.localizedMessage ?: "Failed to save generated pool."
                        }
                        _events.tryEmit(msg)
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(e.message ?: "Failed to generate pool.")
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun deleteTicket(ticketId: String) {
        viewModelScope.launch {
            val res = repository.deleteTicket(currentUserId, ticketId)
            res.fold(
                onSuccess = { _events.tryEmit("Ticket removed. The 24-hour lock remains active.") },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Could not delete ticket.") }
            )
        }
    }

    fun addOfficialResult(
        game: LottoGame,
        drawDateIso: String,
        numbers: List<Int>,
        notes: String?,
        onSaved: () -> Unit,
    ) {
        if (_isSavingResult.value) return
        viewModelScope.launch {
            _isSavingResult.value = true
            try {
                val res = repository.addOfficialResult(
                    userId = currentUserId,
                    game = game,
                    drawDateIso = drawDateIso,
                    numbers = numbers,
                    notes = notes,
                )
                res.fold(
                    onSuccess = {
                        _events.tryEmit("Saved ${game.shortLabel} result for $drawDateIso.")
                        onSaved()
                    },
                    onFailure = { e ->
                        _events.tryEmit(e.localizedMessage ?: "Could not save official result.")
                    }
                )
            } finally {
                _isSavingResult.value = false
            }
        }
    }

    fun deleteOfficialResult(resultId: String) {
        viewModelScope.launch {
            val res = repository.deleteOfficialResult(currentUserId, resultId)
            res.fold(
                onSuccess = { _events.tryEmit("Official result deleted.") },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Could not delete result.") }
            )
        }
    }

    fun bestMatchForTicket(
        ticket: TicketDocument,
        results: List<OfficialResultDocument>,
    ): Pair<OfficialResultDocument, MatchResult>? {
        val pool = ticket.sortedInts()
        var best: Pair<OfficialResultDocument, MatchResult>? = null
        for (result in results) {
            if (result.gameKey != ticket.gameKey) continue
            val match = PoolGenerator.calculateMatch(pool, result.winningInts())
            if (best == null || match.matchCount > best.second.matchCount) {
                best = result to match
            }
        }
        return best
    }

    fun matchesForResult(
        result: OfficialResultDocument,
        tickets: List<TicketDocument>,
    ): List<TicketMatchSummary> {
        val winning = result.winningInts()
        return tickets
            .filter { it.gameKey == result.gameKey }
            .map { ticket ->
                TicketMatchSummary(
                    ticket = ticket,
                    match = PoolGenerator.calculateMatch(ticket.sortedInts(), winning)
                )
            }
            .sortedByDescending { it.match.matchCount }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    companion object {
        private const val TAG = "MainViewModel"
        private val MANILA_TZ: TimeZone = TimeZone.getTimeZone("Asia/Manila")

        fun formatManilaDateTime(millis: Long): String {
            val formatter = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US)
            formatter.timeZone = MANILA_TZ
            return "${formatter.format(Date(millis))} PHT"
        }

        fun todayManilaIso(): String {
            val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            formatter.timeZone = MANILA_TZ
            return formatter.format(Date())
        }

        fun parseResultNumbersInput(raw: String, maxNumber: Int): Result<List<Int>> {
            val tokens = raw.split(Regex("[^0-9]+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (tokens.size != LottoGame.WINNING_COUNT) {
                return Result.failure(
                    IllegalArgumentException("Enter exactly 6 numbers (currently ${tokens.size}).")
                )
            }
            val parsed = tokens.mapNotNull { it.toIntOrNull() }
            if (parsed.size != LottoGame.WINNING_COUNT) {
                return Result.failure(IllegalArgumentException("Only whole numbers are allowed."))
            }
            val outOfRange = parsed.filter { it !in 1..maxNumber }
            if (outOfRange.isNotEmpty()) {
                return Result.failure(
                    IllegalArgumentException("Numbers must be within 1–$maxNumber (invalid: ${outOfRange.joinToString(", ")}).")
                )
            }
            if (parsed.toSet().size != LottoGame.WINNING_COUNT) {
                return Result.failure(IllegalArgumentException("All 6 numbers must be unique."))
            }
            return Result.success(parsed.sorted())
        }

        fun isValidIsoDate(raw: String): Boolean = SimpleDate.parseIsoDate(raw) != null
    }
}
