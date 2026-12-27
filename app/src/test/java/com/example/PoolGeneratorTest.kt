package com.example

import com.example.domain.CsvDrawParser
import com.example.domain.CsvLoadResult
import com.example.domain.HistoricalDraw
import com.example.domain.LottoGame
import com.example.domain.PoolGenerator
import com.example.domain.SimpleDate
import com.example.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PoolGeneratorTest {

    @Test
    fun `generated pools across all five games satisfy count, uniqueness, range, and past-winner exclusion`() {
        val csvFile = File("src/main/assets/pcsodraws.csv")
        assertTrue("Expected bundled CSV at ${csvFile.absolutePath}", csvFile.exists())

        val result = CsvDrawParser.parseCsvText(csvFile.readText(Charsets.UTF_8))
        assertTrue("CSV should parse cleanly: $result", result is CsvLoadResult.Success)
        val data = result as CsvLoadResult.Success

        assertEquals(8166, data.rawRowCount)
        assertEquals(14, data.duplicateRowsRemoved)
        assertEquals(8152, data.drawsByGame.values.sumOf { it.size })

        for (game in LottoGame.entries) {
            val draws = data.drawsByGame.getValue(game)
            // Verify chronological order
            for (i in 1 until draws.size) {
                assertTrue(
                    "Draws for ${game.shortLabel} must be sorted oldest first",
                    draws[i].drawDate >= draws[i - 1].drawDate
                )
            }
            val winnerMasks = LongArray(draws.size) { draws[it].bitMask }

            repeat(40) {
                val pool = PoolGenerator.generateSystem12Pool(game = game, drawsChronological = draws)
                // Count = 12
                assertEquals(12, pool.shuffled.size)
                assertEquals(12, pool.sorted.size)
                // Uniqueness
                assertEquals(12, pool.shuffled.toSet().size)
                assertEquals(pool.sorted, pool.shuffled.sorted())
                // Range 1..N
                assertTrue(pool.sorted.all { it in 1..game.maxNumber })
                // Ascending sorted check
                assertEquals(pool.sorted, pool.sorted.sorted())
                // Past-winner exclusion
                val poolMask = PoolGenerator.toBitMask(pool.sorted)
                assertFalse(
                    "Pool for ${game.shortLabel} contained a past winning 6-number set!",
                    PoolGenerator.containsPastWinner(poolMask, winnerMasks)
                )
            }
        }
    }

    @Test
    fun `redraw triggers when first candidate contains a past winning 6-number set`() {
        val pastWinner = listOf(1, 2, 3, 4, 5, 6)
        val draws = listOf(
            HistoricalDraw(
                game = LottoGame.GAME_6_42,
                drawDate = SimpleDate(2026, 1, 1),
                numbersSorted = pastWinner,
                bitMask = PoolGenerator.toBitMask(pastWinner),
            )
        )

        // First 12 draws pick near 0.0 (indices 1..12, which contains 1..6 -> MUST redraw!)
        // Next 12 draws pick near 0.99 (high numbers 31..42 -> MUST succeed!)
        var callCount = 0
        val scriptedDouble: () -> Double = {
            callCount++
            if (callCount <= 12) 0.0 else 0.99
        }

        val pool = PoolGenerator.generateSystem12Pool(
            game = LottoGame.GAME_6_42,
            drawsChronological = draws,
            randomNextDouble = scriptedDouble,
        )

        assertEquals(2, pool.redrawAttempts)
        assertEquals(12, pool.sorted.size)
        assertFalse(
            PoolGenerator.containsPastWinner(
                PoolGenerator.toBitMask(pool.sorted),
                longArrayOf(PoolGenerator.toBitMask(pastWinner))
            )
        )
    }

    @Test
    fun `weight formula matches exact smoothed specification`() {
        val draws = listOf(
            HistoricalDraw(
                game = LottoGame.GAME_6_42,
                drawDate = SimpleDate(2026, 1, 1),
                numbersSorted = listOf(1, 2, 3, 4, 5, 6),
                bitMask = PoolGenerator.toBitMask(listOf(1, 2, 3, 4, 5, 6)),
            ),
            HistoricalDraw(
                game = LottoGame.GAME_6_42,
                drawDate = SimpleDate(2026, 1, 3),
                numbersSorted = listOf(1, 7, 8, 9, 10, 11),
                bitMask = PoolGenerator.toBitMask(listOf(1, 7, 8, 9, 10, 11)),
            )
        )

        val table = PoolGenerator.computeWeights(LottoGame.GAME_6_42, draws)
        val p = 6.0 / 42.0
        val expectedRateNum1 = (2 + 50.0 * p) / (2 + 50.0)
        val expectedWeightNum1 = 0.5 * (expectedRateNum1 / p) + 0.5 * (expectedRateNum1 / p)
        val expectedRateNum42 = (0 + 50.0 * p) / (2 + 50.0)
        val expectedWeightNum42 = expectedRateNum42 / p

        assertEquals(p, table.baseProbability, 1e-12)
        assertEquals(expectedWeightNum1, table.weights[1], 1e-12)
        assertEquals(expectedWeightNum42, table.weights[42], 1e-12)
        assertTrue(table.weights[1] > table.weights[42])
    }

    @Test
    fun `24 hour lock enforces cooldown until exact boundary`() {
        val lockedAt = 1_700_000_000_000L
        val oneSecondBefore = lockedAt + LottoGame.LOCK_DURATION_MILLIS - 1_000L
        val exactBoundary = lockedAt + LottoGame.LOCK_DURATION_MILLIS
        val oneSecondAfter = exactBoundary + 1_000L

        assertTrue(PoolGenerator.isLockActive(lockedAt, lockedAt))
        assertTrue(PoolGenerator.isLockActive(lockedAt, oneSecondBefore))
        assertEquals(1_000L, PoolGenerator.remainingLockMillis(lockedAt, oneSecondBefore))
        assertEquals("00:00:01", PoolGenerator.formatCountdown(1_000L))
        assertEquals("23:59:59", PoolGenerator.formatCountdown(LottoGame.LOCK_DURATION_MILLIS - 1_000L))

        assertFalse(PoolGenerator.isLockActive(lockedAt, exactBoundary))
        assertEquals(0L, PoolGenerator.remainingLockMillis(lockedAt, exactBoundary))
        assertFalse(PoolGenerator.isLockActive(lockedAt, oneSecondAfter))
        assertFalse(PoolGenerator.isLockActive(null, oneSecondBefore))
    }

    @Test
    fun `csv parser fails cleanly on missing game data or empty input`() {
        val emptyResult = CsvDrawParser.parseCsvText("")
        assertTrue(emptyResult is CsvLoadResult.MissingOrInvalid)

        val badHeader = CsvDrawParser.parseCsvText("WRONG,HEADER,HERE\n")
        assertTrue(badHeader is CsvLoadResult.MissingOrInvalid)
    }

    @Test
    fun `match calculator and manual result parser behave accurately`() {
        val pool = listOf(2, 5, 11, 14, 19, 23, 27, 31, 34, 38, 40, 42)
        val win4 = listOf(5, 14, 23, 30, 38, 41)
        val match = PoolGenerator.calculateMatch(pool, win4)
        assertEquals(4, match.matchCount)
        assertEquals(listOf(5, 14, 23, 38), match.matchedNumbers)

        assertTrue(MainViewModel.parseResultNumbersInput("5-12-19-28-34-41", 42).isSuccess)
        assertTrue(MainViewModel.parseResultNumbersInput("5-5-19-28-34-41", 42).isFailure)
        assertTrue(MainViewModel.parseResultNumbersInput("5-12-19-28-34-45", 42).isFailure)
        assertTrue(MainViewModel.parseResultNumbersInput("5-12-19-28-34", 42).isFailure)
        assertTrue(MainViewModel.isValidIsoDate("2026-12-26"))
        assertFalse(MainViewModel.isValidIsoDate("12/26/2026"))
        assertFalse(MainViewModel.isValidIsoDate("2026-02-30"))
    }
}
