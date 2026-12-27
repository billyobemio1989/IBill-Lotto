package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.LockDocument
import com.example.data.TicketDocument
import com.example.domain.CsvDrawParser
import com.example.domain.CsvLoadResult
import com.example.domain.LottoGame
import com.example.ui.screens.GenerateScreen
import com.example.ui.theme.IBillLottoTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name and bundled csv asset load accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("iBILL Lotto", context.getString(R.string.app_name))

        val loaded = CsvDrawParser.loadFromAssets(context)
        assertTrue(loaded is CsvLoadResult.Success)
        val success = loaded as CsvLoadResult.Success
        assertEquals(1640, success.drawsByGame.getValue(LottoGame.GAME_6_42).size)
        assertEquals(1646, success.drawsByGame.getValue(LottoGame.GAME_6_45).size)
        assertEquals(1639, success.drawsByGame.getValue(LottoGame.GAME_6_49).size)
        assertEquals(1647, success.drawsByGame.getValue(LottoGame.GAME_6_55).size)
        assertEquals(1580, success.drawsByGame.getValue(LottoGame.GAME_6_58).size)

        val missing = CsvDrawParser.loadFromAssets(context, "does_not_exist.csv")
        assertTrue(missing is CsvLoadResult.MissingOrInvalid)
    }

    @Test
    fun `generate screen displays locked state, system 12 cost notice, sorted line, and disclaimer`() {
        val now = 1_700_000_000_000L
        val lockedAt = Timestamp(Date(now - 60_000L))
        val ticket = TicketDocument(
            id = "t_1",
            gameKey = LottoGame.GAME_6_42.gameKey,
            numbersShuffled = listOf(18L, 4L, 37L, 9L, 41L, 22L, 13L, 34L, 42L, 27L, 40L, 31L),
            numbersSorted = listOf(4L, 9L, 13L, 18L, 22L, 27L, 31L, 34L, 37L, 40L, 41L, 42L),
            combosCount = 924L,
            estimatedCostPhp = 23100L,
            drawSchedule = LottoGame.GAME_6_42.drawSchedule,
            drawsAnalyzed = 1640L,
            generatedAt = lockedAt,
        )
        val lock = LockDocument(
            id = LottoGame.GAME_6_42.gameKey,
            gameKey = LottoGame.GAME_6_42.gameKey,
            ticketId = "t_1",
            lockedAt = lockedAt,
            updatedAt = lockedAt,
        )

        composeTestRule.setContent {
            IBillLottoTheme {
                GenerateScreen(
                    selectedGame = LottoGame.GAME_6_42,
                    drawsAnalyzed = 1640,
                    locksByGame = mapOf(LottoGame.GAME_6_42 to lock),
                    latestTicketForGame = ticket,
                    nowMillis = now,
                    isGenerating = false,
                    onSelectGame = {},
                    onGenerateClick = {},
                    onOpenTickets = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("924 combinations · about ₱23,100").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("sorted_line_box").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("lock_status_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("odds_disclaimer_banner").performScrollTo().assertIsDisplayed()
    }
}
