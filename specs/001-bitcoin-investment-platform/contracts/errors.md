# Contrato de erros da API

**Feature**: `001-bitcoin-investment-platform` | Complementa [openapi.yaml](./openapi.yaml)

Esta tabela é a fonte do **único mapeador de erros** do módulo `backend/api`
(`ErrorResponseMapper`) e das constantes `ErrorCode` e `FieldErrorCode` de `/shared/constants`.
Cada erro de aplicação (tipo selado retornado pelos casos de uso) tem exatamente uma linha.
Um erro nunca é devolvido com status de sucesso (Constitution, Semântica HTTP).

## Corpo de erro

```json
{
  "code": "INSUFFICIENT_BALANCE",
  "message": "Saldo insuficiente para esta compra.",
  "fields": [],
  "requestId": "5f1c0e9a7b2d4c3e"
}
```

## Códigos de erro e status HTTP

| `code` | HTTP | Mensagem (pt-BR) | Origem | Requisito |
|---|---|---|---|---|
| `VALIDATION_FAILED` | 400 | Há campos inválidos na requisição. | Jakarta Validation na `api` (formato) | FR-003, FR-012, FR-051 |
| `MALFORMED_REQUEST` | 400 | Não foi possível ler a requisição. | corpo JSON ilegível ou tipo incorreto | FR-051 |
| `INVALID_PERIOD` | 400 | A data inicial não pode ser posterior à data final. | domínio (`InvalidPeriod`) | FR-039 |
| `UNAUTHENTICATED` | 401 | Sessão ausente, inválida ou expirada. Faça login novamente. | filtro de segurança | FR-006 |
| `INVALID_CREDENTIALS` | 401 | Email ou senha inválidos. | caso de uso de login | FR-005 |
| `LOGIN_TEMPORARILY_BLOCKED` | 429 | Acesso temporariamente bloqueado por excesso de tentativas. Tente novamente em alguns minutos. | caso de uso de login | FR-005 |
| `EMAIL_ALREADY_REGISTERED` | 409 | Este email já está em uso. | restrição de unicidade convertida no adaptador | FR-002 |
| `INSUFFICIENT_BALANCE` | 422 | Saldo insuficiente para esta compra. | domínio (`Account.debit`) | FR-022 |
| `AMOUNT_BELOW_MINIMUM_FRACTION` | 422 | O valor é insuficiente para negociar a menor fração de bitcoin. | domínio | FR-023, Edge Cases |
| `AMOUNT_EXCEEDS_POSITION` | 422 | O valor pedido é superior ao valor atual da sua posição. | domínio (`InvestmentPosition`) | FR-032 |
| `OPERATION_IN_PROGRESS` | 409 | Outra operação da sua conta está em andamento. Tente novamente. | tempo de espera do lock da conta esgotado; ou pedido original com a mesma `Idempotency-Key` ainda em andamento | FR-052, FR-055 |
| `IDEMPOTENCY_KEY_REUSED` | 422 | Esta chave de operação já foi usada em outra operação. | caso de uso (chave já gravada com outra rota ou outro valor) | FR-055 |
| `QUOTE_UNAVAILABLE` | 503 | Cotação indisponível no momento. | adaptador da fonte de cotação; em compra e venda, também cotação recebida há mais de 5 s na efetivação | FR-018, FR-019, FR-021, FR-031 |
| `SERVICE_UNAVAILABLE` | 503 | Serviço temporariamente indisponível. Tente novamente. | falha de banco ou Redis convertida no adaptador | Constitution III |
| `NOT_FOUND` | 404 | Recurso não encontrado. | rota inexistente | — |
| `METHOD_NOT_ALLOWED` | 405 | Método não permitido para este recurso. | verbo incorreto | — |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | Formato de conteúdo não suportado. | `Content-Type` diferente de JSON | — |
| `INTERNAL_ERROR` | 500 | Erro inesperado. Informe o código da requisição ao suporte. | falha não prevista | — |

Observações:

- `LOGIN_TEMPORARILY_BLOCKED` inclui o cabeçalho `Retry-After` em segundos.
- `METHOD_NOT_ALLOWED` inclui o cabeçalho `Allow` com os métodos aceitos pelo recurso.
- Cabeçalho `Accept` que exclui JSON responde `406` com o código `UNSUPPORTED_MEDIA_TYPE` e a mesma
  mensagem, sempre em JSON: é erro do cliente, nunca `INTERNAL_ERROR`.
- Erros que passam pelo dispatch de erro do servlet, fora do Spring MVC (por exemplo, a URL recusada
  pelo firewall do Spring Security), também trazem este corpo: `401` → `UNAUTHENTICATED`, `404` →
  `NOT_FOUND`, `405` → `METHOD_NOT_ALLOWED`, `415` → `UNSUPPORTED_MEDIA_TYPE`, `503` →
  `SERVICE_UNAVAILABLE`, qualquer outro `4xx` → `400 MALFORMED_REQUEST` e o restante →
  `500 INTERNAL_ERROR`.
