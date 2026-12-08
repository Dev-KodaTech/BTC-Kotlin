package com.bitcoins.domain.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class OutcomeTest {
    private val success: Outcome<Int, String> = Outcome.Success(2)
    private val failure: Outcome<Int, String> = Outcome.Failure("erro")

    @Test
    fun `map transforma o valor de um sucesso`() {
        assertEquals(Outcome.Success(4), success.map { it * 2 })
    }

    @Test
    fun `map preserva a falha sem chamar a transformacao`() {
        assertEquals(failure, failure.map { error("não deve ser chamado") })
    }

    @Test
    fun `flatMap encadeia um sucesso com outra operacao`() {
        assertEquals(Outcome.Success("2"), success.flatMap { Outcome.Success(it.toString()) })
        assertEquals(Outcome.Failure("segunda"), success.flatMap { Outcome.Failure("segunda") })
    }

    @Test
    fun `flatMap preserva a primeira falha`() {
        assertEquals(failure, failure.flatMap<Int, String, Int> { error("não deve ser chamado") })
    }

    @Test
    fun `fold aplica o ramo correspondente`() {
        assertEquals("ok 2", success.fold(onSuccess = { "ok $it" }, onFailure = { "falha $it" }))
        assertEquals("falha erro", failure.fold(onSuccess = { "ok $it" }, onFailure = { "falha $it" }))
    }

    @Test
    fun `mapError transforma o erro e preserva o sucesso`() {
        assertEquals<Outcome<Int, Int>>(Outcome.Failure(4), failure.mapError { it.length })
        val untouched: Outcome<Int, Int> = success.mapError { error("não deve ser chamado") }
        assertEquals(Outcome.Success(2), untouched)
    }
}
