package com.bitcoins.frontend.state.session

import com.bitcoins.frontend.state.identity.MemorySessionStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PendingRequestsTest {
    private val storage = MemorySessionStorage()
    private var generated = 0
    private val pending = PendingRequests(storage) { "chave-${generated++}" }

    @Test
    fun theSameRequestReusesThePendingKey() {
        val first = pending.keyFor(PendingOperation.DEPOSIT, "100.00")

        assertEquals(first, pending.keyFor(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun equivalentAmountsAreTheSameRequest() {
        val first = pending.keyFor(PendingOperation.DEPOSIT, "100")

        assertEquals(first, pending.keyFor(PendingOperation.DEPOSIT, "100.0"))
        assertEquals(first, pending.keyFor(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun anotherAmountGetsItsOwnKeyWithoutOverwritingThePendingOne() {
        // O depósito de R$ 100,00 cai na rede; o de R$ 200,00 é feito com sucesso; repetir os
        // R$ 100,00 reenvia a chave original, e o depósito não é feito duas vezes (FR-055).
        val hundred = pending.keyFor(PendingOperation.DEPOSIT, "100.00")
        val twoHundred = pending.keyFor(PendingOperation.DEPOSIT, "200.00")
        pending.conclude(PendingOperation.DEPOSIT, "200.00")

        assertNotEquals(hundred, twoHundred)
        assertEquals(hundred, pending.keyFor(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun concludeDiscardsOnlyTheConcludedRequest() {
        val hundred = pending.keyFor(PendingOperation.DEPOSIT, "100.00")
        val twoHundred = pending.keyFor(PendingOperation.DEPOSIT, "200.00")

        pending.conclude(PendingOperation.DEPOSIT, "100")

        assertEquals(twoHundred, pending.keyFor(PendingOperation.DEPOSIT, "200.00"))
        assertNotEquals(hundred, pending.keyFor(PendingOperation.DEPOSIT, "100.00"))
    }

    @Test
    fun eachOperationHasItsOwnKeys() {
        val deposit = pending.keyFor(PendingOperation.DEPOSIT, "100.00")
        val purchase = pending.keyFor(PendingOperation.PURCHASE, "100.00")
        val sale = pending.keyFor(PendingOperation.SALE, "100.00")

        assertEquals(3, setOf(deposit, purchase, sale).size)
        pending.conclude(PendingOperation.PURCHASE, "100.00")
        assertEquals(deposit, pending.keyFor(PendingOperation.DEPOSIT, "100.00"))
        assertEquals(sale, pending.keyFor(PendingOperation.SALE, "100.00"))
    }

    @Test
    fun theKeysSurviveANewInstanceOverTheSameStorage() {
        val hundred = pending.keyFor(PendingOperation.SALE, "100.00")

        val reloaded = PendingRequests(storage) { "outra-${generated++}" }

        assertEquals(hundred, reloaded.keyFor(PendingOperation.SALE, "100.00"))
    }
}
