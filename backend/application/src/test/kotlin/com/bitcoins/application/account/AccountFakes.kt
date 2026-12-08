package com.bitcoins.application.account

import com.bitcoins.application.notification.EventPublisher
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.shared.FakeTransactionRunner
import com.bitcoins.domain.account.Account
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.StatementPeriod
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import java.time.Instant

/**
 * Contas em memória. [lockTimeout] simula outra operação do mesmo cliente segurando a conta por
 * mais tempo que a espera máxima; [lockedInTransaction] registra se a trava foi pedida dentro da
 * transação.
 */
class InMemoryAccountRepository(
    private val transactions: FakeTransactionRunner? = null,
) : AccountRepository {
    val accounts = mutableMapOf<CustomerId, Account>()
    val opened = mutableListOf<CustomerId>()
    val lockedInTransaction = mutableListOf<Boolean>()
    var unavailable = false
    var lockTimeout = false

    /** Executado ao pedir a trava: simula a espera por outra operação que segurava a conta. */
    var onLock: () -> Unit = {}

    override fun open(customerId: CustomerId): Outcome<Unit, DependencyUnavailable> =
        available {
            opened += customerId
            accounts[customerId] = Account(customerId, Money.ZERO)
        }

    override fun find(customerId: CustomerId): Outcome<Account, DependencyUnavailable> =
        if (unavailable) Outcome.Failure(DependencyUnavailable) else Outcome.Success(accounts.getValue(customerId))

    override fun findForUpdate(customerId: CustomerId): Outcome<Account, LockAccountFailure> {
        lockedInTransaction += transactions?.active == true
        onLock()
        return when {
            unavailable -> Outcome.Failure(LockAccountFailure.Unavailable)
            lockTimeout -> Outcome.Failure(LockAccountFailure.LockTimeout)
            else -> Outcome.Success(accounts.getValue(customerId))
        }
    }

    override fun save(account: Account): Outcome<Unit, DependencyUnavailable> =
        available { accounts[account.customerId] = account }

    private fun available(block: () -> Unit): Outcome<Unit, DependencyUnavailable> =
        if (unavailable) Outcome.Failure(DependencyUnavailable) else Outcome.Success(block())
}

/** Uma leitura paginada do extrato, como o caso de uso a pediu. */
data class LedgerPageRead(
    val customerId: CustomerId,
    val period: StatementPeriod,
    val request: StatementPageRequest,
)

/**
 * Extrato em memória; registra se cada inserção ocorreu dentro da transação. A leitura paginada
 * segue a ordem do adaptador real: `occurredAt DESC` e, no empate, a inserção mais recente primeiro.
 */
class InMemoryFinancialLedger(
    private val transactions: FakeTransactionRunner,
) : FinancialLedger {
    val entries = mutableListOf<LedgerEntry>()
    val appendedInTransaction = mutableListOf<Boolean>()
    val pageReads = mutableListOf<LedgerPageRead>()
    var unavailable = false

    override fun append(entry: LedgerEntry): Outcome<Unit, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        entries += entry
        appendedInTransaction += transactions.active
        return Outcome.Success(Unit)
    }

    override fun findPage(
        customerId: CustomerId,
        period: StatementPeriod,
        request: StatementPageRequest,
    ): Outcome<LedgerPage, DependencyUnavailable> {
        pageReads += LedgerPageRead(customerId, period, request)
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        val matching =
            entries
                .withIndex()
                .filter { (_, entry) -> entry.customerId == customerId && entry.occurredAt.isIn(period) }
                .sortedWith(
                    compareByDescending<IndexedValue<LedgerEntry>> { it.value.occurredAt }
                        .thenByDescending { it.index },
                ).map { it.value }
        val offset = request.page.toLong() * request.size
        val items = if (offset >= matching.size) emptyList() else matching.drop(offset.toInt()).take(request.size)
        return Outcome.Success(LedgerPage(items, matching.size.toLong()))
    }
}

/** Outbox em memória; registra se cada evento foi gravado dentro da transação. */
class InMemoryEventPublisher(
    private val transactions: FakeTransactionRunner,
) : EventPublisher {
    val events = mutableListOf<NotificationEvent>()
    val publishedInTransaction = mutableListOf<Boolean>()
    var unavailable = false

    override fun publish(event: NotificationEvent): Outcome<Unit, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        events += event
        publishedInTransaction += transactions.active
        return Outcome.Success(Unit)
    }
}

/** O instante está em `[start, end)` do [period], como na consulta do adaptador. */
private fun Instant.isIn(period: StatementPeriod): Boolean =
    (period.start?.let { this >= it } ?: true) && this < period.end
