package com.bitcoins.application.account

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.map
import com.bitcoins.domain.shared.mapError

sealed interface GetBalanceError {
    data object ServiceUnavailable : GetBalanceError
}

/** Saldo disponível do cliente autenticado (FR-015). Leitura sem trava. */
class GetBalance(
    private val accounts: AccountRepository,
) {
    operator fun invoke(customerId: CustomerId): Outcome<Money, GetBalanceError> =
        accounts
            .find(customerId)
            .mapError { GetBalanceError.ServiceUnavailable }
            .map { it.balance }
}
