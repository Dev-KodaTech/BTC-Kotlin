package com.bitcoins.bootstrap

import com.bitcoins.bootstrap.config.SecurityConfig
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** A aplicação não sobe com JWT_SECRET ausente, inválido ou curto (research.md R-06). */
class JwtSecretTest {
    @Test
    fun `aceita segredo Base64 de 256 bits`() {
        val secret = Base64.getEncoder().encodeToString(ByteArray(32) { 1 })

        assertEquals(32, SecurityConfig.secretKeyFrom(secret).encoded.size)
    }

    @Test
    fun `recusa segredo ausente, fora de Base64 ou menor que 256 bits`() {
        val short = Base64.getEncoder().encodeToString(ByteArray(31) { 1 })
        listOf("", "   ", "@@@nao-base64@@@", short).forEach {
            assertFailsWith<IllegalStateException>("segredo: '$it'") { SecurityConfig.secretKeyFrom(it) }
        }
    }
}
