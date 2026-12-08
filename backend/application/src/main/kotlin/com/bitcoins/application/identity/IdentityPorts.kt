package com.bitcoins.application.identity

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import java.time.Instant

/** Persistência de clientes. */
interface CustomerRepository {
    /**
     * Insere o cliente na transação corrente. A unicidade do email é garantida pelo banco e a
     * violação, inclusive em cadastros simultâneos, volta como [AddCustomerFailure.EmailAlreadyRegistered].
     */
    fun add(customer: Customer): Outcome<Unit, AddCustomerFailure>

    /**
     * Busca pelo email normalizado. É a única leitura sem `customerId`, porque o login acontece
     * antes de o cliente ser conhecido.
     */
    fun findByEmail(email: EmailAddress): Outcome<Customer?, DependencyUnavailable>

    /** Busca o cliente autenticado (nome e email do destinatário das notificações). */
    fun findById(id: CustomerId): Outcome<Customer?, DependencyUnavailable>
}

sealed interface AddCustomerFailure {
    data object EmailAlreadyRegistered : AddCustomerFailure

    data object Unavailable : AddCustomerFailure
}

/** Hash irreversível de senha (FR-008; research.md R-05). */
interface PasswordHasher {
    fun hash(password: String): Outcome<PasswordHash, DependencyUnavailable>

    fun matches(
        password: String,
        hash: PasswordHash,
    ): Outcome<Boolean, DependencyUnavailable>

    /**
     * Hash fictício fixo, com o mesmo formato e custo dos reais. É verificado quando o email não
     * existe, para que o tempo de resposta não revele se ele está cadastrado (FR-005).
     */
    val timingDecoy: PasswordHash
}

/** Emissão do token de acesso (research.md R-06). */
interface AccessTokenIssuer {
    /** Token com `sub` = [customerId], `iat` = [issuedAt] e `exp` = [expiresAt], e nada mais. */
    fun issue(
        customerId: CustomerId,
        issuedAt: Instant,
        expiresAt: Instant,
    ): Outcome<String, DependencyUnavailable>
}

/**
 * Contagem de falhas de login e bloqueio temporário, compartilhados por todas as réplicas
 * (FR-005). A política (quantas falhas, por quanto tempo) é decidida pelo caso de uso.
 */
interface LoginAttemptTracker {
    /** Tempo restante do bloqueio do email, ou `null` se não estiver bloqueado. */
    fun remainingBlock(email: EmailAddress): Outcome<Duration?, DependencyUnavailable>

    /**
     * Registra uma falha e devolve quantas houve nos últimos [window], contando esta. A janela é
     * deslizante: cada falha deixa de contar [window] depois de ocorrer, sem que a contagem inteira
     * recomece de uma vez.
     */
    fun recordFailure(
        email: EmailAddress,
        window: Duration,
    ): Outcome<Int, DependencyUnavailable>

    /** Bloqueia o email por [duration] e zera a contagem. */
    fun block(
        email: EmailAddress,
        duration: Duration,
    ): Outcome<Unit, DependencyUnavailable>

    /** Zera a contagem (login bem-sucedido). */
    fun clearFailures(email: EmailAddress): Outcome<Unit, DependencyUnavailable>
}
