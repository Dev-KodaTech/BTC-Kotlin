# 0005. Alinhamento da versão do Kotlin entre os três builds

- **Status**: Aceita
- **Data**: 2026-12-07
- **Referências**: research.md R-01 e R-10; ADR 0002

## Contexto

Com três builds autônomos (ADR 0002), cada um resolve o plugin do Kotlin com o próprio catálogo. O
Gradle não detecta divergência: duas versões do KGP carregam na mesma invocação sem aviso. No `wasmJs`
a divergência falha com "KLIB loader: Incompatible ABI version"; no JVM a diferença de um patch
compila e passa despercebida.

A versão adotada é Kotlin **2.4.21**: a mais recente suportada de forma declarada por Spring Boot
4.2.0, Compose Multiplatform 1.13.0, kotlinx.serialization 1.13.0 e detekt 2.0.0-alpha.7. Kotlin 2.5.0
não foi adotado por falta de suporte declarado do detekt e do Spring Boot.

## Decisão

- Cada build mantém o seu `gradle/libs.versions.toml`, declarando `kotlin` e `kotlinx-serialization`.
- `.github/scripts/check-version-alignment.sh` lê essas duas chaves nos três catálogos e falha se
  diferirem. É o primeiro passo dos três workflows e pode ser executado localmente.

## Consequências

- Uma atualização do Kotlin precisa tocar os três catálogos no mesmo commit; o CI recusa o contrário.
- Os catálogos continuam legíveis por IDE e por ferramentas de atualização.
- Gatilho para subir para 2.5: detekt com suporte declarado e um patch do Spring Boot gerenciando 2.5.

## Alternativas consideradas

- **Catálogo único na raiz injetado nos `settings.gradle.kts`**: zona cinzenta da documentação do
  Gradle, o TOML de cada build mentiria para IDE e bots, e todo contexto Docker precisaria do arquivo
  da raiz.
- **`from(files("../shared/gradle/libs.versions.toml"))`**: acopla os catálogos por inteiro.
- **Convention plugin ou plataforma publicada por `/shared`**: plataforma não alinha versão de
  plugin; convention plugin transforma `/shared` em provedor de lógica de build.
