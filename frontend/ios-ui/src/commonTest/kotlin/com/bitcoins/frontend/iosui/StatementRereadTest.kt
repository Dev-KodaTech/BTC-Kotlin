package com.bitcoins.frontend.iosui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.iosui.account.EMPTY_STATEMENT
import com.bitcoins.frontend.iosui.common.ADVANCE_TAG
import com.bitcoins.frontend.iosui.common.AMOUNT_FIELD_TAG
import com.bitcoins.frontend.iosui.common.CHECK_STATEMENT
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * O extrato volta a ser lido sempre que a aba Extrato volta a ser exibida, pela troca de aba ou por
 * "Conferir extrato": a movimentação recém-efetivada aparece sem puxar a lista (FR-026; US2 cenário 1;
 * T123). Na volta do detalhe da movimentação, a lista lida continua, sem nova leitura.
 */
@OptIn(ExperimentalTestApi::class)
class StatementRereadTest {
    @Test
    fun aDepositShowsInTheStatementWhenTheTabIsShownAgain() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { Phone { BitcoinsApp(backend.dependencies) } } }
            backend.signIn()
            waitForIdle()
            onNodeWithText("Extrato").performClick()
            waitForIdle()
            onNodeWithText(EMPTY_STATEMENT).assertIsDisplayed()

            onNodeWithText("Início").performClick()
            waitForIdle()
            deposit("1000")
            onNodeWithText("Depósito realizado").assertIsDisplayed()

            onNodeWithText("Extrato").performClick()
            waitForIdle()
            onNodeWithText("1 movimentação(ões)").assertIsDisplayed()
            onNode(hasText("Depósito") and hasText("R$ 1.000,00") and hasClickAction()).assertIsDisplayed()
        }

    @Test
    fun checkingTheStatementAfterALostResponseShowsTheDeposit() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { Phone { BitcoinsApp(backend.dependencies) } } }
            backend.signIn()
            waitForIdle()
            onNodeWithText("Extrato").performClick()
            waitForIdle()
            onNodeWithText(EMPTY_STATEMENT).assertIsDisplayed()

            onNodeWithText("Início").performClick()
            waitForIdle()
            backend.account.loseNextResponse = true
            deposit("1000")
            onNodeWithText(CHECK_STATEMENT).performClick()
            waitForIdle()

            onNodeWithText("1 movimentação(ões)").assertIsDisplayed()
            onNode(hasText("Depósito") and hasText("R$ 1.000,00") and hasClickAction()).assertIsDisplayed()
        }

    @Test
    fun comingBackFromTheEntryDetailKeepsTheListWithoutReading() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { Phone { BitcoinsApp(backend.dependencies) } } }
            backend.signIn()
            waitForIdle()
            deposit("1000")
            onNodeWithText("Extrato").performClick()
            waitForIdle()
            val reads = backend.account.statementCalls

            onNode(hasText("Depósito") and hasClickAction()).performClick()
            waitForIdle()
            onNodeWithContentDescription("Voltar").performClick()
            waitForIdle()

            onNodeWithText("1 movimentação(ões)").assertIsDisplayed()
            assertEquals(reads, backend.account.statementCalls)
        }

    /** No Início: abre o depósito, digita o valor, avança e confirma na folha. */
    private fun ComposeUiTest.deposit(typed: String) {
        onNodeWithContentDescription("Depositar").performClick()
        waitForIdle()
        onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput(typed)
        onNodeWithTag(ADVANCE_TAG).performClick()
        waitForIdle()
        onNodeWithText("Confirmar").performClick()
        waitForIdle()
    }
}

/** Largura de iPhone, abaixo dos 840 dp do `TwoPaneLayout`: a movimentação abre o detalhe empilhado. */
@Composable
private fun Phone(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxHeight().requiredWidth(400.dp)) { content() }
}
