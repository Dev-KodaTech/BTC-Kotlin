# Research: Plataforma de Investimento em Bitcoin

**Feature**: `001-bitcoin-investment-platform` | **Date**: 2026-12-07 | **Plan**: [plan.md](./plan.md)

Todas as versões abaixo foram lidas em 2026-12-07 em fonte primária (Maven Central, GitHub
Releases, Gradle Plugin Portal, documentação oficial, Docker Hub). Nenhuma veio de memória.
O que não pôde ser confirmado em fonte primária está marcado como **A VERIFICAR** e vira tarefa
de verificação no início da implementação.

## Pontos de atenção (ler primeiro)

1. **Termos de uso da API do Mercado Bitcoin** (R-13): os termos vedam usar a API "para a
   prestação de serviços comerciais" e em produto que concorra com o Mercado Bitcoin. Para um
   projeto de estudo sem movimentação financeira real o risco prático é baixo; para uso comercial
   é preciso autorização por escrito ou outra fonte.
2. **Limite de 1 requisição por segundo em `/tickers`** (R-12): uma chamada à fonte por compra ou
   venda não cabe com 1.000 clientes. A mitigação escolhida adiciona um quarto uso do Redis, além
   dos três definidos na entrada do plano.
3. **detekt não tem versão estável para o Kotlin atual** (R-04): a única versão que funciona com
   Kotlin 2.4 e JDK 25 é `2.0.0-alpha.7`. É a única exceção à regra "somente versões estáveis".
4. **Kotlin 2.5.0 não foi adotado** (R-01): saiu há 5 dias e Spring Boot, Compose Multiplatform e
   detekt ainda estão alinhados em 2.4.2x. Consequência: o alvo `wasmJs` fica como Beta (só é
   Stable a partir do 2.5.0).

---

## R-01. Versões de linguagem e build (Kotlin, JDK, Gradle)

**Decision**:

| Tecnologia | Versão fixada |
|---|---|
| JDK (LTS) | 25 (Temurin `25.0.5.1+2`) |
| Kotlin (KGP, stdlib, plugins `serialization` e `compose`) | **2.4.21** nos três builds |
| Gradle (wrapper nos três builds) | **9.7.1** |
| kotlinx.serialization | 1.13.0 nos três builds |
| kotlinx.coroutines | 1.11.0 |

**Rationale**:

- JDK 25 é a LTS mais recente (27 é a release atual, não LTS). Spring Boot 4.2.0 aceita Java 17 a
  27; Gradle roda em Java 25 desde 9.1.0.
- Kotlin 2.4.21 é a versão mais recente que **todos** os componentes suportam de forma declarada:
  é a versão gerenciada pelo Spring Boot 4.2.0, o Compose Multiplatform 1.13.0 é construído sobre
  2.4.20, kotlinx.serialization 1.13.0 sobre 2.4.10 e o detekt 2.0.0-alpha.7 sobre 2.4.21.
- A faixa de Gradle documentada para o KGP 2.4.21 vai até 9.7.0; 9.7.1 é o último patch dessa
  linha. **A VERIFICAR** no bootstrap dos builds (primeira tarefa): se o KGP emitir aviso de
  versão não testada, fixar 9.7.0.
- kotlinx.serialization 1.13.0 é a mais recente; 1.12.0 deve ser evitada (mudou o tipo das
  exceções de `Json` e 1.13.0 reverteu). O Spring Boot gerencia 1.11.0, então o backend declara
  1.13.0 explicitamente (R-02).

**Alternatives considered**:

- **Kotlin 2.5.0 + Gradle 9.8.1**: é a mais recente (2026-12-02) e torna Kotlin/Wasm Stable. Foi
  rejeitada agora porque nenhum detekt declara suporte, o Spring Boot exigiria sobrescrever a
  versão gerenciada e o Compose 1.13.0 não foi construído nem verificado por nós sobre ela.
  Gatilho de atualização: detekt com suporte a 2.5 e um patch do Spring Boot gerenciando 2.5.
- **Gradle 9.9.3** (mais recente): fora da faixa documentada tanto do KGP 2.4.21 quanto do 2.5.0.

Fontes: https://kotlinlang.org/docs/releases.html ·
https://kotlinlang.org/docs/gradle-configure-project.html ·
https://docs.gradle.org/current/userguide/compatibility.html ·
https://api.adoptium.net/v3/info/available_releases ·
https://github.com/Kotlin/kotlinx.serialization/releases

## R-02. Versões do backend

**Decision**: Spring Boot **4.2.0**, com as versões gerenciadas pelo seu BOM, importado como
plataforma nativa do Gradle (`platform(SpringBootPlugin.BOM_COORDINATES)`), sem o plugin
`io.spring.dependency-management`.

