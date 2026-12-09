package com.bitcoins.frontend.state.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Armazenamento da sessão no iOS: só memória (specs/002-ios-app/data-model.md §1.2). */
class InMemorySessionStorageTest {
    private val storage = InMemorySessionStorage()

    @Test
    fun absentKeyReadsAsNull() {
        assertNull(storage.read("session.token"))
    }

    @Test
    fun writeReadAndRemoveByKey() {
        storage.write("session.token", "jwt")
        storage.write("session.customerName", "Ana")

        assertEquals("jwt", storage.read("session.token"))

        storage.remove("session.token")

        assertNull(storage.read("session.token"))
        assertEquals("Ana", storage.read("session.customerName"))
    }

    @Test
    fun writeReplacesThePreviousValue() {
        storage.write("session.token", "jwt-1")
        storage.write("session.token", "jwt-2")

        assertEquals("jwt-2", storage.read("session.token"))
    }

    @Test
    fun clearRemovesEveryKeyAtOnce() {
        storage.write("session.token", "jwt")
        storage.write("pending.ana@exemplo.com.DEPOSIT.100", "chave")

        storage.clear()

        assertNull(storage.read("session.token"))
        assertNull(storage.read("pending.ana@exemplo.com.DEPOSIT.100"))
    }
}
