package com.example.domain

import java.security.SecureRandom
import kotlin.math.min

/**
 * Pure JVM Phase 1 weighted pool generator and validation engine.
 * Never uses any language model.
 *
 * Formula:
 *   p = 6 / N
 *   rate(window) = (timesSeen + 50 * p) / (drawsInWindow + 50)
 *   weight = 0.5 * rate(all) / p + 0.5 * rate(last 100) / p
 *
 * Samples 12 unique numbers without replacement using a secure random source,
 * redrawing if ANY past winning 6-number combination is wholly contained inside the pool.
 */
object PoolGenerator {
    const val PRIOR_STRENGTH = 50.0
    const val RECENT_WINDOW_SIZE = 100
    const val MAX_REDRAW_ATTEMPTS = 10_000

    fun toBitMask(numbers: Collection<Int>): Long {
        var mask = 0L
        for (n in numbers) {
            require(n in 1..62) { "Number $n exceeds 64-bit mask bounds." }
            mask = mask or (1L shl (n - 1))
        }
        return mask
    }

    fun containsPastWinner(poolMask: Long, pastWinnerMasks: LongArray): Boolean {
        for (winnerMask in pastWinnerMasks) {
            if ((poolMask and winnerMask) == winnerMask) return true
        }
        return false
    }

    fun computeWeights(game: LottoGame, drawsChronological: List<HistoricalDraw>): NumberWeightTable {
        val maxN = game.maxNumber
        val p = LottoGame.WINNING_COUNT.toDouble() / maxN.toDouble()
        val totalDraws = drawsChronological.size
        val recentCount = min(RECENT_WINDOW_SIZE, totalDraws)
        val recentStart = totalDraws - recentCount

        val allCounts = IntArray(maxN + 1)
        val recentCounts = IntArray(maxN + 1)

        for (i in drawsChronological.indices) {
            val draw = drawsChronological[i]
            val isRecent = i >= recentStart
            for (num in draw.numbersSorted) {
                allCounts[num]++
                if (isRecent) {
                    recentCounts[num]++
                }
            }
        }

        val weights = DoubleArray(maxN + 1)
        for (n in 1..maxN) {
            val rateAll = (allCounts[n] + PRIOR_STRENGTH * p) / (totalDraws + PRIOR_STRENGTH)
            val rateRecent = (recentCounts[n] + PRIOR_STRENGTH * p) / (recentCount + PRIOR_STRENGTH)
            weights[n] = 0.5 * (rateAll / p) + 0.5 * (rateRecent / p)
        }

        return NumberWeightTable(
            game = game,
            baseProbability = p,
            totalDraws = totalDraws,
            recentWindowSize = recentCount,
            weights = weights,
        )
    }

    fun generateSystem12Pool(
        game: LottoGame,
        drawsChronological: List<HistoricalDraw>,
        randomNextDouble: () -> Double = defaultSecureDoubleSource(),
        randomNextInt: (bound: Int) -> Int = defaultSecureIntSource(),
        maxAttempts: Int = MAX_REDRAW_ATTEMPTS,
    ): GeneratedPool {
        require(drawsChronological.isNotEmpty()) { "Cannot generate pool without historical draw data." }
        val weightTable = computeWeights(game, drawsChronological)
        val pastWinnerMasks = LongArray(drawsChronological.size) { drawsChronological[it].bitMask }

        for (attempt in 1..maxAttempts) {
            val sampled = sampleWithoutReplacement(
                maxNumber = game.maxNumber,
                weights = weightTable.weights,
                sampleCount = LottoGame.POOL_SIZE,
                nextDouble = randomNextDouble,
            )
            val poolMask = toBitMask(sampled)
            if (!containsPastWinner(poolMask, pastWinnerMasks)) {
                val sorted = sampled.sorted()
                val shuffled = sampled.toMutableList()
                fisherYatesShuffle(shuffled, randomNextInt)
                return GeneratedPool(
                    game = game,
                    shuffled = shuffled,
                    sorted = sorted,
                    drawsAnalyzed = drawsChronological.size,
                    redrawAttempts = attempt,
                )
            }
        }

        throw IllegalStateException(
            "Unable to draw a valid pool without matching a past winning 6-number combination after $maxAttempts attempts."
        )
    }

    internal fun sampleWithoutReplacement(
        maxNumber: Int,
        weights: DoubleArray,
        sampleCount: Int,
        nextDouble: () -> Double,
    ): List<Int> {
        val candidates = ArrayList<Int>(maxNumber)
        val remainingWeights = ArrayList<Double>(maxNumber)
        for (n in 1..maxNumber) {
            candidates.add(n)
            remainingWeights.add(weights[n].coerceAtLeast(1e-12))
        }

        val picked = ArrayList<Int>(sampleCount)
        repeat(sampleCount) {
            var totalWeight = 0.0
            for (w in remainingWeights) totalWeight += w

            val draw = (nextDouble().coerceIn(0.0, 0.999999999999)) * totalWeight
            var cumulative = 0.0
            var chosenIdx = remainingWeights.lastIndex
            for (i in remainingWeights.indices) {
                cumulative += remainingWeights[i]
                if (draw < cumulative) {
                    chosenIdx = i
                    break
                }
            }
            picked.add(candidates.removeAt(chosenIdx))
            remainingWeights.removeAt(chosenIdx)
        }
        return picked
    }

    internal fun fisherYatesShuffle(list: MutableList<Int>, nextInt: (bound: Int) -> Int) {
        for (i in list.lastIndex downTo 1) {
            val j = nextInt(i + 1)
            val tmp = list[i]
            list[i] = list[j]
            list[j] = tmp
        }
    }

    fun calculateMatch(poolNumbers: Collection<Int>, winningNumbers: Collection<Int>): MatchResult {
        val poolSet = poolNumbers.toSet()
        val matched = winningNumbers.filter { it in poolSet }.sorted()
        return MatchResult(matchedNumbers = matched, matchCount = matched.size)
    }

    fun remainingLockMillis(lockedAtMillis: Long?, nowMillis: Long): Long {
        if (lockedAtMillis == null) return 0L
        val unlockAt = lockedAtMillis + LottoGame.LOCK_DURATION_MILLIS
        return (unlockAt - nowMillis).coerceAtLeast(0L)
    }

    fun isLockActive(lockedAtMillis: Long?, nowMillis: Long): Boolean {
        return remainingLockMillis(lockedAtMillis, nowMillis) > 0L
    }

    fun formatCountdown(remainingMillis: Long): String {
        val totalSeconds = (remainingMillis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d:%02d".format(hours, minutes, seconds)
    }

    private fun defaultSecureDoubleSource(): () -> Double {
        val rng = SecureRandom()
        return { rng.nextDouble() }
    }

    private fun defaultSecureIntSource(): (Int) -> Int {
        val rng = SecureRandom()
        return { bound -> rng.nextInt(bound) }
    }
}
