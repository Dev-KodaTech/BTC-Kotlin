package com.bitcoins.domain.account

import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountTest {
    private val customerId = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))

    // OperationAmount (data-model.md seção 1)

    @Test
    fun `valor de operacao aceita de um centavo ate o teto`() {
        listOf("0.01", "500", "500.5", "10000000.00").forEach { raw ->
            val amount = assertSuccess(OperationAmount.of(BigDecimal(raw)))
            assertEquals(money(raw), amount.money, "valor: $raw")
        }
    }

    @Test
    fun `valor de operacao recusa zero, negativo, mais de 2 casas e acima do teto`() {
        val cases =
            mapOf(
                "0" to OperationAmountError.NotPositive,
                "0.00" to OperationAmountError.NotPositive,
                "-1" to OperationAmountError.NotPositive,
                "10.001" to OperationAmountError.TooManyDecimals,
                "10000000.01" to OperationAmountError.AboveLimit,
            )
        cases.forEach { (raw, expected) ->
            assertEquals(Outcome.Failure(expected), OperationAmount.of(BigDecimal(raw)), "valor: $raw")
        }
    }

    @Test
    fun `o teto por operacao e 10 milhoes de reais`() {
        assertEquals(0, BigDecimal("10000000.00").compareTo(OperationAmount.MAX))
    }

    // Account (data-model.md seção 2.2)

    @Test
    fun `deposito soma o valor ao saldo`() {
        val account = Account(customerId, money("100.50"))

        val after = account.deposit(amount("1000.00"))

        assertEquals(Account(customerId, money("1100.50")), after)
    }

    @Test
    fun `credito soma o valor ao saldo`() {
        assertEquals(money("10.01"), Account(customerId, money("10.00")).credit(money("0.01")).balance)
    }

    @Test
    fun `debito subtrai do saldo, inclusive ate zero`() {
        val account = Account(customerId, money("100.00"))

        assertEquals(Outcome.Success(Account(customerId, money("40.00"))), account.debit(money("60.00")))
        assertEquals(Outcome.Success(Account(customerId, Money.ZERO)), account.debit(money("100.00")))
    }

    @Test
    fun `debito maior que o saldo falha com InsufficientBalance e o saldo nao fica negativo`() {
        val account = Account(customerId, money("100.00"))

        assertEquals(Outcome.Failure(InsufficientBalance), account.debit(money("100.01")))
    }

    @Test
    fun `conta nova comeca com saldo zero`() {
        assertEquals(Account(customerId, Money.ZERO), Account.open(customerId))
    }

    // LedgerEntry (data-model.md seção 2.5)

    private val entryId = UUID.fromString("0f2f6d3c-5b1e-4f7a-9c11-2b3c4d5e6f70")
    private val operation =
        OperationStamp(
            customerId = customerId,
            operationId = OperationId(UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b")),
            occurredAt = Instant.parse("2026-12-07T17:30:00Z"),
        )
    private val investmentId = InvestmentId(UUID.fromString("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d"))
    private val sourceId = InvestmentId(UUID.fromString("b1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d"))

    @Test
    fun `lancamento de deposito tem so o valor depositado`() {
        val entry = LedgerEntry.deposit(entryId, operation, amount("1000.00"))

        assertEquals(LedgerEntryType.DEPOSIT, entry.type)
        assertEquals(entryId, entry.id)
        assertEquals(customerId, entry.customerId)
        assertEquals(operation.operationId, entry.operationId)
        assertEquals(operation.occurredAt, entry.occurredAt)
        assertEquals(money("1000.00"), entry.brlAmount)
        assertNull(entry.btcQuantity)
        assertNull(entry.price)
        assertNull(entry.investmentId)
        assertNull(entry.sourceInvestmentId)
    }

    @Test
    fun `lancamentos de compra e resgate tem quantidade, preco e investimento, sem origem`() {
        val purchase =
            LedgerEntry.purchase(entryId, operation, money("100.00"), movement(btc("0.001"), price("100000")))
        val redemption =
            LedgerEntry.redemption(entryId, operation, money("90.00"), movement(btc("0.001"), price("90000")))

        val expectedTypes = listOf(purchase to LedgerEntryType.PURCHASE, redemption to LedgerEntryType.REDEMPTION)
        expectedTypes.forEach { (entry, type) ->
            assertEquals(type, entry.type)
            assertEquals(btc("0.001"), entry.btcQuantity)
            assertEquals(investmentId, entry.investmentId)
            assertNull(entry.sourceInvestmentId)
        }
        assertEquals(price("100000"), purchase.price)
        assertEquals(price("90000"), redemption.price)
    }

    @Test
    fun `lancamento de reinvestimento aponta o investimento de origem`() {
        val entry =
            LedgerEntry.reinvestment(
                entryId,
                operation,
                money("50.00"),
                movement(btc("0.0005"), price("100000")),
                sourceId,
            )

        assertEquals(LedgerEntryType.REINVESTMENT, entry.type)
        assertEquals(btc("0.0005"), entry.btcQuantity)
        assertEquals(investmentId, entry.investmentId)
        assertEquals(sourceId, entry.sourceInvestmentId)
    }

    private fun movement(
        quantity: BitcoinAmount,
        price: BitcoinPrice,
    ): BitcoinMovement = BitcoinMovement(quantity, price, investmentId)

    private fun amount(raw: String): OperationAmount = assertSuccess(OperationAmount.of(BigDecimal(raw)))

    private fun money(raw: String): Money = assertSuccess(Money.of(BigDecimal(raw)))

    private fun btc(raw: String): BitcoinAmount = assertSuccess(BitcoinAmount.of(BigDecimal(raw)))

    private fun price(raw: String): BitcoinPrice = assertSuccess(BitcoinPrice.of(BigDecimal(raw)))

    private fun <T> assertSuccess(outcome: Outcome<T, *>): T = (outcome as Outcome.Success).value
}
