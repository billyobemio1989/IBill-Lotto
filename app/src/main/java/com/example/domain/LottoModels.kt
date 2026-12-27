package com.example.domain

enum class LottoGame(
    val gameKey: String,
    val csvName: String,
    val shortLabel: String,
    val displayName: String,
    val maxNumber: Int,
    val drawDaysLabel: String,
    val drawSchedule: String,
) {
    GAME_6_42(
        gameKey = "6_42",
        csvName = "Lotto 6/42",
        shortLabel = "6/42",
        displayName = "Lotto 6/42",
        maxNumber = 42,
        drawDaysLabel = "Tue · Thu · Sat",
        drawSchedule = "Tue · Thu · Sat · 9 PM PHT",
    ),
    GAME_6_45(
        gameKey = "6_45",
        csvName = "Megalotto 6/45",
        shortLabel = "6/45",
        displayName = "Megalotto 6/45",
        maxNumber = 45,
        drawDaysLabel = "Mon · Wed · Fri",
        drawSchedule = "Mon · Wed · Fri · 9 PM PHT",
    ),
    GAME_6_49(
        gameKey = "6_49",
        csvName = "Superlotto 6/49",
        shortLabel = "6/49",
        displayName = "Superlotto 6/49",
        maxNumber = 49,
        drawDaysLabel = "Tue · Thu · Sun",
        drawSchedule = "Tue · Thu · Sun · 9 PM PHT",
    ),
    GAME_6_55(
        gameKey = "6_55",
        csvName = "Grand Lotto 6/55",
        shortLabel = "6/55",
        displayName = "Grand Lotto 6/55",
        maxNumber = 55,
        drawDaysLabel = "Mon · Wed · Sat",
        drawSchedule = "Mon · Wed · Sat · 9 PM PHT",
    ),
    GAME_6_58(
        gameKey = "6_58",
        csvName = "Ultra Lotto 6/58",
        shortLabel = "6/58",
        displayName = "Ultra Lotto 6/58",
        maxNumber = 58,
        drawDaysLabel = "Tue · Fri · Sun",
        drawSchedule = "Tue · Fri · Sun · 9 PM PHT",
    );

    companion object {
        const val POOL_SIZE = 12
        const val WINNING_COUNT = 6
        const val SYSTEM_12_COMBOS = 924
        const val SYSTEM_12_ESTIMATED_COST_PHP = 23100
        const val ALGORITHM_VERSION = "phase1-v1"
        const val LOCK_DURATION_MILLIS = 24L * 60L * 60L * 1000L

        fun fromGameKey(key: String): LottoGame? = entries.firstOrNull { it.gameKey == key }
        fun fromCsvName(name: String): LottoGame? =
            entries.firstOrNull { it.csvName.equals(name.trim(), ignoreCase = true) }
    }
}

/**
 * Simple API-24-safe calendar date (no core library desugaring required).
 */
data class SimpleDate(val year: Int, val month: Int, val day: Int) : Comparable<SimpleDate> {
    override fun compareTo(other: SimpleDate): Int {
        val y = year.compareTo(other.year)
        if (y != 0) return y
        val m = month.compareTo(other.month)
        if (m != 0) return m
        return day.compareTo(other.day)
    }

    fun toIsoString(): String = "%04d-%02d-%02d".format(year, month, day)

    companion object {
        private val ISO_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")
        private val SLASH_REGEX = Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{4})$")

        fun parseCsvDate(raw: String): SimpleDate? {
            val trimmed = raw.trim()
            val match = SLASH_REGEX.matchEntire(trimmed) ?: return null
            val month = match.groupValues[1].toIntOrNull() ?: return null
            val day = match.groupValues[2].toIntOrNull() ?: return null
            val year = match.groupValues[3].toIntOrNull() ?: return null
            return if (isValidCalendarDate(year, month, day)) SimpleDate(year, month, day) else null
        }

        fun parseIsoDate(raw: String): SimpleDate? {
            val trimmed = raw.trim()
            val match = ISO_REGEX.matchEntire(trimmed) ?: return null
            val year = match.groupValues[1].toIntOrNull() ?: return null
            val month = match.groupValues[2].toIntOrNull() ?: return null
            val day = match.groupValues[3].toIntOrNull() ?: return null
            return if (isValidCalendarDate(year, month, day)) SimpleDate(year, month, day) else null
        }

        fun isValidCalendarDate(year: Int, month: Int, day: Int): Boolean {
            if (year !in 1990..2100 || month !in 1..12) return false
            val isLeap = (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
            val maxDay = when (month) {
                2 -> if (isLeap) 29 else 28
                4, 6, 9, 11 -> 30
                else -> 31
            }
            return day in 1..maxDay
        }
    }
}

data class HistoricalDraw(
    val game: LottoGame,
    val drawDate: SimpleDate,
    val numbersSorted: List<Int>,
    val bitMask: Long,
)

data class GeneratedPool(
    val game: LottoGame,
    val shuffled: List<Int>,
    val sorted: List<Int>,
    val drawsAnalyzed: Int,
    val redrawAttempts: Int,
)

data class NumberWeightTable(
    val game: LottoGame,
    val baseProbability: Double,
    val totalDraws: Int,
    val recentWindowSize: Int,
    val weights: DoubleArray, // index 0 unused; 1..maxNumber populated
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NumberWeightTable) return false
        return game == other.game &&
            baseProbability == other.baseProbability &&
            totalDraws == other.totalDraws &&
            recentWindowSize == other.recentWindowSize &&
            weights.contentEquals(other.weights)
    }

    override fun hashCode(): Int {
        var result = game.hashCode()
        result = 31 * result + baseProbability.hashCode()
        result = 31 * result + totalDraws
        result = 31 * result + recentWindowSize
        result = 31 * result + weights.contentHashCode()
        return result
    }
}

sealed interface CsvLoadResult {
    data class Success(
        val drawsByGame: Map<LottoGame, List<HistoricalDraw>>,
        val rawRowCount: Int,
        val duplicateRowsRemoved: Int,
    ) : CsvLoadResult

    data class MissingOrInvalid(val reason: String) : CsvLoadResult
}

data class MatchResult(
    val matchedNumbers: List<Int>,
    val matchCount: Int,
)
