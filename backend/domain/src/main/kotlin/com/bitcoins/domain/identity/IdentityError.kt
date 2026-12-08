package com.bitcoins.domain.identity

/** Violações dos invariantes de identidade (data-model.md seção 2.1). */
sealed interface IdentityError {
    /** Nome vazio ou só com espaços. */
    data object NameRequired : IdentityError

    /** Nome com mais de [Customer.NAME_MAX_LENGTH] caracteres. */
    data object NameTooLong : IdentityError

    data object InvalidEmail : IdentityError
}
