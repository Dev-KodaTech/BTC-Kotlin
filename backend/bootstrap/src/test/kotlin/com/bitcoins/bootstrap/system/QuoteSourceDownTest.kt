package com.bitcoins.bootstrap.system

import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.body
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.QuoteResponse
import org.springframework.test.web.servlet.MvcResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * SC-006: com a fonte de cotação fora do ar, 100% das compras e vendas são recusadas com
 * `QUOTE_UNAVAILABLE` sem alterar nada, enquanto a cotação e a posição são servidas com a última
 * cotação conhecida, sinalizada como defasada. Cobre erro do servidor, corpo malformado, preços
 * inválidos e conexão encerrada. Bloqueio da fonte (403, 429) não entra aqui: ele suspende o portão
 * por 10 s e afetaria os demais testes do mesmo contexto; está coberto nos testes do portão.
 */
class QuoteSourceDownTest : SystemTestBase() {
    @Test
    fun `fonte fora do ar - toda compra e venda recusada, cotacao e posicao defasadas`() {
        val ana = customerWithPosition()
        val before = stateOf(ana)

        DOWN_MODES.forEach { mode ->
            source.mode = mode
            dropCurrentQuote()

            val refused =
                AMOUNTS.flatMap { amount ->
                    listOf(trade { api.purchase(ana, amount) }, trade { api.sale(ana, amount) })
                }
            refused.forEach { assertError(it, 503, ErrorCode.QUOTE_UNAVAILABLE) }
            assertEquals(before, stateOf(ana), "modo $mode alterou dados")

            assertEquals(LAST_KNOWN, currentQuote(ana), "cotação no modo $mode")
            val position = position(ana)
            assertEquals(LAST_KNOWN, position.quote, "cotação da posição no modo $mode")
            assertEquals(
                listOf(Valuation("-4.00", "960.00")),
                position.investments.map(::valuationOf),
                "avaliação no modo $mode",
            )
        }
    }

    @Test
    fun `com a fonte de volta, compra e cotacao voltam a usar a cotacao ao vivo`() {
        val ana = customerWithPosition()
        source.mode = SourceMode.SERVER_ERROR
        dropCurrentQuote()
        assertError(trade { api.purchase(ana, "100.00") }, 503, ErrorCode.QUOTE_UNAVAILABLE)

        source.mode = SourceMode.AVAILABLE
        dropCurrentQuote()

        assertEquals(201, trade { api.purchase(ana, "100.00") }.response.status)
        assertEquals(false, currentQuote(ana).stale)
    }

    @Test
    fun `sem cotacao conhecida - cotacao 503, posicao sem avaliacao e operacoes recusadas`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        assertEquals(201, api.deposit(ana, "1000.00").response.status)
        insertInvestment(ana, "2026-01-01T12:00:00Z")
        source.mode = SourceMode.SERVER_ERROR

        assertError(api.currentQuote(ana.token), 503, ErrorCode.QUOTE_UNAVAILABLE)
        val position = position(ana)
        assertNull(position.quote)
        assertEquals(listOf(Valuation(null, null)), position.investments.map(::valuationOf))
        assertError(trade { api.purchase(ana, "100.00") }, 503, ErrorCode.QUOTE_UNAVAILABLE)
        assertError(trade { api.sale(ana, "100.00") }, 503, ErrorCode.QUOTE_UNAVAILABLE)
        assertEquals("1000.00", balanceOf(ana).toPlainString())
    }

    /** Ana com 2.000,00 depositados e uma compra de 1.000,00 feita com a fonte no ar (vira a última conhecida). */
    private fun customerWithPosition(): AuthenticatedCustomer {
        val ana = api.registerAndLogin("ana@exemplo.com")
        assertEquals(201, api.deposit(ana, "2000.00").response.status)
        source.buyPrice = LAST_KNOWN.buyPrice
        source.sellPrice = LAST_KNOWN.sellPrice
        val purchase = trade { api.purchase(ana, "1000.00") }
        assertEquals(201, purchase.response.status, purchase.body())
        assertEquals(LAST_KNOWN.copy(stale = false), currentQuote(ana))
        return ana
    }

    private fun trade(operation: () -> MvcResult): MvcResult {
        releaseLiveSlot()
        return operation()
    }

    /** Remove a cotação corrente das telas (TTL de 30 s), para que a próxima consulta vá à fonte. */
    private fun dropCurrentQuote() {
        redis.delete("quote:current")
    }

    private fun currentQuote(customer: AuthenticatedCustomer): QuoteResponse {
        val result = api.currentQuote(customer.token)
        assertEquals(200, result.response.status, result.body())
        return ApiJson.decodeFromString(QuoteResponse.serializer(), result.body()).copy(quotedAt = QUOTED_AT)
    }

    private fun position(customer: AuthenticatedCustomer): PositionResponse {
        val result = api.position(customer.token)
        assertEquals(200, result.response.status, result.body())
        val position = ApiJson.decodeFromString(PositionResponse.serializer(), result.body())
        return position.copy(quote = position.quote?.copy(quotedAt = QUOTED_AT))
    }

    private fun valuationOf(investment: InvestmentResponse): Valuation =
        Valuation(investment.variationPercent, investment.currentGrossValue)

    /** Saldo, movimentações, investimentos e eventos do cliente: nada pode mudar com a fonte fora do ar. */
    private fun stateOf(customer: AuthenticatedCustomer): List<Any?> =
        listOf(
            balanceOf(customer),
            jdbc.queryForList("SELECT * FROM ledger_entry WHERE customer_id = ? ORDER BY sequence", customer.id),
            jdbc.queryForList("SELECT * FROM investment WHERE customer_id = ? ORDER BY sequence", customer.id),
            jdbc.queryForObject(
                "SELECT count(*) FROM outbox_event WHERE customer_id = ?",
                Int::class.java,
                customer.id,
            ),
            jdbc.queryForObject(
                "SELECT count(*) FROM idempotency_key WHERE customer_id = ?",
                Int::class.java,
                customer.id,
            ),
        )

    private data class Valuation(
        val variationPercent: String?,
        val currentGrossValue: String?,
    )

    private companion object {
        val DOWN_MODES = SourceMode.entries - SourceMode.AVAILABLE

        /** Valores que seriam aceitos com a fonte no ar: saldo de 1.000,00 e posição de 960,00. */
        val AMOUNTS = listOf("0.01", "100.00", "500.00", "900.00")

        /** A data da fonte é a mesma em todas as respostas do simulador; só os preços e `stale` interessam. */
        const val QUOTED_AT = "-"

        val LAST_KNOWN =
            QuoteResponse(buyPrice = "480000.00", sellPrice = "500000.00", quotedAt = QUOTED_AT, stale = true)
    }
}
