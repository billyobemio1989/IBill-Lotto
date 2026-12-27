package com.example.data

import com.example.domain.GeneratedPool
import com.example.domain.LottoGame
import com.example.domain.SimpleDate
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class LockActiveException(val game: LottoGame, val remainingMillis: Long) :
    IllegalStateException("A ${game.shortLabel} pool was already generated within the last 24 hours.")

class LottoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireAuthorizedUser(expectedUid: String): String {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")
        check(currentUid == expectedUid) { "Signed-in account changed; please try again." }
        return currentUid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeLocks(userId: String): Flow<List<LockDocument>> {
        val path = "users/$userId/locks"
        return userDoc(userId).collection("locks")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    LockDocument::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                logIfFirestoreError(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeTickets(userId: String): Flow<List<TicketDocument>> {
        val path = "users/$userId/tickets"
        return userDoc(userId).collection("tickets")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    TicketDocument::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.generatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logIfFirestoreError(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeResults(userId: String): Flow<List<OfficialResultDocument>> {
        val path = "users/$userId/results"
        return userDoc(userId).collection("results")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    OfficialResultDocument::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<OfficialResultDocument> { it.drawDate }
                        .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                )
            }
            .catch { error ->
                logIfFirestoreError(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    /**
     * Atomically creates a System 12 ticket and creates/renews the game's 24-hour lock
     * inside a single Firestore transaction so security rules verify server timestamps
     * and enforce the 24-hour cooldown across devices.
     */
    suspend fun saveGeneratedTicketWithLock(
        userId: String,
        pool: GeneratedPool,
        hasExistingLockHint: Boolean,
    ): Result<String> {
        val ticketId = "t_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "users/$userId/tickets/$ticketId"
        return try {
            val uid = requireAuthorizedUser(userId)
            val lockRef = userDoc(uid).collection("locks").document(pool.game.gameKey)
            val ticketRef = userDoc(uid).collection("tickets").document(ticketId)

            val ticketPayload = mapOf<String, Any>(
                "gameKey" to pool.game.gameKey,
                "numbersShuffled" to pool.shuffled.map { it.toLong() },
                "numbersSorted" to pool.sorted.map { it.toLong() },
                "combosCount" to LottoGame.SYSTEM_12_COMBOS.toLong(),
                "estimatedCostPhp" to LottoGame.SYSTEM_12_ESTIMATED_COST_PHP.toLong(),
                "drawSchedule" to pool.game.drawSchedule,
                "drawsAnalyzed" to pool.drawsAnalyzed.toLong(),
                "generatedAt" to FieldValue.serverTimestamp(),
                "algorithmVersion" to LottoGame.ALGORITHM_VERSION,
            )

            // Check whether lock document already exists to decide create vs update payload
            val existingLock = try {
                lockRef.get().await()
            } catch (_: Exception) {
                null
            }
            val lockExists = existingLock?.exists() ?: hasExistingLockHint

            val batch = db.batch()
            if (lockExists) {
                batch.update(
                    lockRef,
                    mapOf(
                        "ticketId" to ticketId,
                        "lockedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            } else {
                batch.set(
                    lockRef,
                    mapOf(
                        "gameKey" to pool.game.gameKey,
                        "ticketId" to ticketId,
                        "lockedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.set(ticketRef, ticketPayload)
            batch.commit().await()
            Result.success(ticketId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTicket(userId: String, ticketId: String): Result<Unit> {
        val path = "users/$userId/tickets/$ticketId"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(ticketId.isNotBlank()) { "Ticket ID must not be blank." }
            userDoc(uid).collection("tickets").document(ticketId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addOfficialResult(
        userId: String,
        game: LottoGame,
        drawDateIso: String,
        numbers: List<Int>,
        notes: String?,
    ): Result<String> {
        val resultId = "r_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "users/$userId/results/$resultId"
        return try {
            val uid = requireAuthorizedUser(userId)
            validateResultInput(game, drawDateIso, numbers, notes)

            val trimmedNotes = notes?.trim()?.takeIf { it.isNotEmpty() }
            val payload = buildMap<String, Any> {
                put("gameKey", game.gameKey)
                put("drawDate", drawDateIso.trim())
                put("numbers", numbers.sorted().map { it.toLong() })
                if (trimmedNotes != null) {
                    put("notes", trimmedNotes)
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).collection("results").document(resultId).set(payload).await()
            Result.success(resultId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOfficialResult(userId: String, resultId: String): Result<Unit> {
        val path = "users/$userId/results/$resultId"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(resultId.isNotBlank()) { "Result ID must not be blank." }
            userDoc(uid).collection("results").document(resultId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun validateResultInput(
        game: LottoGame,
        drawDateIso: String,
        numbers: List<Int>,
        notes: String?,
    ) {
        require(SimpleDate.parseIsoDate(drawDateIso) != null) {
            "Enter a valid draw date (YYYY-MM-DD)."
        }
        require(numbers.size == LottoGame.WINNING_COUNT) {
            "Enter exactly 6 winning numbers."
        }
        require(numbers.toSet().size == LottoGame.WINNING_COUNT) {
            "Winning numbers must all be unique."
        }
        require(numbers.all { it in 1..game.maxNumber }) {
            "All numbers for ${game.shortLabel} must be between 1 and ${game.maxNumber}."
        }
        if (notes != null) {
            require(notes.trim().length <= 240) {
                "Notes must be 240 characters or fewer."
            }
        }
    }

    private fun logIfFirestoreError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        userId: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: error
        if (auth.currentUser?.uid == userId) {
            handleFirestoreError(toLog, operationType, path)
        }
    }
}
