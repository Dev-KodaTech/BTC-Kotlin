package com.bitcoins.frontend.iosui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.contracts.MovementType
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test

/**
 * Troca de cliente no mesmo aparelho (Edge Cases, FR-019, US5 cenário 6; Constitution, isolamento
 * entre tenants): depois de "Sair" ou da expiração, o cliente seguinte não vê nada do anterior nas
 * abas Posição e Extrato, nem enquanto as primeiras leituras dele estão em andamento.
 */
@OptIn(ExperimentalTestApi::class)
class SessionIsolationTest {
    @Test
    fun theNextCustomerSeesNothingOfThePreviousOneAfterLogout() =
        runComposeUiTest {
            val backend = FakeBackend()
            start(backend)
            visitPositionAndStatementAsFirstCustomer(backend)

            onNodeWithText("Início").performClick()
            waitForIdle()
            // "Sair" fica no fim do Início rolável: sem rolar, o toque cai fora da janela e não desloga.
            onNodeWithText("Sair").performScrollTo().performClick()
            waitForIdle()
            // O logout levou ao login (passagem nova): o isolamento abaixo depende dessa transição.
            onNodeWithText(LOGIN_SUBTITLE).assertIsDisplayed()

            checkSecondCustomerSeesNothingOfTheFirst(backend)
        }

    @Test
    fun theNextCustomerSeesNothingOfThePreviousOneAfterExpiry() =
        runComposeUiTest {
            val backend = FakeBackend()
            start(backend)
            visitPositionAndStatementAsFirstCustomer(backend)

            backend.sessionStore.expire()
            waitForIdle()

            checkSecondCustomerSeesNothingOfTheFirst(backend)
        }

    private fun ComposeUiTest.start(backend: FakeBackend) {
        // Largura de iPhone: abaixo dos 840 dp, cada aba mostra só a lista (sem o painel de detalhe).
        setContent {
            TestHost {
                Box(Modifier.fillMaxHeight().requiredWidth(PHONE_WIDTH)) { BitcoinsApp(backend.dependencies) }
            }
        }
    }

    /** Cliente A, com um depósito e um investimento, abre Posição e Extrato e volta ao Início. */
    private fun ComposeUiTest.visitPositionAndStatementAsFirstCustomer(backend: FakeBackend) {
        backend.ledger.add(DEPOSITED)
        backend.ledger.record(MovementType.DEPOSIT, "op-a", DEPOSITED)
        backend.trading.investments += INVESTMENT
        backend.signIn()
        waitForIdle()

        onNodeWithText("Posição").performClick()
        waitForIdle()
        onAllNodesWithText(INVESTED_SHOWN).onFirst().assertIsDisplayed()

        onNodeWithText("Extrato").performClick()
        waitForIdle()
        onAllNodesWithText(DEPOSITED_SHOWN).onFirst().assertIsDisplayed()
    }

    /**
     * Cliente B entra sem movimentações nem investimentos, com as leituras seguradas, e abre Posição e
     * Extrato: nenhum valor de A aparece.
     */
    private fun ComposeUiTest.checkSecondCustomerSeesNothingOfTheFirst(backend: FakeBackend) {
        backend.ledger.entries.clear()
        backend.ledger.balanceCents = 0
        backend.trading.investments.clear()
        val reads = CompletableDeferred<Unit>()
        backend.account.holdReads = reads
        backend.trading.holdReads = reads
        backend.signIn(name = SECOND_CUSTOMER, email = SECOND_EMAIL)
        waitForIdle()
        onNodeWithText(SECOND_CUSTOMER).assertIsDisplayed()

        onNodeWithText("Posição").performClick()
        waitForIdle()
        onAllNodesWithText(INVESTED_SHOWN).assertCountEquals(0)
        onAllNodesWithText(CURRENT_VALUE_SHOWN).assertCountEquals(0)

        onNodeWithText("Extrato").performClick()
        waitForIdle()
        onAllNodesWithText(DEPOSITED_SHOWN).assertCountEquals(0)

        reads.complete(Unit)
        waitForIdle()
        onAllNodesWithText(DEPOSITED_SHOWN).assertCountEquals(0)
    }

    private companion object {
        const val LOGIN_SUBTITLE = "Acesse sua conta para continuar."
        const val SECOND_CUSTOMER = "Bruno Lima"
        const val SECOND_EMAIL = "bruno@exemplo.com"
        const val DEPOSITED = "1234.56"
        const val DEPOSITED_SHOWN = "R$ 1.234,56"
        const val INVESTED_SHOWN = "R$ 777,77"
        const val CURRENT_VALUE_SHOWN = "R$ 888,88"
        val PHONE_WIDTH = 400.dp
        val INVESTMENT =
            InvestmentResponse(
                id = "inv-a",
                purchasedAt = "2026-12-09T10:00:00-03:00",
                investedAmount = "777.77",
                purchasePrice = "264100.00",
                btcQuantity = "0.00294498",
                variationPercent = "14.29",
                currentGrossValue = "888.88",
            )
    }
}
