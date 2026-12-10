package com.bitcoins.frontend.iosui.account

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.iosui.TestHost
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Seletor do período do extrato (US4 cenário 2; FR-004, FR-008; research.md R-06, R-07). */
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
            // Mês do calendário no idioma fixado no seletor, não no do aparelho (CMP-7870).
            onAllNodesWithText("dezembro", substring = true, ignoreCase = true).fetchSemanticsNodes().let {
                assertTrue(it.isNotEmpty(), "mês do calendário fora do pt-BR")
            }
            // Rótulos curtos pelo texto exato: "Cancel" como substring casaria com o "Cancelar" próprio.
            listOf("Cancel", "OK").forEach { onAllNodesWithText(it).assertCountEquals(0) }
            listOf("Select ", "December", "Selected date").forEach {
                onAllNodesWithText(it, substring = true).assertCountEquals(0)
            }
        }

    @Test
    fun isoDatesRoundTripThroughThePickerMillis() {
        listOf("1970-01-01", "2024-02-29", "2026-12-08", "2000-03-01", "1969-12-31").forEach { iso ->
            assertEquals(iso, isoDateOf(millisOf(iso)!!))
        }
        assertEquals(0L, millisOf("1970-01-01"))
        assertEquals("2026-12-09", isoDateOf(1_796_774_400_000L))
        assertNull(millisOf("09/12/2026"))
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
    )
}
