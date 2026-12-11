package com.bitcoins.frontend.iosui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.iosui.common.ADVANCE_TAG
import com.bitcoins.frontend.iosui.common.AMOUNT_FIELD_TAG
import com.bitcoins.frontend.iosui.common.RETRY
import com.bitcoins.frontend.state.AmountEntry
import com.bitcoins.shared.contracts.AmountRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * Fluxo de valor do SC-001 em nível de tela (research.md R-07), primeira parte (US1 e US2): cadastro
 * com login automático, Início com saldo, cotação e volume, depósito e compra pela folha de
 * confirmação, nos formatos da 001. A compra sem resposta é repetida com a mesma chave (FR-025).
 * Segunda parte (US3): posição com variação de sinal e ícone, detalhe do investimento e venda com
 * reinvestimento da sobra; a posição volta atualizada. Terceira parte (US4): o extrato tem as
 * movimentações do depósito, da compra e da venda (resgate e reinvestimento), da mais recente para
 * a mais antiga, e o detalhe do resgate mostra o investimento de origem.
 *
 * Cada tela é conferida nos formatos da 001: `R$ 1.234,56`, `0,00100000 BTC` e `dd/MM/aaaa HH:mm`.
 * Nenhuma espera fixa: só `waitForIdle`, que espera a composição e as corrotinas do teste assentarem.
 */
@OptIn(ExperimentalTestApi::class)
class Sc001FlowTest {
    @Test
    fun registerDepositPurchaseAndSellOnTheDevice() =
        runComposeUiTest {
            val backend = FakeBackend()
            // Largura de iPhone em retrato: a janela do teste no simulador é larga, e o `TwoPaneLayout`
            // mostraria lista e detalhe lado a lado (US6), duplicando os valores na tela.
            setContent {
                TestHost {
                    Box(Modifier.fillMaxHeight().requiredWidth(PHONE_WIDTH)) { BitcoinsApp(backend.dependencies) }
                }
            }

            register()
            onNodeWithText(CUSTOMER_NAME).assertIsDisplayed()
            onNodeWithText("R$ 0,00").assertIsDisplayed()
            onNodeWithText("R$ 264.100,00").assertIsDisplayed()
            onNodeWithText("0,00300000 BTC").assertIsDisplayed()

            operate("Depositar", "1000")
            onNodeWithText("Depósito realizado").assertIsDisplayed()
            onNodeWithText("Novo saldo").assertIsDisplayed()
            onAllNodesWithText(OCCURRED_AT_SHOWN).onFirst().assertIsDisplayed()
            onNodeWithContentDescription("Voltar").performClick()
            waitForIdle()
            onNodeWithText("R$ 1.000,00").assertIsDisplayed()

            // A primeira resposta da compra se perde: "Tentar de novo" reenvia a mesma chave.
            backend.trading.nextFailure = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            operate("Comprar", "500")
            onNodeWithText(RETRY).performClick()
            waitForIdle()

            onNodeWithText("Compra realizada").assertIsDisplayed()
            onNodeWithText("0,00189000 BTC").assertIsDisplayed()
            assertEquals(listOf(AmountRequest("500"), AmountRequest("500")), backend.trading.purchaseRequests)
            assertEquals(2, backend.trading.purchaseKeys.size)
            assertEquals(backend.trading.purchaseKeys[0], backend.trading.purchaseKeys[1])
            assertEquals(1, backend.account.depositKeys.size)

            // Segunda parte (US3): aba Posição → detalhe do investimento → Vender 100 → Confirmar.
            onNodeWithText("Posição").performClick()
            waitForIdle()
            onNodeWithText("Meus investimentos").assertIsDisplayed()
            // Variação do investimento e do total: sinal no texto e ícone falado como "perda" (FR-015).
            onAllNodesWithText("-0,08%").onFirst().assertIsDisplayed()
            onAllNodesWithContentDescription("perda").onFirst().assertIsDisplayed()
            onNode(hasText("Compra em") and hasClickAction()).performClick()
            waitForIdle()
            onNodeWithText("0,00189000 BTC").assertIsDisplayed()
            // Data e hora da 001 (`dd/MM/aaaa HH:mm`, America/Sao_Paulo), falada por extenso.
            onAllNodesWithText(OCCURRED_AT_SHOWN).onFirst().assertIsDisplayed()

            operate("Vender", "100")
            onNodeWithText("Venda realizada").assertIsDisplayed()
            onNodeWithText("0,00037893 BTC").assertIsDisplayed()
            // O card da venda é longo na largura de iPhone: o reinvestimento fica abaixo da dobra.
            onNodeWithText("Reinvestimento da sobra").performScrollTo().assertIsDisplayed()
            assertEquals(listOf(AmountRequest("100")), backend.trading.saleRequests)
            assertEquals("600.00", backend.ledger.balance())

            onNodeWithText("Ver posição").performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("Meus investimentos").assertIsDisplayed()
            onAllNodesWithText("R$ 399,07").onFirst().assertIsDisplayed()

            // Terceira parte (US4): aba Extrato com as movimentações das três operações (SC-001).
            checkStatement(backend)
        }