| Tecnologia | Versão | Origem |
|---|---|---|
| Spring Boot | 4.2.0 | fixada |
| Spring Framework / Spring Security | 7.1.0 / 7.2.0 | BOM |
| Hibernate ORM / Hibernate Validator | 7.4.15.Final / 9.1.6.Final | BOM |
| Flyway (+ `flyway-database-postgresql`) | 12.11.0 | BOM |
| spring-kafka / kafka-clients | 4.2.0 / 4.4.0 | BOM |
| Spring Data Redis / Lettuce | 4.2.0 / 7.8.0.RELEASE | BOM |
| Logback / SLF4J | 1.6.6 / 2.0.20 | BOM |
| PostgreSQL JDBC / HikariCP | 42.7.14 / 7.1.0 | BOM |
| nimbus-jose-jwt | 10.9.1 | via `spring-boot-starter-security-oauth2-resource-server` |
| JUnit Jupiter / Testcontainers | 6.1.3 / 2.0.5 | BOM |
| kotlinx.serialization | 1.13.0 | **sobrescreve** o 1.11.0 do BOM |
| BouncyCastle `bcprov-jdk18on` | 1.87 | fixada (R-05) |
| OkHttp `mockwebserver3` (teste) | 5.5.1 | fixada (R-15) |
| Gatling + plugin `io.gatling.gradle` (carga) | 3.16.1 | fixada (R-14) |

**Rationale**: usar o BOM garante compatibilidade mútua testada pelo próprio Spring Boot. A
plataforma nativa do Gradle evita o problema conhecido do plugin de dependency management
alinhando o Kotlin embutido do detekt.

**Alternatives considered**: Hibernate ORM 7.4.18, Hibernate Validator 9.2.0 e Flyway 13.13.0
existem, mas fora do BOM não há compatibilidade verificada com Boot 4.2.0.

Fonte: https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.0/spring-boot-dependencies-4.2.0.pom

## R-03. Versões de /shared e /frontend

**Decision**:

| Tecnologia | Versão |
|---|---|
| Compose Multiplatform (plugin, `runtime`, `foundation`, `ui`, `components-resources`, `ui-test`) | 1.13.0 |
| `org.jetbrains.compose.material3:material3` | 1.13.0 |
| `org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose` | 2.11.0 |
| `org.jetbrains.androidx.navigation:navigation-compose` | 2.10.0 |
| Ktor Client (`core`, `js`; o JSON é feito pelo `ApiJson` de `/shared`, sem `content-negotiation`) | 3.6.2 |
| kotlinx-datetime | 0.8.0 |
| `@js-joda/timezone` (npm, somente `wasmJsMain`) | 3.2.1 |
| Turbine (teste) | 1.2.1 |

**Rationale e notas de uso**:

- Compose Multiplatform 1.13.0 exige Kotlin 2.4.20 ou superior para Wasm; 2.4.21 atende.
- Os atalhos `compose.material3`, `compose.runtime` etc. estão depreciados no plugin 1.13.0; as
  coordenadas vão no catálogo de versões.
- No `wasmJs` o motor do Ktor é `ktor-client-js` (Fetch API).
- `kotlin.time.Instant` (stdlib) representa instantes; kotlinx-datetime fica só para `LocalDate`,
  `TimeZone` e formatação. No `wasmJs`, `TimeZone.of("America/Sao_Paulo")` só resolve com o
  pacote npm `@js-joda/timezone` e o trecho de inicialização do README do kotlinx-datetime. No
  JVM nada é necessário.
- Estado de estabilidade: Compose Multiplatform para Web é **Beta**; `wasmJs` no Kotlin 2.4 é
  **Beta**. Navegadores mínimos: Chrome 119, Firefox 120, Safari 18.2, com WebGL2.
- Navegação: `navigation-compose` com `bindToBrowserNavigation()` (API experimental) para que
  voltar e avançar do navegador funcionem; as rotas ficam no fragmento da URL.
- Roboto: arquivos TTF (400, 500, 700) em `core/src/commonMain/composeResources/font/`, com
  `preloadFont` para evitar troca visível de fonte no carregamento.
- **A VERIFICAR** (spike na primeira tarefa do frontend): se `TextStyle(fontFeatureSettings =
  "tnum")` é respeitado pelo renderizador Skia/Wasm. Se não for, os valores usam largura fixa por
  alinhamento à direita em colunas, sem trocar de fonte.

**Alternatives considered**: Navigation 3 (`navigation3-ui` 1.2.0), mais nova e com menos
material de referência para Web; `ionspin bignum` 0.4.0 para decimais em código comum (R-09).

Fontes: https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.13.0 ·
https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html ·
https://github.com/ktorio/ktor/releases/tag/3.6.2 ·
https://github.com/Kotlin/kotlinx-datetime/blob/master/README.md ·
https://kotlinlang.org/docs/wasm-faq.html

## R-04. Lint: ktlint + detekt nos três builds

**Decision**:

- **ktlint 1.8.0** via plugin `org.jlleitschuh.gradle.ktlint` **14.2.0**, com a versão do motor
  fixada (`ktlint { version.set("1.8.0") }`). No `/frontend`, mais o conjunto de regras
  `io.nlopez.compose.rules:ktlint:0.6.10`.
- **detekt `2.0.0-alpha.7`** (plugin `dev.detekt`), com `allRules = false`, configuração
  versionada em cada build e regras de nomenclatura ativas (`ClassNaming`, `FunctionNaming`,
  `VariableNaming`, `PackageNaming`).
- As tarefas `ktlintCheck` e `detekt` fazem parte de `check` e rodam no CI; código fora do padrão
  não é integrado (Constitution, Padronização e Sintaxe).

**Rationale**:

