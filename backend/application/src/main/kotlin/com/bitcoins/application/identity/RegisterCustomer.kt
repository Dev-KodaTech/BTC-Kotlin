package com.bitcoins.application.identity

import com.bitcoins.application.account.AccountRepository
import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.TransactionRunner
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.identity.IdentityError
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.flatMap
import com.bitcoins.domain.shared.map
import com.bitcoins.domain.shared.mapError

data class RegisterCustomerCommand(
    val name: String,
    val email: String,
    val password: String,
) {
    override fun toString(): String = "RegisterCustomerCommand(name=$name, email=$email, password=***)"
}

sealed interface RegisterCustomerError {
    data object NameRequired : RegisterCustomerError

    data object NameTooLong : RegisterCustomerError

    data object InvalidEmail : RegisterCustomerError

    data object EmailAlreadyRegistered : RegisterCustomerError

    data object ServiceUnavailable : RegisterCustomerError
}

/**
 * Cadastro (FR-001 a FR-003, FR-008): cria o cliente e a conta com saldo zero na mesma transação.
 * O hash da senha é calculado depois de validados o email e o nome e antes da transação, para não
 * prender a conexão durante o cálculo.
 */
class RegisterCustomer(
    private val customers: CustomerRepository,
    private val accounts: AccountRepository,
    private val passwordHasher: PasswordHasher,
    private val transactions: TransactionRunner,
    private val clock: Clock,
    private val newCustomerId: () -> CustomerId = CustomerId::random,
) {
    operator fun invoke(command: RegisterCustomerCommand): Outcome<Customer, RegisterCustomerError> =
        EmailAddress
            .of(command.email)
            .mapError<_, _, RegisterCustomerError> { RegisterCustomerError.InvalidEmail }
            .flatMap { email ->
                // Nome e email recusados antes do hash: a causa chega ao cliente mesmo com o hasher indisponível.
                Customer.validName(command.name).mapError { it.toRegisterError() }.map { email }
            }.flatMap { email ->
                passwordHasher
                    .hash(command.password)
                    .mapError { RegisterCustomerError.ServiceUnavailable }
                    .flatMap { hash ->
                        Customer
                            .register(newCustomerId(), command.name, email, hash, clock.now())
                            .mapError { it.toRegisterError() }
                    }
            }.flatMap { customer -> save(customer) }

    private fun save(customer: Customer): Outcome<Customer, RegisterCustomerError> =
        transactions.inTransaction(RegisterCustomerError.ServiceUnavailable) {
            customers
                .add(customer)
                .mapError { it.toRegisterError() }
                .flatMap { accounts.open(customer.id).mapError { RegisterCustomerError.ServiceUnavailable } }
                .map { customer }
        }

    private fun IdentityError.toRegisterError(): RegisterCustomerError =
        when (this) {
            IdentityError.NameRequired -> RegisterCustomerError.NameRequired
            IdentityError.NameTooLong -> RegisterCustomerError.NameTooLong
            IdentityError.InvalidEmail -> RegisterCustomerError.InvalidEmail
        }

    private fun AddCustomerFailure.toRegisterError(): RegisterCustomerError =
        when (this) {
            AddCustomerFailure.EmailAlreadyRegistered -> RegisterCustomerError.EmailAlreadyRegistered
            AddCustomerFailure.Unavailable -> RegisterCustomerError.ServiceUnavailable
        }
}
