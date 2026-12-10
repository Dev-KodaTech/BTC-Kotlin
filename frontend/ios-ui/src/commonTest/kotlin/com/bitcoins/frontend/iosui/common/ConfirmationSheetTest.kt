package com.bitcoins.frontend.iosui.common

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.iosui.TestHost
import com.bitcoins.frontend.iosui.assertNoMaterialEnglish
import kotlin.test.Test
import kotlin.test.assertEquals

/** Folha de confirmação (FR-008a): só Confirmar envia; tudo o que ela mostra e anuncia é pt-BR (FR-004). */
@OptIn(ExperimentalTestApi::class)
class ConfirmationSheetTest {
    private var confirmed = 0
    private var cancelled = 0

    @Test
    fun confirmSendsAndCancelDoesNot() =
        runComposeUiTest {
            setContent { TestHost { sheet() } }

            onNodeWithText("Depositar R$ 1.000,00").assertIsDisplayed()
            onNodeWithText("Cancelar").performClick()
            assertEquals(0 to 1, confirmed to cancelled)

            onNodeWithText("Confirmar").performClick()
            assertEquals(1 to 1, confirmed to cancelled)
        }

    @Test
    fun theTitleIsSpokenInPortuguese() =
        runComposeUiTest {
            setContent { TestHost { sheet() } }

            onNodeWithContentDescription("Depositar mil reais").assertIsDisplayed()
        }

    @Test
    fun nothingFromMaterialIsShownOrAnnouncedInEnglish() =
        runComposeUiTest {
            setContent { TestHost { sheet() } }
            waitForIdle()

            assertNoMaterialEnglish()
        }

    @androidx.compose.runtime.Composable
    private fun sheet() =
        ConfirmationSheet(
            kind = OperationKind.DEPOSIT,
            amount = "R$ 1.000,00",
            onConfirm = { confirmed++ },
            onCancel = { cancelled++ },
        )
}
