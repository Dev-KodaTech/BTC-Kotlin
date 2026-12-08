package com.bitcoins.shared.constants

import kotlinx.serialization.Serializable

/**
 * Códigos de erro estáveis da API, com a mensagem pt-BR de contracts/errors.md. O status HTTP de
 * cada código é decidido apenas pelo `ErrorResponseMapper` do backend.
 */
@Serializable
enum class ErrorCode(
    val message: String,
) {
    VALIDATION_FAILED("Há campos inválidos na requisição."),
    MALFORMED_REQUEST("Não foi possível ler a requisição."),
    INVALID_PERIOD("A data inicial não pode ser posterior à data final."),
    UNAUTHENTICATED("Sessão ausente, inválida ou expirada. Faça login novamente."),
    INVALID_CREDENTIALS("Email ou senha inválidos."),
    LOGIN_TEMPORARILY_BLOCKED(
        "Acesso temporariamente bloqueado por excesso de tentativas. Tente novamente em alguns minutos.",
    ),
    EMAIL_ALREADY_REGISTERED("Este email já está em uso."),
    INSUFFICIENT_BALANCE("Saldo insuficiente para esta compra."),
    AMOUNT_BELOW_MINIMUM_FRACTION("O valor é insuficiente para negociar a menor fração de bitcoin."),
    AMOUNT_EXCEEDS_POSITION("O valor pedido é superior ao valor atual da sua posição."),
    OPERATION_IN_PROGRESS("Outra operação da sua conta está em andamento. Tente novamente."),
    IDEMPOTENCY_KEY_REUSED("Esta chave de operação já foi usada em outra operação."),
    QUOTE_UNAVAILABLE("Cotação indisponível no momento."),
    SERVICE_UNAVAILABLE("Serviço temporariamente indisponível. Tente novamente."),
    NOT_FOUND("Recurso não encontrado."),
    METHOD_NOT_ALLOWED("Método não permitido para este recurso."),
    UNSUPPORTED_MEDIA_TYPE("Formato de conteúdo não suportado."),
    INTERNAL_ERROR("Erro inesperado. Informe o código da requisição ao suporte."),
}
