package com.bitcoins.application.shared

import com.bitcoins.domain.shared.Outcome
import kotlin.test.Test
import kotlin.test.assertEquals

/** Garante que o falso respeita o contrato da porta usada pelos testes dos casos de uso. */
class FakeTransactionRunnerTest {
    private val runner = FakeTransactionRunner()

    @Test
    fun `confirma quando o bloco retorna sucesso`() {
        val result = runner.inTransaction("indisponível") { Outcome.Success(1) }

        assertEquals(Outcome.Success(1), result)
        assertEquals(1, runner.commits)
        assertEquals(0, runner.rollbacks)
    }

    @Test
    fun `desfaz quando o bloco retorna falha`() {
        val result = runner.inTransaction<Int, String>("indisponível") { Outcome.Failure("regra") }

        assertEquals(Outcome.Failure("regra"), result)
        assertEquals(0, runner.commits)
        assertEquals(1, runner.rollbacks)
    }

    @Test
    fun `banco indisponivel devolve o erro do contrato sem executar o bloco`() {
        runner.unavailable = true

        val result = runner.inTransaction<Int, String>("indisponível") { error("não deve executar") }

        assertEquals(Outcome.Failure("indisponível"), result)
    }
}
