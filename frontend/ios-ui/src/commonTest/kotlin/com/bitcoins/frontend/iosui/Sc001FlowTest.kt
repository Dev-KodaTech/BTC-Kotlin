package com.bitcoins.frontend.iosui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.iosui.common.AMOUNT_FIELD_TAG
import com.bitcoins.frontend.iosui.common.RETRY
import com.bitcoins.shared.contracts.AmountRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * Fluxo de valor do SC-001 em nível de tela (research.md R-07), primeira parte (US1 e US2): cadastro
 * com login automático, Início com saldo, cotação e volume, depósito e compra pela folha de
 * confirmação, nos formatos da 001. A compra sem resposta é repetida com a mesma chave (FR-025).
 */
@OptIn(ExperimentalTestApi::class)
class Sc001FlowTest {
    @Test
    fun registerDepositAndPurchaseOnTheDevice() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { BitcoinsApp(backend.dependencies) } }

            register()
            onNodeWithText(CUSTOMER_NAME).assertIsDisplayed()
            onNodeWithText("R$ 0,00").assertIsDisplayed()
            onNodeWithText("R$ 264.100,00").assertIsDisplayed()
            onNodeWithText("0,00300000 BTC").assertIsDisplayed()

            operate("Depositar", "1000")
            onNodeWithText("Depósito realizado").assertIsDisplayed()
            onNodeWithText("Novo saldo").assertIsDisplayed()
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
        onNodeWithText(verb).performClick()
        waitForIdle()
        onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput(typed)
        onNodeWithText("Avançar").performClick()
        waitForIdle()
        val amount = if (typed == "1000") "R$ 1.000,00" else "R$ $typed,00"
        val title = "$verb $amount"
        // Se a folha não abrir, a falha mostra a tela inteira (todas as raízes, a folha é um popup).
        if (onAllNodesWithText(title).fetchSemanticsNodes().isEmpty()) {
            val roots = onAllNodes(isRoot())
            val screen = roots.fetchSemanticsNodes().indices.joinToString("\n") { roots[it].printToString() }
            fail("Folha de confirmação sem '$title'. Tela:\n$screen")
        }
        onNodeWithText(title).assertIsDisplayed()
        onNodeWithText("Confirmar").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.field(label: String) = onNode(hasSetTextAction() and hasContentDescription(label))
}
