package com.bitcoins.loadtests

import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.MovementType
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.StatementResponse
import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.bodyString
import io.gatling.javaapi.core.CoreDsl.details
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.group
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.pause
import io.gatling.javaapi.core.CoreDsl.percent
import io.gatling.javaapi.core.CoreDsl.rampUsers
import io.gatling.javaapi.core.CoreDsl.randomSwitch
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Session
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import io.gatling.javaapi.http.HttpRequestActionBuilder
import java.math.BigDecimal
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom

/**
 * SC-009: 1.000 clientes autenticados usando a plataforma ao mesmo tempo (research.md R-14).
 *
 * Cada usuário virtual se cadastra, entra, deposita e, durante [DURATION], alterna consultas (saldo,
 * cotação, posição e primeira página do extrato) com depósitos, compras e vendas. A asserção exige
 * p95 abaixo de 2 s em cada consulta. Ao final, cada usuário confere pela API SC-002 (identidade de
 * caixa) e SC-003 (conservação de bitcoin) a partir do saldo, da posição e do extrato; qualquer
 * divergência falha a execução.
 *
 * Use sempre a fonte de cotação simulada (`QUOTE_SOURCE_BASE_URL=http://quote-stub:8080`), nunca a
 * API real do Mercado Bitcoin.
 */
class PlatformSimulation : Simulation() {
    private val protocol =
        http
            .baseUrl(BASE_URL)
            .contentTypeHeader("application/json")
            .acceptHeader("application/json")
            .userAgentHeader("bitcoins-load-tests")

    private val authorized = mapOf("Authorization" to "Bearer #{token}")

    private val onboarding =
        exec { session ->
            session
                .set("email", "carga-$RUN_ID-${session.userId()}@exemplo.com")
                .set("password", "senha-de-carga")
        }.exec(
            http("cadastro")
                .post("/customers")
                .body(StringBody("""{"name":"Cliente de Carga","email":"#{email}","password":"#{password}"}"""))
                .check(status().`is`(CREATED)),
        ).exec(
            http("login")
                .post("/auth/login")
                .body(StringBody("""{"email":"#{email}","password":"#{password}"}"""))
                .check(status().`is`(OK), jsonPath("$.accessToken").saveAs("token")),
        ).exec(operation("depósito inicial", "/account/deposits", "1000.00"))

    private val queries =
        group(QUERIES).on(
            exec(query("saldo", "/account/balance"))
                .exec(query("cotação", "/quotes/current"))
                .exec(query("posição", "/investments/position"))
                .exec(query("extrato", "/statement?page=0&size=20")),
        )

    private val operations =
        group(OPERATIONS).on(
            randomSwitch().on(
                percent(DEPOSIT_PERCENT).then(operation("depósito", "/account/deposits", amount(DEPOSIT_RANGE))),
                percent(PURCHASE_PERCENT).then(operation("compra", "/investments/purchases", amount(PURCHASE_RANGE))),
                percent(SALE_PERCENT).then(operation("venda", "/investments/sales", amount(SALE_RANGE))),
            ),
        )

    private val verification =
        group(VERIFICATION).on(
            exec(
                http("saldo final")
                    .get("/account/balance")
                    .headers(authorized)
                    .check(status().`is`(OK), bodyString().saveAs("finalBalance")),
            ).exec(
                http("posição final")
                    .get("/investments/position")
                    .headers(authorized)
                    .check(status().`is`(OK), bodyString().saveAs("finalPosition")),
            ).exec(
                http(INVARIANTS)
                    .get("/statement?page=0&size=$STATEMENT_PAGE_SIZE")
                    .headers(authorized)
                    .check(
                        status().`is`(OK),
                        bodyString().transformWithSession(::ledgerCheck).`is`(LEDGER_OK),
                    ),
            ),
        )

    private val customers =
        scenario("Clientes")
            .exec(onboarding)
            .during(DURATION)
            .on(
                pause(MIN_THINK_TIME, MAX_THINK_TIME)
                    .randomSwitch()
                    .on(
                        percent(QUERY_PERCENT).then(queries),
                        percent(OPERATION_PERCENT).then(operations),
                    ),
            ).exec(verification)

    init {
        setUp(customers.injectOpen(rampUsers(USERS).during(RAMP)))
            .protocols(protocol)
            .assertions(
                QUERY_NAMES.map { name ->
                    details(QUERIES, name).responseTime().percentile(P95).lt(MAX_P95_MILLIS)
                } +
                    listOf(
                        details(VERIFICATION, INVARIANTS).failedRequests().count().`is`(0L),
                        details("cadastro").failedRequests().count().`is`(0L),
                        details("login").failedRequests().count().`is`(0L),
                        global().failedRequests().percent().lt(MAX_FAILED_PERCENT),
                    ),
            )
    }

    private fun query(
        name: String,
        path: String,
    ): HttpRequestActionBuilder =
        http(name)
            .get(path)
            .headers(authorized)
            .check(status().`is`(OK))

