package com.bitcoins.api.validation

import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.account.OperationAmountError
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.validation.AmountValidation
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * O teto por operação existe na borda (`/shared`, retorno imediato) e no domínio (`OperationAmount`,
 * que não depende de `/shared`). As duas constantes devem ser iguais (data-model.md seção 6).
 */
class OperationCeilingConsistencyTest {
    @Test
    fun `o teto de shared e o mesmo de OperationAmount`() {
        assertEquals(0, BigDecimal(AmountValidation.MAX_AMOUNT).compareTo(OperationAmount.MAX))
    }

    @Test
    fun `o valor no teto passa nas duas regras e um centavo acima falha nas duas`() {
        val ceiling = AmountValidation.MAX_AMOUNT
        val above = BigDecimal(ceiling).add(BigDecimal("0.01")).toPlainString()

        assertEquals(null, AmountValidation.validate(ceiling))
        assertIs<Outcome.Success<OperationAmount>>(OperationAmount.of(BigDecimal(ceiling)))
        assertEquals(FieldErrorCode.AMOUNT_ABOVE_LIMIT, AmountValidation.validate(above))
        assertEquals(Outcome.Failure(OperationAmountError.AboveLimit), OperationAmount.of(BigDecimal(above)))
    }
}