- A entrada do plano exige ktlint e detekt. O detekt estável (1.23.8, fev/2025) foi construído
  para Kotlin 2.0.21 e JDK 21, não é mais mantido e tem relatos de falha em JDK 25. A série 2.0
  alpha é a única que declara suporte a Kotlin 2.4.21, Gradle 9 e JDK 25.
- É uma exceção consciente à regra de versões estáveis. O detekt é ferramenta de build, não entra
  no artefato de produção; o risco fica restrito ao CI.
- ktlint cobre formatação e convenções; detekt cobre nomenclatura e cheiros de código. A parte
  semântica da regra de nomes ("classe é substantivo, função é verbo") não é verificável por
  ferramenta e fica na revisão.

**Alternatives considered**:

- **Somente ktlint**: 100% estável, mas descumpre a decisão de usar detekt.
- **detekt 1.23.8 em toolchain JDK 21 sem type resolution**: não verificado e sem manutenção.
- **kotlinter 5.7.1** ou **Spotless 8.12.0** como plugin do ktlint: equivalentes; o plugin
  escolhido documenta tarefas por source set de Kotlin Multiplatform.

**A VERIFICAR**: ktlint 1.8.0 embute o parser do Kotlin 2.2.21; sintaxe exclusiva de 2.4 pode não
ser reconhecida. Em source sets `wasmJs` o detekt faz análise sem type resolution.

Fontes: https://detekt.dev/docs/introduction/compatibility/ ·
https://github.com/detekt/detekt/releases · https://github.com/ktlint/ktlint/releases ·
https://github.com/JLLeitschuh/ktlint-gradle · https://mrmans0n.github.io/compose-rules/

## R-05. Hash de senha: BCrypt ou Argon2

**Decision**: **Argon2id** com os parâmetros mínimos da OWASP, via
`Argon2PasswordEncoder(saltLength = 16, hashLength = 32, parallelism = 1, memory = 19456,
iterations = 2)` do Spring Security, mais `org.bouncycastle:bcprov-jdk18on:1.87`. O adaptador
limita os hashes simultâneos a um semáforo do tamanho do número de CPUs; se a espera passar do
limite configurado, o login responde `SERVICE_UNAVAILABLE`. No login com email inexistente, a senha
é verificada mesmo assim contra um hash fictício fixo, para que o tempo de resposta não revele
se o email está cadastrado (FR-005).

**Rationale**:

- A OWASP recomenda Argon2id (`m=19456, t=2, p=1`) como primeira opção e classifica bcrypt como
  opção para sistemas legados.
- Argon2 não tem o limite de 72 bytes do bcrypt (o `BCrypt.hashpw` do Spring lança exceção acima
  disso).
- Cada hash em andamento ocupa cerca de 19 MiB. Sem limite, 200 logins simultâneos ocupariam
  quase 4 GB por réplica; o semáforo torna o consumo previsível. O hash só ocorre em cadastro e
  login; as demais requisições validam apenas o JWT.
- O hash gerado embute os parâmetros, então eles podem ser aumentados no futuro sem migração.

**Alternatives considered**:

- **BCrypt força 10**: sem dependência extra e pouca memória, mas legado segundo a OWASP e com
  limite de 72 bytes.
- **`Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`**: mais simples, porém 16 MiB fica
  abaixo do mínimo da OWASP.
- **`Argon2Password4jPasswordEncoder`** (novo no Security 7): troca BouncyCastle por Password4j,
  sem ganho.

Fontes: https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html ·
https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html

## R-06. JWT HS256 sem servidor de autorização

**Decision**: `spring-boot-starter-security-oauth2-resource-server` com dois beans declarados no
`bootstrap`: `NimbusJwtEncoder.withSecretKey(key)` para emitir e
`NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build()` para validar.

- Claims: `sub` (id do cliente), `iat`, `exp` (`iat` + 2 horas). Nenhum outro dado.
- Segredo em variável de ambiente `JWT_SECRET` (mínimo 256 bits), igual em todas as réplicas. A
  aplicação não sobe se ele estiver ausente ou curto.
- Sessão `STATELESS`, CSRF desabilitado (não há cookie), sem refresh token (FR-007).
- O `AuthenticationEntryPoint` usa o mapeador único de erros e devolve `UNAUTHENTICATED`.
- A emissão do token fica atrás da porta `AccessTokenIssuer` (application), implementada na
  infrastructure.

**Rationale**: é o suporte nativo do Spring Security; não exige filtro escrito à mão e não traz
Jackson.

**Alternatives considered**: JJWT 0.13.0, que precisa de filtro próprio e de um módulo JSON
(Jackson ou Gson), em conflito com R-07.

Fonte: https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html

## R-07. kotlinx.serialization como único formato JSON no backend

**Decision**:

- Dependência `spring-boot-starter-kotlinx-serialization-json`; `spring-boot-starter-jackson`
  excluído de `spring-boot-starter-webmvc` e de `spring-boot-starter-restclient`.
- O `bootstrap` declara o bean `KotlinSerializationJsonHttpMessageConverter(json) { true }`, que
  vale para todos os tipos. Isso é necessário porque o Flyway traz `jackson-databind` para o
  classpath e, nesse caso, a autoconfiguração restringiria o conversor.
- Um teste garante que não há conversor Jackson na lista do Spring MVC.
- Todo corpo de resposta é um DTO `@Serializable` de `/shared/contracts`, inclusive o de erro
  (`ErrorResponse`) e o de página (`StatementResponse`). `ProblemDetail`, `Page` e `Map` não são
  usados.
