package com.bitcoins.domain.identity

/** Violações dos invariantes de identidade (data-model.md seção 2.1). */
sealed interface IdentityError {
    data object InvalidName : IdentityError

    data object InvalidEmail : IdentityError
}
