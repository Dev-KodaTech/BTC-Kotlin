package com.bitcoins.shared.validation

import com.bitcoins.shared.constants.FieldErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmountValidationTest {
    @Test
    fun acceptsValidAmounts() {
        listOf("500", "500.5", "500.50", "0.01", "10000000", "10000000.00", "007.10").forEach {
            assertNull(AmountValidation.validate(it), "esperava válido: $it")
        }
    }

    @Test
    fun missingOrBlankIsRequired() {
        listOf(null, "", "   ").forEach {
            assertEquals(FieldErrorCode.REQUIRED, AmountValidation.validate(it))
        }
    }

    @Test
    fun nonDecimalWithDotIsInvalidFormat() {
        listOf("abc", "10,50", "1.000,00", "1e3", ".5", "5.", " 10", "+10", "--1", "1.2.3").forEach {
            assertEquals(FieldErrorCode.INVALID_AMOUNT_FORMAT, AmountValidation.validate(it), "valor: $it")
        }
    }

    @Test
    fun zeroOrNegativeIsNotPositive() {
        listOf("0", "0.00", "-1", "-0", "-0.001").forEach {
            assertEquals(FieldErrorCode.AMOUNT_NOT_POSITIVE, AmountValidation.validate(it), "valor: $it")
        }
    }

    @Test
    fun moreThanTwoDecimalsIsTooManyDecimals() {
        listOf("10.001", "0.005", "10.000").forEach {
            assertEquals(FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS, AmountValidation.validate(it), "valor: $it")
        }
    }

    @Test
    fun aboveTheOperationLimitIsAboveLimit() {
        listOf("10000000.01", "10000001", "99999999999999999999", "010000000.10").forEach {
            assertEquals(FieldErrorCode.AMOUNT_ABOVE_LIMIT, AmountValidation.validate(it), "valor: $it")
        }
    }

    @Test
    fun firstFailingRuleWinsInPrecedenceOrder() {
        // Negativo e com 3 casas: AMOUNT_NOT_POSITIVE vem antes de AMOUNT_TOO_MANY_DECIMALS (R-09).
        assertEquals(FieldErrorCode.AMOUNT_NOT_POSITIVE, AmountValidation.validate("-10.001"))
        // Acima do teto e com 3 casas: AMOUNT_TOO_MANY_DECIMALS vem antes de AMOUNT_ABOVE_LIMIT.
        assertEquals(FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS, AmountValidation.validate("20000000.001"))
    }
}