    /**
     * Depósito, compra ou venda com uma `Idempotency-Key` nova. Recusas previsíveis sob carga
     * (409 operação em andamento, 422 saldo ou posição insuficiente, 503 cotação indisponível) não
     * são falha da plataforma; as invariantes são conferidas no fim.
     */
    private fun operation(
        name: String,
        path: String,
        amount: (Session) -> String,
    ): HttpRequestActionBuilder =
        http(name)
            .post(path)
            .headers(authorized)
            .header(ApiHeaders.IDEMPOTENCY_KEY) { UUID.randomUUID().toString() }
            .body(StringBody { session -> """{"amount":"${amount(session)}"}""" })
            .check(status().`in`(CREATED, CONFLICT, UNPROCESSABLE, UNAVAILABLE))

    private fun operation(
        name: String,
        path: String,
        amount: String,
    ): HttpRequestActionBuilder = operation(name, path) { amount }

    private fun amount(range: LongRange): (Session) -> String =
        { BigDecimal.valueOf(ThreadLocalRandom.current().nextLong(range.first, range.last + 1), 2).toPlainString() }

    private companion object {
        val BASE_URL: String = System.getProperty("baseUrl", "http://localhost:8080/api/v1")
        val USERS: Int = Integer.getInteger("users", 1_000)
        val RAMP: Duration = Duration.ofSeconds(Integer.getInteger("rampSeconds", 60).toLong())
        val DURATION: Duration = Duration.ofSeconds(Integer.getInteger("durationSeconds", 180).toLong())
        val RUN_ID: Long = System.currentTimeMillis()

        const val OK = 200
        const val CREATED = 201
        const val CONFLICT = 409
        const val UNPROCESSABLE = 422
        const val UNAVAILABLE = 503

        const val QUERIES = "consultas"
        const val OPERATIONS = "operações"
        const val VERIFICATION = "verificação"
        const val INVARIANTS = "SC-002 e SC-003"
        val QUERY_NAMES = listOf("saldo", "cotação", "posição", "extrato")

        const val P95 = 95.0
        const val MAX_P95_MILLIS = 2_000
        const val MAX_FAILED_PERCENT = 1.0

        val MIN_THINK_TIME: Duration = Duration.ofSeconds(1)
        val MAX_THINK_TIME: Duration = Duration.ofSeconds(3)
        const val QUERY_PERCENT = 80.0
        const val OPERATION_PERCENT = 20.0
        const val DEPOSIT_PERCENT = 30.0
        const val PURCHASE_PERCENT = 40.0
        const val SALE_PERCENT = 30.0
        val DEPOSIT_RANGE = 1_000L..50_000L
        val PURCHASE_RANGE = 1_000L..20_000L
        val SALE_RANGE = 1_000L..10_000L

        /** Uma página do extrato cobre todas as movimentações de um usuário virtual. */
        const val STATEMENT_PAGE_SIZE = 100

        const val LEDGER_OK = "ok"

        /**
         * [LEDGER_OK] se SC-002 e SC-003 valem para o usuário, a partir do extrato completo, do saldo
         * e da posição; senão, a descrição da divergência, que falha a requisição e aparece no relatório.
         */
        fun ledgerCheck(
            statementBody: String,
            session: Session,
        ): String {
            val statement = ApiJson.decodeFromString(StatementResponse.serializer(), statementBody)
            if (statement.totalPages > 1) return "extrato com mais de uma página: ${statement.totalItems} itens"
            val balanceBody = checkNotNull(session.getString("finalBalance")) { "saldo final ausente" }
            val positionBody = checkNotNull(session.getString("finalPosition")) { "posição final ausente" }
            val balance = BigDecimal(ApiJson.decodeFromString(BalanceResponse.serializer(), balanceBody).balance)
            val position = ApiJson.decodeFromString(PositionResponse.serializer(), positionBody)

            fun brl(type: MovementType) = statement.items.filter { it.type == type }.sumOf { BigDecimal(it.brlAmount) }

            fun btc(type: MovementType) =
                statement.items.filter { it.type == type }.sumOf { BigDecimal(checkNotNull(it.btcQuantity)) }

            val cashIn = brl(MovementType.DEPOSIT) + brl(MovementType.REDEMPTION)
            val cashOut = balance + brl(MovementType.PURCHASE)
            val open = position.investments.sumOf { BigDecimal(it.btcQuantity) }
            val expectedOpen = btc(MovementType.PURCHASE) - btc(MovementType.REDEMPTION)
            return when {
                cashIn.compareTo(cashOut) != 0 -> "SC-002: depósitos + resgates = $cashIn; saldo + compras = $cashOut"
                open.compareTo(expectedOpen) != 0 -> "SC-003: em aberto = $open; comprado - vendido = $expectedOpen"
                else -> LEDGER_OK
            }
        }
    }
}