- `Json` configurado com `explicitNulls = true` e `encodeDefaults = true`, igual no frontend
  (a configuração fica em `/shared/contracts`).
- **Sem Spring Boot Actuator**: os endpoints JSON dele dependem de Jackson. O `bootstrap` expõe
  `GET /api/health` (204, sem autenticação; fora de `/api/v1` por não ser contrato público) para o healthcheck do Docker e do NGINX.

**Rationale**: um único formato e um único conjunto de DTOs entre backend e frontend, sem
anotações duplicadas.

**Alternatives considered**: Jackson 3 no backend com módulo Kotlin: dois formatos para manter
alinhados e risco de divergência de nulos e padrões.

Fontes: https://docs.spring.io/spring-boot/reference/features/json.html ·
https://github.com/spring-projects/spring-boot/blob/v4.2.0/module/spring-boot-http-converter/src/main/java/org/springframework/boot/http/converter/autoconfigure/KotlinSerializationHttpMessageConvertersConfiguration.java

## R-08. Jakarta Validation sobre DTOs sem anotações

**Decision**: **mapeamento programático do Hibernate Validator**, registrado por um bean
`ValidationConfigurationCustomizer` no módulo `api`:

- Para cada DTO de request, `createConstraintMapping().type(Dto::class.java).field("x")
  .constraint(GenericConstraintDef(...))`.
- As constraints são poucas e próprias da `api` (`@ValidEmail`, `@ValidPassword`,
  `@ValidOperationAmount`, `@NotBlankName`); cada `ConstraintValidator` apenas delega à função
  correspondente de `/shared/validation` e devolve o `FieldErrorCode` como mensagem.
- `@Valid @RequestBody` nos controllers dispara a validação; `MethodArgumentNotValidException` é
  convertida pelo mapeador único em `VALIDATION_FAILED` com a lista `fields`.
- Parâmetros de query do extrato (`from`, `to`, `page`, `size`) usam as mesmas constraints por
  anotação direta nos parâmetros do controller, que é código da `api`.

**Rationale**: é a única forma em que os DTOs de `/shared` permanecem sem nenhuma dependência de
Jakarta, com verificação em tempo de compilação do nome da classe. A regra de formato existe em
um só lugar (`/shared/validation`) e é a mesma na tela e na API.

**Alternatives considered**:

- **XML (`META-INF/validation.xml`)**: padrão, mas baseado em strings, sem checagem de
  renomeações.
- **Constraint de classe anotada**: exigiria anotação Jakarta no DTO de `/shared`.
- **Validar manualmente no controller**: mais simples, mas não usa Jakarta Validation na borda,
  como decidido.

Fontes: https://docs.hibernate.org/stable/validator/reference/en-US/html_single/ (seções 12.4 e
12.5) ·
https://github.com/spring-projects/spring-boot/blob/v4.2.0/module/spring-boot-validation/src/main/java/org/springframework/boot/validation/autoconfigure/ValidationConfigurationCustomizer.java

## R-09. Decimais em /shared (commonMain)

**Decision**: tratamento puramente textual, sem aritmética e sem biblioteca. `validation` avalia o
valor nesta ordem, e o primeiro critério que falhar encerra a validação:

1. ausente ou vazio: `REQUIRED`
2. não é número decimal com ponto (`^-?\d+(\.\d+)?$`): `INVALID_AMOUNT_FORMAT`
3. zero ou negativo: `AMOUNT_NOT_POSITIVE`
4. mais de 2 casas decimais: `AMOUNT_TOO_MANY_DECIMALS`
5. maior que `10000000.00` (comparando parte inteira e fração): `AMOUNT_ABOVE_LIMIT`

`formatting` agrupa a parte inteira com ponto e usa vírgula decimal
(`R$ 1.234,56`, `0,00100000 BTC`). Nunca passa por `Double`.

**Rationale**: Kotlin comum não tem `BigDecimal`, e `/shared` não pode conter conversão nem
arredondamento. Validar e formatar texto atende ao escopo sem dependência nova.

**Alternatives considered**: `com.ionspin.kotlin:bignum` 0.4.0: suporte a Wasm "experimental",
API ainda instável e sem formatação por localidade.

## R-10. Composite Build e alinhamento da versão do Kotlin entre os três builds

**Decision**:

- `/backend` e `/frontend` declaram `includeBuild("../shared")` e dependem de `/shared` pela
  coordenada raiz (`group:shared:version`). `/shared` define `group`, `version` e
  `rootProject.name = "shared"`. A substituição é automática.
- Cada build mantém o **seu próprio** `gradle/libs.versions.toml`, declarando `kotlin` e
  `kotlinx-serialization`.
- O alinhamento é garantido por uma **verificação automática**:
  `.github/scripts/check-version-alignment.sh` lê essas duas chaves nos três catálogos e falha se
  diferirem. O script roda como primeiro passo dos três workflows e pode ser executado
  localmente.
- `/shared` expõe `kotlinx-serialization-json` como dependência `api`.

**Rationale**:

- Experimento feito na pesquisa (Kotlin 2.5.0, Gradle 9.8.1): a substituição funciona para
  consumidor Kotlin/JVM e para consumidor `wasmJs`, sem `dependencySubstitution` explícito.
