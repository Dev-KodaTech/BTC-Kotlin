package com.bitcoins.domain.account

import com.bitcoins.domain.shared.MonetaryValueError
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.flatMap
import com.bitcoins.domain.shared.mapError
import java.math.BigDecimal

/**
 * Valor em reais de um depósito, compra ou venda: maior que zero e no máximo
 * R$ 10.000.000,00 (data-model.md seção 1; FR-011, FR-020, FR-030).
 *
 * O mesmo teto existe como validação de formato em `/shared`, que o domínio não conhece; um teste
 * na `api` garante que as duas constantes são iguais (data-model.md seção 6).
 */
@JvmInline
value class OperationAmount private constructor(
    val money: Money,
) {
    override fun toString(): String = money.toString()

    companion object {
        /** Teto por operação. */
        val MAX: BigDecimal = BigDecimal("10000000.00")

        fun of(value: BigDecimal): Outcome<OperationAmount, OperationAmountError> =
            Money
                .of(value)
                .mapError { it.toOperationAmountError() }
                .flatMap { money ->
                    when {
                        money.amount.signum() == 0 -> Outcome.Failure(OperationAmountError.NotPositive)
                        money.amount > MAX -> Outcome.Failure(OperationAmountError.AboveLimit)
                        else -> Outcome.Success(OperationAmount(money))
                    }
                }

        private fun MonetaryValueError.toOperationAmountError(): OperationAmountError =
            when (this) {
                MonetaryValueError.Negative, MonetaryValueError.NotPositive -> OperationAmountError.NotPositive
                MonetaryValueError.TooManyDecimals -> OperationAmountError.TooManyDecimals
            }
    }
}

/** Violação do invariante de [OperationAmount]. */
sealed interface OperationAmountError {
    data object NotPositive : OperationAmountError

    data object TooManyDecimals : OperationAmountError

    data object AboveLimit : OperationAmountError
}
