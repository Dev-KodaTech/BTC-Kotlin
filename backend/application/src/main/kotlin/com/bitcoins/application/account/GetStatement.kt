package com.bitcoins.application.account

import com.bitcoins.application.shared.Clock
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.StatementPeriod
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.PlatformTimeZone
import com.bitcoins.domain.shared.flatMap
import com.bitcoins.domain.shared.map
import com.bitcoins.domain.shared.mapError
import java.time.LocalDate

/** Datas do extrato em dias civis de São Paulo; `null` é o lado ausente (spec.md, Edge Cases). */
data class StatementQuery(
    val customerId: CustomerId,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val page: Int = 0,
    val size: Int = GetStatement.DEFAULT_PAGE_SIZE,
)

/** Página do extrato; [totalPages] é `0` quando o período não tem lançamentos. */
data class Statement(
    val entries: List<LedgerEntry>,
    val page: Int,
    val size: Int,
    val totalItems: Long,
) {
    val totalPages: Int get() = ((totalItems + size - 1) / size).toInt()
}

sealed interface GetStatementError {
    /** A data inicial é posterior à final (FR-039). */
    data object InvalidPeriod : GetStatementError

    /** Página negativa; a borda já recusa esses valores pelo formato. */
    data object InvalidPage : GetStatementError

    /** Tamanho fora de 1 a [GetStatement.MAX_PAGE_SIZE]; a borda já recusa esses valores. */
    data object InvalidPageSize : GetStatementError

    data object ServiceUnavailable : GetStatementError
}

/**
 * Extrato do cliente autenticado (FR-038 a FR-040): lançamentos do período, do mais recente para o
 * mais antigo, paginados. Sem datas, cobre os últimos 90 dias do calendário de São Paulo, cujo "hoje"
 * vem do [clock] (FR-048). Leitura sem trava e sem transação de escrita.
 */
class GetStatement(
    private val ledger: FinancialLedger,
    private val clock: Clock,
) {
    operator fun invoke(query: StatementQuery): Outcome<Statement, GetStatementError> =
        pageRequestOf(query).flatMap { request ->
            val today = LocalDate.ofInstant(clock.now(), PlatformTimeZone.ZONE)
            StatementPeriod
                .of(query.from, query.to, today)
                .mapError<_, _, GetStatementError> { GetStatementError.InvalidPeriod }
                .flatMap { period ->
                    ledger
                        .findPage(query.customerId, period, request)
                        .mapError { GetStatementError.ServiceUnavailable }
                }.map { Statement(it.entries, request.page, request.size, it.totalItems) }
        }

    private fun pageRequestOf(query: StatementQuery): Outcome<StatementPageRequest, GetStatementError> =
        when {
            query.page < 0 -> Outcome.Failure(GetStatementError.InvalidPage)
            query.size !in 1..MAX_PAGE_SIZE -> Outcome.Failure(GetStatementError.InvalidPageSize)
            else -> Outcome.Success(StatementPageRequest(query.page, query.size))
        }

    companion object {
        /**
         * Tamanho padrão e máximo (research.md D-12). Os mesmos valores existem em
         * `/shared/validation`, que o backend de aplicação não conhece; um teste na `api` os compara.
         */
        const val DEFAULT_PAGE_SIZE = 20
        const val MAX_PAGE_SIZE = 100
    }
}
