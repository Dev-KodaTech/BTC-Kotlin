package com.bitcoins.domain.identity

/**
 * Hash irreversível da senha (FR-008; research.md R-05). Opaco: o domínio não interpreta o
 * conteúdo, e ele nunca aparece em log, evento ou resposta.
 */
class PasswordHash(
    val value: String,
) {
    override fun equals(other: Any?): Boolean = other is PasswordHash && other.value == value

    override fun hashCode(): Int = value.hashCode()

    override fun toString(): String = "PasswordHash(***)"
}
