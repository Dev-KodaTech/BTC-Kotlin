# Quickstart: Plataforma de Investimento em Bitcoin

**Feature**: `001-bitcoin-investment-platform` | **Plan**: [plan.md](./plan.md)

Guia para subir a plataforma em Linux e validar a feature de ponta a ponta. Detalhes de contrato
estão em [contracts/openapi.yaml](./contracts/openapi.yaml) e
[contracts/errors.md](./contracts/errors.md); o modelo, em [data-model.md](./data-model.md).

## 1. Pré-requisitos

| Ferramenta | Versão | Para quê |
|---|---|---|
| Docker Engine + Docker Compose v2 | recentes, com BuildKit | subir tudo; Testcontainers |
| JDK | 25 (Temurin) | rodar Gradle fora do Docker |
| Git, curl, jq | — | comandos deste guia |

Gradle, Node, Yarn e Binaryen não precisam ser instalados: cada build usa o próprio `gradlew`, e
o plugin do Kotlin baixa as ferramentas de Wasm.

## 2. Variáveis de ambiente

Copie `.env.example` para `.env` na raiz e ajuste.

| Variável | Exemplo local | Observação |
|---|---|---|
| `JWT_SECRET` | 32 bytes aleatórios em Base64 (`openssl rand -base64 32`) | obrigatório; nunca versionar |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | `bitcoins`, `bitcoins`, senha local | — |
| `QUOTE_SOURCE_BASE_URL` | `https://api.mercadobitcoin.net/api/v4` | use `http://quote-stub:8080` para trabalhar sem a fonte real |
| `QUOTE_SOURCE_USER_AGENT` | identificação da aplicação | obrigatório: sem `User-Agent` aceito, a fonte responde 403 |
| `SMTP_HOST`, `SMTP_PORT` | `mailpit`, `1025` | em produção, os dados do provedor |
| `SMTP_USERNAME`, `SMTP_PASSWORD` | vazios no Mailpit | — |
| `MAIL_FROM` | `no-reply@exemplo.local` | — |

## 3. Subir com Docker

```bash
docker compose up --build -d
docker compose ps
```

Resultado esperado: `nginx`, `backend` (2 réplicas), `frontend`, `postgres`, `redis`, `kafka` e
`mailpit` em execução e saudáveis.

| Endereço | O que é |
|---|---|
| http://localhost:8080 | aplicação (telas) |
| http://localhost:8080/api/v1 | API REST, pelo NGINX |
| http://localhost:8025 | Mailpit: caixa de entrada dos emails enviados |

## 4. Rodar testes e lint

```bash
(cd shared   && ./gradlew check)     # ktlint, detekt, jvmTest e wasmJsNodeTest
(cd backend  && ./gradlew check)     # ktlint, detekt, unitários e integração (Testcontainers)
(cd frontend && ./gradlew check)     # ktlint, detekt e testes de ViewModel
.github/scripts/check-version-alignment.sh   # Kotlin e kotlinx.serialization iguais nos três builds
```

Resultado esperado: todos terminam com sucesso. Os testes de integração do backend precisam do
Docker em execução.

## 5. Validação pela API

```bash
API=http://localhost:8080/api/v1
```

### 5.1 Conta e acesso (US1)

```bash
curl -s -X POST $API/customers -H 'Content-Type: application/json' \
  -d '{"name":"Ana Souza","email":"ana@exemplo.com","password":"senha-segura"}'
TOKEN=$(curl -s -X POST $API/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"ana@exemplo.com","password":"senha-segura"}' | jq -r .accessToken)
AUTH="Authorization: Bearer $TOKEN"
```

Esperado:

- Cadastro: `201`. Repetir com `Ana@Exemplo.com`: `409 EMAIL_ALREADY_REGISTERED`.
- Login: `200` com `expiresAt` 2 horas à frente. Senha errada: `401 INVALID_CREDENTIALS`.
- Seis logins seguidos com senha errada: o sexto responde `429 LOGIN_TEMPORARILY_BLOCKED`.
- `curl -i $API/account/balance` sem token: `401 UNAUTHENTICATED`.

### 5.2 Depósito e saldo (US2)

Depósito, compra e venda exigem o cabeçalho `Idempotency-Key` (um UUID novo por operação; FR-055).

```bash
KEY=$(uuidgen)
curl -s -X POST $API/account/deposits -H "$AUTH" -H "Idempotency-Key: $KEY" \
  -H 'Content-Type: application/json' -d '{"amount":"1000.00"}'
curl -s $API/account/balance -H "$AUTH"
```

