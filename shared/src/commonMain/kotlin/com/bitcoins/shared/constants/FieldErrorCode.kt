package com.bitcoins.shared.constants

import kotlinx.serialization.Serializable

/** Códigos por campo de `VALIDATION_FAILED`, com a mensagem pt-BR de contracts/errors.md. */
@Serializable
enum class FieldErrorCode(
    val message: String,
) {
    REQUIRED("Campo obrigatório."),
    TOO_LONG("Tamanho máximo excedido."),
    INVALID_EMAIL("Email em formato inválido."),
    PASSWORD_TOO_SHORT("A senha deve ter no mínimo 8 caracteres."),
    INVALID_AMOUNT_FORMAT("Valor em formato inválido. Use ponto como separador decimal."),
    AMOUNT_NOT_POSITIVE("O valor deve ser maior que zero."),
    AMOUNT_TOO_MANY_DECIMALS("O valor deve ter no máximo 2 casas decimais."),
    AMOUNT_ABOVE_LIMIT("O valor máximo por operação é R$ 10.000.000,00."),
    INVALID_DATE("Data em formato inválido. Use AAAA-MM-DD."),
    INVALID_PAGE("A página deve ser um número maior ou igual a zero."),
    INVALID_PAGE_SIZE("O tamanho da página deve estar entre 1 e 100."),
    INVALID_IDEMPOTENCY_KEY("Chave de operação inválida. Use um UUID."),
}