- `UNAUTHENTICATED` inclui `WWW-Authenticate: Bearer`.
- `INVALID_CREDENTIALS` tem a mesma resposta para senha errada e para email inexistente.
- `QUOTE_UNAVAILABLE` em `GET /quotes/current` só ocorre quando também não existe última cotação
  conhecida; havendo, a resposta é `200` com `stale: true`.
- Pedido repetido com a mesma `Idempotency-Key`, a mesma rota e o mesmo valor não é erro: responde
  `201` com o corpo original e o cabeçalho `Idempotent-Replayed: true` (FR-055).
- `INTERNAL_ERROR` e `SERVICE_UNAVAILABLE` nunca expõem detalhes técnicos; o detalhe vai para o
  log, correlacionado pelo `requestId`.

## Códigos por campo (`fields[].code`, apenas em `VALIDATION_FAILED`)

| `code` | Campos | Mensagem (pt-BR) |
|---|---|---|
| `REQUIRED` | qualquer | Campo obrigatório. |
| `TOO_LONG` | `name`, `email`, `password` | Tamanho máximo excedido. |
| `INVALID_EMAIL` | `email` | Email em formato inválido. |
| `PASSWORD_TOO_SHORT` | `password` | A senha deve ter no mínimo 8 caracteres. |
| `INVALID_AMOUNT_FORMAT` | `amount` | Valor em formato inválido. Use ponto como separador decimal. |
| `AMOUNT_NOT_POSITIVE` | `amount` | O valor deve ser maior que zero. |
| `AMOUNT_TOO_MANY_DECIMALS` | `amount` | O valor deve ter no máximo 2 casas decimais. |
| `AMOUNT_ABOVE_LIMIT` | `amount` | O valor máximo por operação é R$ 10.000.000,00. |
| `INVALID_DATE` | `from`, `to` | Data em formato inválido. Use AAAA-MM-DD. |
| `INVALID_PAGE` | `page` | A página deve ser um número maior ou igual a zero. |
| `INVALID_PAGE_SIZE` | `size` | O tamanho da página deve estar entre 1 e 100. |
| `INVALID_IDEMPOTENCY_KEY` | `Idempotency-Key` (cabeçalho) | Chave de operação inválida. Use um UUID. |

Cabeçalho `Idempotency-Key` ausente devolve `REQUIRED` no campo `Idempotency-Key`; presente mas
fora do formato UUID, `INVALID_IDEMPOTENCY_KEY`. O cabeçalho só é conferido depois que o corpo é
válido: com erros nos dois, a resposta traz apenas os do corpo.

Precedência em `amount`: cada campo devolve um único código, o primeiro que falhar nesta ordem:
`REQUIRED`, `INVALID_AMOUNT_FORMAT`, `AMOUNT_NOT_POSITIVE`, `AMOUNT_TOO_MANY_DECIMALS`,
`AMOUNT_ABOVE_LIMIT`. Assim `"-1"` devolve `AMOUNT_NOT_POSITIVE` e `"10.001"` devolve
`AMOUNT_TOO_MANY_DECIMALS`.

## Erros por operação

| Operação | Sucesso | Erros previsíveis |
|---|---|---|
| `POST /customers` | 201 | 400 `VALIDATION_FAILED`, 400 `MALFORMED_REQUEST`, 409 `EMAIL_ALREADY_REGISTERED` |
| `POST /auth/login` | 200 | 400 `VALIDATION_FAILED`, 401 `INVALID_CREDENTIALS`, 429 `LOGIN_TEMPORARILY_BLOCKED` |
| `GET /account/balance` | 200 | 401 `UNAUTHENTICATED` |
| `POST /account/deposits` | 201 | 400 `VALIDATION_FAILED`, 401, 409 `OPERATION_IN_PROGRESS`, 422 `IDEMPOTENCY_KEY_REUSED` |
| `GET /quotes/current` | 200 | 401, 503 `QUOTE_UNAVAILABLE` |
| `GET /quotes/history` | 200 | 401 |
| `POST /investments/purchases` | 201 | 400 `VALIDATION_FAILED`, 401, 409 `OPERATION_IN_PROGRESS`, 422 `INSUFFICIENT_BALANCE`, 422 `AMOUNT_BELOW_MINIMUM_FRACTION`, 422 `IDEMPOTENCY_KEY_REUSED`, 503 `QUOTE_UNAVAILABLE` |
| `GET /investments/position` | 200 | 401 |
| `POST /investments/sales` | 201 | 400 `VALIDATION_FAILED`, 401, 409 `OPERATION_IN_PROGRESS`, 422 `AMOUNT_EXCEEDS_POSITION`, 422 `AMOUNT_BELOW_MINIMUM_FRACTION`, 422 `IDEMPOTENCY_KEY_REUSED`, 503 `QUOTE_UNAVAILABLE` |
| `GET /statement` | 200 | 400 `VALIDATION_FAILED`, 400 `INVALID_PERIOD`, 401 |
| `GET /market/daily-volume` | 200 | 401 |

Toda operação pode ainda responder 500 `INTERNAL_ERROR` e 503 `SERVICE_UNAVAILABLE`.
