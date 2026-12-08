package com.bitcoins.infrastructure.persistence

import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SpringTransactionRunnerTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    private val runner by lazy { SpringTransactionRunner(TransactionTemplate(transactionManager)) }

    @BeforeTest
    fun createProbeTable() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS transaction_probe (value TEXT NOT NULL)")
        jdbc.execute("TRUNCATE transaction_probe")
    }

    @Test
    fun `confirma as escritas quando o bloco retorna sucesso`() {
        val result =
            runner.inTransaction("indisponível") {
                jdbc.update("INSERT INTO transaction_probe VALUES ('a')")
                Outcome.Success(1)
            }

        assertEquals(Outcome.Success(1), result)
        assertEquals(1, count())
    }

    @Test
    fun `desfaz as escritas quando o bloco retorna falha`() {
        val result =
            runner.inTransaction<Int, String>("indisponível") {
                jdbc.update("INSERT INTO transaction_probe VALUES ('a')")
                Outcome.Failure("regra violada")
            }

        assertEquals(Outcome.Failure("regra violada"), result)
        assertEquals(0, count())
    }

    @Test
    fun `falha de banco vira o erro do contrato e desfaz as escritas`() {
        val result =
            runner.inTransaction<Int, String>("indisponível") {
                jdbc.update("INSERT INTO transaction_probe VALUES ('a')")
                jdbc.update("INSERT INTO tabela_inexistente VALUES (1)")
                Outcome.Success(1)
            }

        assertEquals(Outcome.Failure("indisponível"), result)
        assertEquals(0, count())
    }

    private fun count(): Int = jdbc.queryForObject("SELECT count(*) FROM transaction_probe", Int::class.java)!!
}
