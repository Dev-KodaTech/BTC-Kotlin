package com.bitcoins.frontend.iosui.account

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.iosui.TestHost
import com.bitcoins.frontend.iosui.assertNoMaterialEnglish
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Seletor do período do extrato (US4 cenário 2; FR-004, FR-008; research.md R-06, R-07), com o
 * calendário próprio em pt-BR (T119). "Hoje" é fixado em 9 de dezembro de 2026.
 */
@OptIn(ExperimentalTestApi::class)
class PeriodPickerDialogTest {
    private var applied: Pair<String?, String?>? = null
    private var dismissed = false

    @Test
    fun last90DaysReturnsTheDefaultPeriod() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = "2026-12-01", initialTo = "2026-12-08") } }

            onNodeWithText(LAST_90_DAYS).performClick()

            assertEquals(null to null, applied)
        }

    @Test
    fun cancelOnlyCloses() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = "2026-12-01", initialTo = "2026-12-08") } }

            onNodeWithText(CANCEL).performClick()

            assertNull(applied)
            assertTrue(dismissed)
        }

    @Test
    fun applyReturnsTheChosenDatesInIsoFormat() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = "2026-12-01", initialTo = "2026-12-08") } }

            onNodeWithText("01/12/2026").assertIsDisplayed()
            onNodeWithText("08/12/2026").assertIsDisplayed()
            onNodeWithText(APPLY).performClick()

            assertEquals("2026-12-01" to "2026-12-08", applied)
        }

    @Test
    fun anInvertedPeriodCanBeChosenSoTheStatementRefusesIt() =
        runComposeUiTest {
            // O seletor não impede o fim antes do início: a recusa com a mensagem da 001 é do extrato.
            setContent { TestHost { dialog(initialFrom = "2026-12-08", initialTo = "2026-12-01") } }

            onNodeWithText(APPLY).performClick()

            assertEquals("2026-12-08" to "2026-12-01", applied)
        }

    @Test
    fun withoutDatesApplyReturnsNoDates() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = null, initialTo = null) } }

            onAllNodesWithText(NOT_CHOSEN).assertCountEquals(2)
            onNodeWithText(APPLY).performClick()

            assertEquals(null to null, applied)
        }

    @Test
    fun everyVisibleTextIsInPortuguese() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = "2026-12-01", initialTo = "2026-12-08") } }

            listOf(TITLE, FROM, TO, APPLY, CANCEL, LAST_90_DAYS).forEach { onNodeWithText(it).assertIsDisplayed() }
            onNodeWithText("dezembro de 2026").assertIsDisplayed()
            // Rótulos curtos pelo texto exato: "Cancel" como substring casaria com o "Cancelar" próprio.
            listOf("Cancel", "OK").forEach { onAllNodesWithText(it).assertCountEquals(0) }
            listOf("Select ", "December", "Selected date").forEach {
                onAllNodesWithText(it, substring = true).assertCountEquals(0)
            }
        }

    @Test
    fun nothingFromMaterialIsShownOrAnnouncedInEnglish() =
        runComposeUiTest {
            // Mês com o dia de hoje: o `DatePicker` do Material 3 anunciaria "Today" nele.
            setContent { TestHost { dialog(initialFrom = "2026-12-01", initialTo = "2026-12-08") } }
            waitForIdle()
            assertNoMaterialEnglish()

            onNodeWithText(TO).performClick()
            waitForIdle()
            assertNoMaterialEnglish()
        }

    @Test
    fun choosingADayInTheCalendarSetsTheDateBeingEdited() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = "2026-12-01", initialTo = "2026-12-08") } }

            onNodeWithContentDescription("Mês anterior").performClick()
            onNodeWithContentDescription("15 de novembro de 2026").performClick()
            onNodeWithText("15/11/2026").assertIsDisplayed()

            onNodeWithText(TO).performClick()
            onNodeWithContentDescription("20 de dezembro de 2026").performClick()
            onNodeWithText("20/12/2026").assertIsDisplayed()
            onNodeWithText(APPLY).performClick()

            assertEquals("2026-11-15" to "2026-12-20", applied)
        }

    @Test
    fun theArrowsMoveByMonthAndByYear() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = "2026-12-01", initialTo = "2026-12-08") } }

            onNodeWithText("dezembro de 2026").assertIsDisplayed()
            onNodeWithContentDescription("Próximo mês").performClick()
            onNodeWithText("janeiro de 2027").assertIsDisplayed()
            onNodeWithContentDescription("Ano anterior").performClick()
            onNodeWithText("janeiro de 2026").assertIsDisplayed()
            onNodeWithContentDescription("Mês anterior").performClick()
            onNodeWithText("dezembro de 2025").assertIsDisplayed()
            onNodeWithContentDescription("Próximo ano").performClick()
            onNodeWithText("dezembro de 2026").assertIsDisplayed()
        }

    @Test
    fun todayIsAnnouncedInPortuguese() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = "2026-12-01", initialTo = "2026-12-08") } }

            onNodeWithContentDescription("9 de dezembro de 2026, hoje").assertIsDisplayed()
        }

    @Test
    fun withoutDatesTheCalendarOpensOnTodaysMonth() =
        runComposeUiTest {
            setContent { TestHost { dialog(initialFrom = null, initialTo = null) } }

            onNodeWithText("dezembro de 2026").assertIsDisplayed()
        }

    @Test
    fun isoDatesRoundTripThroughEpochDays() {
        listOf("1970-01-01", "2024-02-29", "2026-12-08", "2000-03-01", "1969-12-31").forEach { iso ->
            assertEquals(iso, isoDateOfEpochDay(epochDayOf(iso)!!))
        }
        assertEquals(0L, epochDayOf("1970-01-01"))
        assertEquals("2026-12-09", isoDateOfEpochDay(TODAY_EPOCH_DAY))
        assertNull(epochDayOf("09/12/2026"))
    }

    @Test
    fun weeksStartOnSunday() {
        // 1º de dezembro de 2026 é uma terça-feira e 1º de janeiro de 1970, uma quinta.
        assertEquals(2, leadingBlanks(2026, 12))
        assertEquals(4, leadingBlanks(1970, 1))
    }

    @Composable
    private fun dialog(
        initialFrom: String?,
        initialTo: String?,
    ) = PeriodPickerDialog(
        initialFrom = initialFrom,
        initialTo = initialTo,
        onApply = { from, to -> applied = from to to },
        onDismiss = { dismissed = true },
        today = TODAY,
    )

    private companion object {
        const val TODAY = "2026-12-09"
        const val TODAY_EPOCH_DAY = 20_796L
    }
}