    /** Extrato com depósito, compra, resgate e reinvestimento; o detalhe do resgate mostra a origem. */
    private fun ComposeUiTest.checkStatement(backend: FakeBackend) {
        onNodeWithText("Extrato").performClick()
        waitForIdle()
        onNodeWithText("Últimos 90 dias").assertIsDisplayed()
        onNodeWithText("4 movimentação(ões)").assertIsDisplayed()
        // Da mais recente para a mais antiga; a lista pode passar da altura da tela.
        val statement = onNode(hasScrollToNodeAction())
        listOf("Reinvestimento", "Resgate", "Compra", "Depósito").forEach { type ->
            statement.performScrollToNode(hasText(type) and hasClickAction())
            onNode(hasText(type) and hasClickAction()).assertIsDisplayed()
        }
        onNode(hasText("Depósito") and hasText("R$ 1.000,00") and hasClickAction()).assertIsDisplayed()
        statement.performScrollToNode(hasText("Resgate") and hasClickAction())
        onNode(hasText("Resgate") and hasClickAction()).performClick()
        waitForIdle()
        onNodeWithText("Investimento de origem").performScrollTo().assertIsDisplayed()
        onNodeWithText("inv-${backend.trading.purchaseKeys[0]}").performScrollTo().assertIsDisplayed()
        onAllNodesWithText(OCCURRED_AT_SHOWN).onFirst().assertIsDisplayed()
    }

    private fun ComposeUiTest.register() {
        onNodeWithText("Ainda não tem conta? Cadastre-se").performClick()
        waitForIdle()
        field("Nome").performTextInput(CUSTOMER_NAME)
        field("Email").performTextInput(CUSTOMER_EMAIL)
        field("Senha (8 a 128 caracteres)").performTextInput("senha-segura-1")
        onNode(hasText("Criar conta") and hasClickAction()).performClick()
        waitForIdle()
    }

    /** No Início: abre a operação, digita o valor, avança e confirma na folha com o título esperado. */
    private fun ComposeUiTest.operate(
        verb: String,
        typed: String,
    ) {
        // Depositar, no Início, é só ícone: achado pela descrição de acessibilidade.
        onNode((hasText(verb) or hasContentDescription(verb)) and hasClickAction()).performClick()
        waitForIdle()
        onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput(typed)
        onNodeWithTag(ADVANCE_TAG).performClick()
        waitForIdle()
        val title = "$verb ${AmountEntry.display(typed)}"
        // Se a folha não abrir, a falha mostra a tela inteira (todas as raízes, a folha é um popup).
        if (onAllNodesWithText(title).fetchSemanticsNodes().isEmpty()) {
            val roots = onAllNodes(isRoot())
            val screen = roots.fetchSemanticsNodes().indices.joinToString("\n") { roots[it].printToString() }
            fail("Folha de confirmação sem '$title'. Tela:\n$screen")
        }
        onAllNodesWithText(title).onFirst().assertIsDisplayed()
        onNodeWithText("Confirmar").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.field(label: String) = onNode(hasSetTextAction() and hasContentDescription(label))

    private companion object {
        /** `OCCURRED_AT` dos fakes (2026-12-09T10:00:00-03:00) como a tela o mostra. */
        const val OCCURRED_AT_SHOWN = "09/12/2026 10:00"

        /** Abaixo dos 840 dp do `TwoPaneLayout`: a seleção navega para o detalhe empilhado. */
        val PHONE_WIDTH = 400.dp
    }
}