- O Gradle **não** detecta divergência: cada build incluído resolve seus plugins com o próprio
  catálogo, e duas versões do KGP carregam na mesma invocação sem aviso.
- O que quebra com divergência: se `/shared` estiver à frente do `/frontend`, a compilação Wasm
  falha com "KLIB loader: Incompatible ABI version". No JVM a diferença de um patch compila,
  o que torna a divergência silenciosa no backend. Por isso a verificação é necessária.
- Catálogos independentes continuam legíveis por IDE e por ferramentas de atualização.

**Alternatives considered**:

- **Arquivo único na raiz injetado em `settings.gradle.kts`**: funciona com
  `create("libs") { version("kotlin", ...) }`, mas sobrescrever o catálogo padrão é zona cinzenta
  na documentação do Gradle, o valor no TOML passa a mentir para IDE e bots, e todo contexto de
  build do Docker precisaria do arquivo da raiz.
- **`from(files("../shared/gradle/libs.versions.toml"))`**: acopla os catálogos por inteiro, que
  é o que se quer evitar.
- **Convention plugin ou `java-platform` publicado por `/shared`**: plataforma não alinha versão
  de plugin; convention plugin transforma `/shared` em provedor de build logic.
- **Regra de agrupamento no Renovate**: complemento útil no futuro; não substitui a verificação.

Limitações documentadas do Gradle: builds incluídos não compartilham repositórios nem
`gradle.properties`; duas composições que incluem o mesmo build não devem rodar em paralelo no
mesmo checkout (cada workflow do CI usa o seu próprio checkout).

Fontes: https://docs.gradle.org/current/userguide/composite_builds.html ·
https://youtrack.jetbrains.com/issue/KT-52172 ·
https://docs.gradle.org/current/userguide/version_catalogs.html

## R-11. Imagens de infraestrutura

**Decision**:

| Componente | Imagem fixada | Observação |
|---|---|---|
| PostgreSQL | `postgres:18.7` | 19.0 saiu em 2026-11-19, mas o Flyway 12.11.0 verifica até a 18 |
| Redis | `redis:8.12.1` | licença tripla (RSALv2, SSPLv1 ou AGPLv3); uso interno não é afetado |
| Apache Kafka | `apache/kafka:4.4.0` | KRaft, sem ZooKeeper; igual ao `kafka-clients` do BOM |
| NGINX | `nginx:1.30.8-alpine` | linha stable |
| Mailpit | `axllent/mailpit:v1.34.1` | SMTP local e interface web |
| Build do backend e do frontend | `eclipse-temurin:25-jdk-noble` | glibc: o Node e o Binaryen baixados pelo KGP não rodam em Alpine |
| Runtime do backend | `eclipse-temurin:25-jre-noble` | — |

**Alternatives considered**: PostgreSQL 19 (sem suporte verificado do Flyway gerenciado);
Valkey 9.2.1 (BSD), substituto direto se a licença do Redis passar a ser restrição.

Fontes: https://hub.docker.com/_/postgres/tags ·
https://documentation.red-gate.com/fd/postgresql-database-277579325.html ·
https://github.com/redis/redis/releases · https://hub.docker.com/r/apache/kafka/tags ·
https://hub.docker.com/_/nginx/tags · https://github.com/axllent/mailpit/releases

## R-12. Mercado Bitcoin: semântica, limites e compra e venda ao vivo

### Fatos levantados

