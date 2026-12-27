package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class LockDocument(
    @DocumentId val id: String = "",
    val gameKey: String = "",
    val ticketId: String = "",
    @ServerTimestamp val lockedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TicketDocument(
    @DocumentId val id: String = "",
    val gameKey: String = "",
    val numbersShuffled: List<Long> = emptyList(),
    val numbersSorted: List<Long> = emptyList(),
    val combosCount: Long = 924L,
    val estimatedCostPhp: Long = 23100L,
    val drawSchedule: String = "",
    val drawsAnalyzed: Long = 0L,
    @ServerTimestamp val generatedAt: Timestamp? = null,
    val algorithmVersion: String = "phase1-v1",
) {
    fun shuffledInts(): List<Int> = numbersShuffled.map { it.toInt() }
    fun sortedInts(): List<Int> = numbersSorted.map { it.toInt() }
}

@Keep
@IgnoreExtraProperties
data class OfficialResultDocument(
    @DocumentId val id: String = "",
    val gameKey: String = "",
    val drawDate: String = "",
    val numbers: List<Long> = emptyList(),
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun winningInts(): List<Int> = numbers.map { it.toInt() }.sorted()
}
