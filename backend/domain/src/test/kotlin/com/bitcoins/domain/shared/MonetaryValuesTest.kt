package com.bitcoins.domain.shared

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class MonetaryValuesTest {
    @Test
    fun `Money normaliza a escala para 2 casas`() {
        assertEquals("10.50", money("10.5").toPlainString())
        assertEquals("7.00", money("7").toPlainString())
    }

    @Test
    fun `Money recusa valor negativo e mais de 2 casas`() {
        assertEquals(Outcome.Failure(MonetaryValueError.Negative), Money.of(BigDecimal("-0.01")))
        assertEquals(Outcome.Failure(MonetaryValueError.TooManyDecimals), Money.of(BigDecimal("1.001")))
    }

    @Test
    fun `Money aceita zero`() {
        assertEquals(Money.ZERO, money("0"))
    }

    @Test
    fun `Money soma e subtrai sem ficar negativo`() {
        assertEquals(money("15.75"), money("10.50") + money("5.25"))
        assertEquals(Outcome.Success(money("5.25")), money("10.50") - money("5.25"))
        assertEquals(Outcome.Failure(MonetaryValueError.Negative), money("5.00") - money("5.01"))
    }

    @Test
    fun `BitcoinAmount normaliza a escala para 8 casas e recusa negativo e mais de 8 casas`() {
        assertEquals("0.00100000", btc("0.001").toPlainString())
        assertEquals(Outcome.Failure(MonetaryValueError.Negative), BitcoinAmount.of(BigDecimal("-0.00000001")))
        assertEquals(
            Outcome.Failure(MonetaryValueError.TooManyDecimals),
            BitcoinAmount.of(BigDecimal("0.000000001")),
        )
    }

    @Test
    fun `BitcoinAmount soma e subtrai sem ficar negativo`() {
        assertEquals(btc("0.00300000"), btc("0.001") + btc("0.002"))
        assertEquals(Outcome.Success(btc("0.001")), btc("0.003") - btc("0.002"))
        assertIs<Outcome.Failure<MonetaryValueError>>(btc("0.001") - btc("0.002"))
    }

    @Test
    fun `BitcoinPrice exige valor positivo com ate 2 casas`() {
        assertEquals("350000.00", price("350000").toPlainString())
        assertEquals(Outcome.Failure(MonetaryValueError.NotPositive), BitcoinPrice.of(BigDecimal.ZERO))
        assertEquals(Outcome.Failure(MonetaryValueError.NotPositive), BitcoinPrice.of(BigDecimal("-1")))
        assertEquals(Outcome.Failure(MonetaryValueError.TooManyDecimals), BitcoinPrice.of(BigDecimal("1.005")))
    }

    @Test
    fun `quantidade vezes preco arredonda para baixo na 2a casa`() {
        // 0.00123456 × 350000.99 = 432.0972221... → 432.09
        assertEquals(money("432.09"), btc("0.00123456") * price("350000.99"))
        // 0.00000001 × 99.99 = 0.0000009999 → 0.00
        assertEquals(Money.ZERO, btc("0.00000001") * price("99.99"))
    }

    @Test
    fun `valor dividido pelo preco arredonda para baixo na 8a casa`() {
        // 500.00 / 350000.00 = 0.001428571428... → 0.00142857
        assertEquals(btc("0.00142857"), money("500.00") / price("350000.00"))
        // 0.01 / 3 = 0.003333333... → 0.00333333
        assertEquals(btc("0.00333333"), money("0.01") / price("3.00"))
        // 0.01 / 10000000.00 = 0.000000001 → 0.00000000
        assertEquals(BitcoinAmount.ZERO, money("0.01") / price("10000000.00"))
    }

    @Test
    fun `comparacao segue o valor numerico`() {
        assertEquals(true, money("10.00") > money("9.99"))
        assertEquals(true, btc("0.00000002") > btc("0.00000001"))
    }

    private fun money(value: String): Money = (Money.of(BigDecimal(value)) as Outcome.Success).value

    private fun btc(value: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(value)) as Outcome.Success).value

    private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value
}