Fonte: especificação OpenAPI carregada pela página de documentação
(https://api.mercadobitcoin.net/api/v4/docs/swagger.yaml) e chamadas reais feitas em 2026-12-07.

- **Limites documentados**: global de 500 requisições por minuto; `GET /tickers` com
  **1 requisição por segundo**. O escopo (por IP, por conta) não é documentado; para chamadas sem
  autenticação presume-se por IP. Status e cabeçalhos de estouro também não são documentados;
  só os códigos `REQUEST_RATE_EXCEEDED`, `REQUEST_DENIED` e `REQUEST_BLOCKED`. Aumento de limite:
  trade.support@mercadobitcoin.com.br.
- **Semântica de `buy` e `sell`**: a documentação diz apenas "The last buy price" e "The last
  sell price". Verificação empírica com chamadas simultâneas ao ticker e ao livro de ofertas
  (`orderbook?limit=1`): `buy` é igual à melhor oferta de compra (bid) e `sell` à melhor oferta
  de venda (ask). **Confirma o mapeamento da entrada**: `buy` é o preço de compra da fonte
  (venda e posição) e `sell` é o preço de venda da fonte (compra).
- **`date`**: documentado como nanossegundos, mas o valor real é epoch em **segundos**
  (`1796655092`). Preços são strings com 8 casas (`"263899.00000000"`).
- **O ticker é um retrato**: `date` ficou igual em chamadas espaçadas por cerca de 7 segundos.
- **Cloudflare**: a API fica atrás do Cloudflare. Uma chamada com o `User-Agent` padrão do curl
  recebeu **403 com página HTML**; com `User-Agent` de navegador, `okhttp` ou `Java-http-client`
  recebeu 200.

### Decision: adaptador `MercadoBitcoinQuoteProvider`

- Cliente: `RestClient` sobre o `HttpClient` do JDK, com `User-Agent` explícito e configurável.
- Tempos configuráveis: conexão 1 s, resposta 2 s (FR-019).
- Vira `QuoteUnavailable` (nunca exceção para dentro da aplicação): tempo esgotado, falha de
  rede, status diferente de 200 (inclusive 403 com HTML e 429), corpo que não é a lista esperada,
  par diferente de `BTC-BRL`, preço não numérico, zero ou negativo, `buy > sell`.
- `date` é lido como epoch em segundos; valor com 16 dígitos ou mais é tratado como
  nanossegundos, por causa da divergência entre documentação e comportamento.
- Preços são convertidos para `BitcoinPrice` com 2 casas, arredondando para baixo (FR-049). Os
  valores observados têm zeros a partir da 3ª casa, então a conversão não perde informação.

### Avaliação: compra e venda ao vivo com 1.000 clientes

| Cenário | Operações por segundo | Em relação a 1 req/s |
|---|---|---|
| Cada cliente opera 1 vez a cada 10 minutos | cerca de 1,7 | 1,7 vez acima |
| Cada cliente opera 1 vez por minuto | cerca de 16,7 | 17 vezes acima, e 2 vezes acima do limite global |
| Pico: 10% dos clientes em 5 segundos | cerca de 20 | 20 vezes acima |

Uma chamada à fonte por operação **não cabe** no limite. As telas não são o problema: o cache de
30 segundos custa no máximo 2 chamadas por minuto.

### Decision: `LiveQuoteGate` (mitigação sem violar FR-021 e FR-031)

Toda consulta ao vivo passa por um portão no adaptador, com duas regras:

1. **Voo compartilhado estrito**: operações que chegam enquanto aguardam embarcam no **próximo**
   voo, isto é, em uma chamada à fonte iniciada **depois** da chegada delas. Todas as operações do
   mesmo voo recebem a mesma resposta. Nenhuma operação recebe resposta de chamada iniciada antes
   de ela existir, e nada é lido de armazenamento.
2. **Cadência entre réplicas**: um voo só decola após obter a vaga do segundo corrente, uma chave
   no Redis gravada com `SET quote:live:slot <id> NX PX 1000`. Assim o conjunto das réplicas faz
   no máximo cerca de 1 chamada por segundo a `/tickers`, independentemente do número de
   réplicas e de operações.

Consequências:

- A vazão de compra e venda deixa de depender do limite da fonte: todas as operações do mesmo
  segundo compartilham uma chamada.
- Cada operação espera, no pior caso, a próxima vaga (até cerca de 1 s por réplica concorrente)
  mais a latência da fonte. Espera máxima configurável (padrão 3 s); estourada, a operação é
  recusada com `QUOTE_UNAVAILABLE`.
- Se o Redis estiver indisponível, o portão cai para cadência local por réplica (1 chamada por
  segundo por réplica) e registra aviso; a operação não é bloqueada por causa do Redis.
- Após resposta de bloqueio da fonte (403, 429), o portão suspende novas chamadas por um
  intervalo curto configurável e responde `QUOTE_UNAVAILABLE` nesse período, para não agravar o
  bloqueio.
- A cotação ao vivo é buscada **antes** de abrir a transação e de travar a conta, para não
  segurar conexão nem lock de linha durante a chamada externa.
- Como a espera pelo lock pode envelhecer a cotação, o caso de uso confere, já com a conta
  travada, que ela foi recebida da fonte há no máximo 5 s (FR-021, FR-031); se não, a operação é
  recusada com `QUOTE_UNAVAILABLE` e nada é alterado. A cotação guarda, além da data da fonte, o
  instante em que a plataforma a recebeu.
- A leitura para telas (com cache) e a coleta de 10 minutos também passam pelo portão quando
  precisam ir à fonte.

**Conformidade com a spec**: FR-021 e FR-031 proíbem usar cotação "armazenada anteriormente" e
exigem cotação "obtida no momento da operação". No portão, a cotação é sempre resposta de uma
chamada feita durante a própria operação. A vaga no Redis guarda apenas quem pode chamar a fonte
naquele segundo, nunca um preço. Este é um **quarto uso do Redis**, além dos três da entrada do
plano; não é lock de conta (a serialização do cliente continua no PostgreSQL).

**Alternatives considered**:

- **Uma chamada por operação, sem portão**: estoura o limite já no cenário mais leve.
- **Voo compartilhado sem a regra estrita**: quem chega no meio de um voo receberia resposta de
  chamada iniciada antes da sua operação; tensão com FR-021.
- **Cadência só local, intervalo igual ao número de réplicas**: sem Redis, mas exige reconfigurar
  a cada mudança de escala e desperdiça orçamento.
- **WebSocket público mantendo o preço em memória** ou **micro-cache de menos de 1 s**: escalam
  melhor, mas são, por definição, cotação recebida antes da operação. Violam a spec como escrita.
  Vale registrar que o próprio ticker REST é um retrato com alguns segundos de idade; se a spec
  for revista, o WebSocket com limite de frescor é a opção mais simples.
- **Pedir aumento de limite ao Mercado Bitcoin**: recomendável junto com a questão dos termos de
  uso, mas não pode ser pré-requisito do projeto.
- **`/orderbook?limit=1` como segunda fonte**: limite próprio de 1 req/s não confirmado; a
  entrada do plano fixa `/tickers`.

## R-13. Termos de uso da API do Mercado Bitcoin (risco)

**Fato**: os termos da API (https://www.mercadobitcoin.com.br/politicas-termo-api) concedem
licença gratuita, limitada e revogável, e vedam "vender, sublicenciar, arrendar ou alugar ou
emprestar a API ou usá-la para a prestação de serviços comerciais" e "desenvolver um produto ou
serviço que entre em concorrência com produtos ou serviços oferecidos pelo Mercado Bitcoin". A
API é fornecida sem garantia e pode ser limitada, suspensa ou cobrada sem aviso. Atribuição e
cache não são mencionados.

**Decision**: manter o Mercado Bitcoin como fonte, conforme a entrada do plano, e registrar o
risco. A plataforma não movimenta dinheiro real (spec), o que reduz o risco prático; antes de
qualquer uso comercial é necessário obter autorização por escrito ou trocar de fonte.

**Rationale**: a fonte fica atrás da porta `QuoteProvider`; trocá-la exige um novo adaptador, sem
tocar em domain, application, api ou frontend. Esta leitura dos termos não é parecer jurídico.

**Alternatives considered**: outra fonte pública de BTC-BRL com bid e ask; não avaliada porque a
fonte foi definida na entrada.

## R-14. Provedor de email e ferramenta de teste de carga

### Provedor de email

Planos gratuitos consultados nas páginas de preço em 2026-12-07:

| Provedor | Gratuito | Permanente | SMTP | Restrições relevantes |
|---|---|---|---|---|
| Twilio SendGrid | 100 por dia por 60 dias | não (plano gratuito encerrado em 27/05/2025) | não verificado | pago a partir de US$ 19,95 por mês |
| Mailchimp Transactional (Mandrill) | 500 envios de demonstração para domínio próprio | não | sim | exige plano pago do Mailchimp |
| **Resend** | **3.000 por mês, 100 por dia** | plano de US$ 0 | **sim** (`smtp.resend.com`) | domínio verificado; envio por São Paulo disponível, registros nos EUA |
| Mailjet | 6.000 por mês, 200 por dia | não declarado | sim | provável logotipo no plano gratuito |
| Brevo | 300 por dia | sim | SMTP existe | selo "Sent with Brevo" |
| Mailtrap | 4.000 por mês, 150 por dia | não declarado | sim | 3 dias de registros |
| SMTP2GO | 1.000 por mês, 200 por dia | sim | sim | sem envio excedente |
| Mailgun | 100 por dia | não declarado | sim | 1 dia de registros |
| Amazon SES | sem gratuito permanente | não | sim (`sa-east-1`) | sandbox até aprovação; US$ 0,10 por 1.000 |
| Postmark | 100 por mês | sim | não verificado | — |
| MailerSend | 500 por mês | aparente | sim | cartão obrigatório |
| Zoho ZeptoMail | 10.000 de crédito único | não | sim | crédito expira em 6 meses |

**Decision**: **Resend**, plano gratuito, por SMTP. Local: Mailpit. A porta `EmailSender` tem um
único adaptador SMTP (`JavaMailSender`); trocar de ambiente ou de provedor é só configuração
(`SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `MAIL_FROM`).

**Rationale**: SMTP incluído no plano gratuito, volume mensal suficiente, sem rodapé de marca e
opção de envio pela região de São Paulo. O teto de 100 por dia pode ser atingido em um dia
movimentado; a recusa do provedor segue o caminho normal de falha de notificação (FR-050).

**Alternatives considered**: Mailjet (dobro do volume, mas logotipo provável e permanência não
confirmada); Amazon SES em `sa-east-1` (pago, sem teto diário e com processamento no Brasil: a
escolha se residência de dados ou volume virarem requisito); SendGrid e Mandrill descartados por
não terem mais plano gratuito utilizável.

Fontes: https://resend.com/pricing · https://resend.com/docs/send-with-smtp ·
https://www.twilio.com/en-us/changelog/sendgrid-free-plan ·
https://mailchimp.com/pricing/transactional-email/ · https://www.mailjet.com/pricing/ ·
https://aws.amazon.com/ses/pricing/

### Teste de carga (SC-009)

**Decision**: **Gatling 3.16.1** com simulações em Kotlin, no módulo Gradle
`backend/load-tests` (plugin `io.gatling.gradle`). A simulação autentica 1.000 clientes, reutiliza
os tokens, mistura consultas (saldo, cotação, posição, primeira página do extrato) com depósitos,
compras e vendas, e declara a asserção `percentile(95) < 2000 ms` para as consultas. Ao final,
um passo de verificação confere SC-002 e SC-003 para os clientes usados. Roda contra o ambiente
do `docker-compose` com a fonte de cotação simulada; no CI, por acionamento manual.

**Rationale**: mesma linguagem, mesmo build e mesmo JDK do backend; licença Apache-2.0; a
asserção faz a execução falhar quando a meta não é atingida.

**Alternatives considered**: k6 2.4.0 (binário único, roteiros em JavaScript, AGPL); JMeter 5.6.3
(planos em XML, ritmo lento de releases); Locust 2.48.0 (Python, precisa de workers para carga
alta).

Fontes: https://github.com/gatling/gatling/releases ·
https://docs.gatling.io/integrations/build-tools/gradle-plugin/ ·
https://github.com/grafana/k6/releases

## R-15. Testes: contêineres, fonte simulada e alvo wasmJs

**Decision**:

- **Testcontainers 2.0.5** com `@ServiceConnection`: `testcontainers-postgresql`
  (`postgres:18.7`), `testcontainers-kafka` (`org.testcontainers.kafka.KafkaContainer` com
  `apache/kafka:4.4.0`) e `GenericContainer("redis:8.12.1")` nomeado `redis`.
- **Fonte de cotação simulada**: `mockwebserver3` 5.5.1 nos testes de integração (respostas
  enfileiradas, atraso para testar tempo esgotado, corpo malformado, 403 com HTML). No ambiente
  do `docker-compose` de carga, um serviço HTTP mínimo de resposta fixa, configurado por
  `QUOTE_SOURCE_BASE_URL`.
- **Email em teste**: Mailpit em contêiner genérico, consultado pela API HTTP dele.
- **/shared**: `wasmJs { browser(); nodejs() }`; `./gradlew allTests` roda `jvmTest` e
  `wasmJsNodeTest` sem navegador.
- **/frontend**: testes de ViewModel no módulo `state` com `kotlin-test`,
  `kotlinx-coroutines-test` e Turbine, executados em Node (`wasmJsNodeTest`), com
  `Dispatchers.setMain`. Testes de interface com `ui-test` ficam fora do escopo inicial, pois
  exigem navegador no CI.

**Rationale**: `mockwebserver3` é pequeno e não traz Jackson; WireMock 3 traria Jackson 2 para o
classpath de teste e mudaria o comportamento do conversor JSON (R-07).

**Alternatives considered**: WireMock 3.13.2 (em contêiner evitaria o Jackson, mas é mais do que
uma única rota GET precisa); `com.redis:testcontainers-redis`.

Fontes: https://docs.spring.io/spring-boot/reference/testing/testcontainers.html ·
https://java.testcontainers.org/modules/kafka/ · https://kotlinlang.org/docs/js-running-tests.html

## R-16. Decisões de projeto derivadas da spec

Decisões que a spec deixou para o Plan ou que surgiram ao detalhar as regras.

| # | Decisão | Motivo |
|---|---|---|
| D-1 | Percentual de variação arredondado com `FLOOR` (−5,1724% vira −5,18%) | requisito da spec desde a clarificação de 2026-12-07 (FR-028); em valores negativos, "para o valor mais baixo" é `FLOOR`, não truncamento |
| D-2 | Valor da posição para FR-032 é a soma dos valores brutos por investimento, cada um arredondado para baixo | é o que a tela de posição mostra e o que a liquidação total realmente credita |
| D-3 | Venda cuja quantidade total vendida seria zero é recusada com `AMOUNT_BELOW_MINIMUM_FRACTION` | requisito da spec desde a clarificação de 2026-12-07 (FR-032) |
| D-4 | Lock da conta com tempo máximo de espera de 5 s; estourado, `OPERATION_IN_PROGRESS` (409) | requisito da spec desde a clarificação de 2026-12-07 (FR-052) |
| D-5 | Bloqueio de login com duração fixa de 15 minutos a partir da 5ª falha; tentativas durante o bloqueio não o prorrogam | FR-005: o bloqueio expira sozinho |
| D-6 | Redis indisponível no login: resposta `SERVICE_UNAVAILABLE` (falha fechada) | sem o contador, a proteção de FR-005 não pode ser garantida |
| D-7 | Entrega de notificação é "pelo menos uma vez": em falha entre o envio e a confirmação, o email pode ser repetido | deduplicação exigiria mais um armazenamento; o email é informativo e traz a data e hora da operação |
| D-8 | Consumidor tenta o envio 3 vezes com intervalo crescente; persistindo a falha, grava `notification_failure` e segue | FR-050, SC-008 |
| D-9 | Coleta de 10 minutos e expurgo rodam em todas as réplicas, sem eleição de líder | a unicidade de `mark_at` e a idempotência do `DELETE` tornam a coordenação desnecessária |
| D-10 | Token guardado em `sessionStorage` no frontend | sobrevive a recarregar a página e some ao fechar a aba; com expiração de 2 horas e sem refresh token |
| D-11 | Tempo máximo de espera da fonte: 1 s de conexão e 2 s de resposta | "ordem de poucos segundos" (Assumptions da spec) |
| D-12 | Paginação do extrato: `page` a partir de 0, `size` padrão 20 e máximo 100 | Assumptions da spec |
| D-13 | Threads virtuais habilitadas (`spring.threads.virtual.enabled=true`) com Spring MVC bloqueante | atende 1.000 clientes simultâneos sem programação reativa |
| D-14 | Logs estruturados pelo suporte nativo do Spring Boot (`logging.structured.format.console=ecs`), com `requestId`, `operationId` e `customerId` no MDC | SLF4J + Logback sem dependência extra |
| D-15 | Compra e venda recusam cotação recebida há mais de 5 s no instante da efetivação, conferido após travar a conta | requisito da spec desde a clarificação de 2026-12-07 (FR-021, FR-031) |
| D-16 | Limites de tamanho: nome até 120, email até 254, senha de 8 a 128 caracteres | requisito da spec desde a clarificação de 2026-12-07 (FR-003) |
