# 0006. detekt em versão alpha

- **Status**: Aceita
- **Data**: 2026-12-07
- **Referências**: research.md R-04; plan.md, Complexity Tracking

## Contexto

O padrão de código exige ktlint e detekt nos três builds, obrigatórios no CI, e a regra do projeto é
usar só versões estáveis. O detekt estável (1.23.8) foi construído para Kotlin 2.0.21 e JDK 21, não é
mais mantido e tem relatos de falha em JDK 25. A série 2.0 alpha é a única que declara suporte a
Kotlin 2.4.21, Gradle 9 e JDK 25.

## Decisão

Usar **detekt `2.0.0-alpha.7`** (plugin `dev.detekt`), com `allRules = false`, configuração versionada
em cada build e regras de nomenclatura ativas. É a **única exceção** à regra de versões estáveis.
ktlint 1.8.0 (plugin `org.jlleitschuh.gradle.ktlint` 14.2.0) segue estável.

## Consequências

- O detekt é ferramenta de build e não entra no artefato de produção; o risco fica restrito ao CI.
- Em source sets `wasmJs` o detekt analisa sem type resolution.
- Gatilho de revisão: a primeira versão estável da série 2.x com suporte à toolchain do projeto.

## Alternativas consideradas

- **Somente ktlint**: estável, mas descumpre a decisão de usar detekt.
- **detekt 1.23.8 em toolchain JDK 21 sem type resolution**: não verificado e sem manutenção.