Esperado: `201` e saldo `"1000.00"`. Com `"0"`, `"-1"`, `"10.001"` ou `"10000000.01"`:
`400 VALIDATION_FAILED` com o código do campo. No Mailpit chega o email do depósito.

- Repetir o mesmo `curl` com o mesmo `$KEY`: `201` com o mesmo corpo e o cabeçalho
  `Idempotent-Replayed: true`; o saldo continua `"1000.00"` e nenhum email novo chega.
- Mesmo `$KEY` com `"200.00"`: `422 IDEMPOTENCY_KEY_REUSED`. Sem o cabeçalho:
  `400 VALIDATION_FAILED` com o campo `Idempotency-Key`.

### 5.3 Cotação, compra, posição e venda (US3 a US6)

```bash
curl -s $API/quotes/current -H "$AUTH"
curl -s -X POST $API/investments/purchases -H "$AUTH" -H "Idempotency-Key: $(uuidgen)" \
  -H 'Content-Type: application/json' -d '{"amount":"500.00"}'
curl -s $API/investments/position -H "$AUTH"
curl -s -X POST $API/investments/sales -H "$AUTH" -H "Idempotency-Key: $(uuidgen)" \
  -H 'Content-Type: application/json' -d '{"amount":"100.00"}'
```

Esperado:

- Cotação com `buyPrice <= sellPrice` e `stale: false`.
- Compra: `201`; `btcQuantity` igual a `500.00 / price` truncado na 8ª casa; saldo `"500.00"`.
- Compra de `"500.01"` em seguida: `422 INSUFFICIENT_BALANCE`.
- Posição: um investimento, com `variationPercent` e `currentGrossValue`.
- Venda: `201`; `redeemedAmount <= "100.00"`; um item em `redemptions` e um `reinvestment` com a
  data e o preço originais.
- Venda acima do valor da posição: `422 AMOUNT_EXCEEDS_POSITION`.
- Um email para a compra e um para a venda no Mailpit.

### 5.4 Extrato, volume e histórico (US7 a US9)

```bash
curl -s "$API/statement?page=0&size=20" -H "$AUTH"
curl -s "$API/statement?from=2026-12-31&to=2026-12-01" -H "$AUTH"
curl -s $API/market/daily-volume -H "$AUTH"
curl -s $API/quotes/history -H "$AUTH"
```

Esperado:

- Extrato com DEPOSIT, PURCHASE, REDEMPTION e REINVESTMENT, do mais recente para o mais antigo,
  com `totalItems`.
- Período invertido: `400 INVALID_PERIOD`.
- Volume do dia com a quantidade comprada e a vendida; o reinvestimento não entra em `boughtBtc`.
- Histórico com um ponto por marca de 10 minutos desde que o sistema subiu.

### 5.5 Fonte indisponível (SC-006)

```bash
docker compose stop quote-stub        # com QUOTE_SOURCE_BASE_URL apontando para o simulador
```

Esperado: `GET /quotes/current` responde `200` com `stale: true`; compra e venda respondem
`503 QUOTE_UNAVAILABLE`; a posição continua avaliada com a última cotação e sinalizada.

### 5.6 Email indisponível (SC-008)

```bash
docker compose stop mailpit
# faça um depósito
docker compose exec postgres psql -U bitcoins -c 'select operation_id, reason from notification_failure'
```

Esperado: o depósito responde `201` e o saldo aumenta; após as tentativas, existe uma linha em
`notification_failure` com o `operation_id` do depósito.

### 5.7 Isolamento (SC-004)

Cadastre um segundo cliente e repita as consultas com o token dele. Esperado: saldo zero, posição
e extrato vazios; nenhuma informação do primeiro cliente aparece. O volume do dia é o único dado
comum.

## 6. Validação pelas telas (SC-001)

Em http://localhost:8080: cadastrar, entrar, depositar, comprar, ver a posição, vender e abrir o
extrato. Esperado: tudo em português, valores como `R$ 1.234,56` e `0,00100000 BTC`, datas como
`07/12/2026 14:30`; as telas de compra e venda mostram cotação e saldo, e o resultado só aparece
após a confirmação; o fluxo completo leva menos de 10 minutos.

## 7. Teste de carga (SC-009)

```bash
QUOTE_SOURCE_BASE_URL=http://quote-stub:8080 docker compose up --build -d
(cd backend && ./gradlew :load-tests:gatlingRun)
```

Esperado: a simulação com 1.000 clientes termina sem falha de asserção (p95 das consultas abaixo
de 2 s) e a verificação final confirma SC-002 e SC-003 para os clientes usados. Use sempre o
simulador da fonte neste teste, nunca a API real do Mercado Bitcoin.
