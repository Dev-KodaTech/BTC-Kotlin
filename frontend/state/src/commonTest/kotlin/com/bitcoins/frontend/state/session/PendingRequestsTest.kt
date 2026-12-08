package com.bitcoins.frontend.state.session

import com.bitcoins.frontend.state.identity.MemorySessionStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PendingRequestsTest {
    private val storage = MemorySessionStorage()
    private var generated = 0
    private var customer: String? = ANA
    private val pending = PendingRequests(storage, { customer }) { "chave-${generated++}" }

    private fun keyOf(
        operation: PendingOperation,
        amount: String,
    ): String = pending.keyFor(operation, amount).value

    @Test
    fun theSameRequestReusesThePendingKey() {
        val first = keyOf(PendingOperation.DEPOSIT, "100.00")

        assertEquals(first, keyOf(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun equivalentAmountsAreTheSameRequest() {
        val first = keyOf(PendingOperation.DEPOSIT, "100")

        assertEquals(first, keyOf(PendingOperation.DEPOSIT, "100.0"))
        assertEquals(first, keyOf(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun anotherAmountGetsItsOwnKeyWithoutOverwritingThePendingOne() {
        // O depósito de R$ 100,00 cai na rede; o de R$ 200,00 é feito com sucesso; repetir os
        // R$ 100,00 reenvia a chave original, e o depósito não é feito duas vezes (FR-055).
        val hundred = keyOf(PendingOperation.DEPOSIT, "100.00")
        val twoHundred = pending.keyFor(PendingOperation.DEPOSIT, "200.00")
        pending.conclude(twoHundred)

        assertNotEquals(hundred, twoHundred.value)
        assertEquals(hundred, keyOf(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun concludeDiscardsOnlyTheConcludedRequest() {
        val hundred = pending.keyFor(PendingOperation.DEPOSIT, "100.00")
        val twoHundred = keyOf(PendingOperation.DEPOSIT, "200.00")

        pending.conclude(hundred)

        assertEquals(twoHundred, keyOf(PendingOperation.DEPOSIT, "200.00"))
        assertNotEquals(hundred.value, keyOf(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun eachOperationHasItsOwnKeys() {
        val deposit = keyOf(PendingOperation.DEPOSIT, "100.00")
        val purchase = pending.keyFor(PendingOperation.PURCHASE, "100.00")
        val sale = keyOf(PendingOperation.SALE, "100.00")

        assertEquals(3, setOf(deposit, purchase.value, sale).size)
        pending.conclude(purchase)
        assertEquals(deposit, keyOf(PendingOperation.DEPOSIT, "100.00"))
        assertEquals(sale, keyOf(PendingOperation.SALE, "100.00"))
    }

    @Test
    fun theKeysSurviveANewInstanceOverTheSameStorage() {
        val hundred = keyOf(PendingOperation.SALE, "100.00")

        val reloaded = PendingRequests(storage, { customer }) { "outra-${generated++}" }

        assertEquals(hundred, reloaded.keyFor(PendingOperation.SALE, "100.00").value)
    }

    @Test
    fun anotherCustomerInTheSameTabNeverUsesNorConcludesThePendingKey() {
        // O depósito de R$ 100,00 de Ana fica sem resposta conclusiva; Ana sai e Bruno entra na mesma
        // aba e deposita R$ 100,00 com sucesso. A chave de Ana continua pendente: ao entrar de novo e
        // repetir o pedido, ela reenvia a chave original e o depósito não é feito duas vezes (FR-055).
        val ana = keyOf(PendingOperation.DEPOSIT, "100.00")

        customer = BRUNO
        val bruno = pending.keyFor(PendingOperation.DEPOSIT, "100.00")
        pending.conclude(bruno)

        customer = ANA
        assertNotEquals(ana, bruno.value)
        assertEquals(ana, keyOf(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun concludeDiscardsTheKeyOfTheCustomerWhoSentIt() {
        // A resposta chega depois que a sessão mudou: descarta a chave de quem enviou o pedido, e
        // não a do cliente da sessão atual.
        val sent = pending.keyFor(PendingOperation.PURCHASE, "50.00")
        customer = BRUNO
        val bruno = keyOf(PendingOperation.PURCHASE, "50.00")

        pending.conclude(sent)

        assertEquals(bruno, keyOf(PendingOperation.PURCHASE, "50.00"))
        customer = ANA
        assertNotEquals(sent.value, keyOf(PendingOperation.PURCHASE, "50.00"))
    }

    @Test
    fun withoutACustomerInTheSessionTheKeyIsNotStored() {
        customer = null

        val first = pending.keyFor(PendingOperation.DEPOSIT, "100.00")
        pending.conclude(first)

        assertNotEquals(first.value, keyOf(PendingOperation.DEPOSIT, "100.00"))
        assertTrue(storage.values.isEmpty())
    }

    private companion object {
        const val ANA = "ana@exemplo.com"
        const val BRUNO = "bruno@exemplo.com"
    }
}
