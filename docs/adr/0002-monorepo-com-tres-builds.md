# 0002. Monorepo com três builds Gradle autônomos

- **Status**: Aceita
- **Data**: 2026-12-07
- **Referências**: plan.md, "Structure Decision" e Complexity Tracking; research.md R-10

## Contexto

Backend (Spring, JVM) e frontend (Compose Multiplatform, Wasm/Node) têm toolchains, ciclos e
pipelines diferentes. Os dois precisam dos mesmos contratos, validações de formato e formatação pt-BR,
sem publicar uma biblioteca a cada mudança de contrato.

## Decisão

Um repositório com três builds Gradle independentes na raiz: `backend/`, `frontend/` e `shared/`.
Cada um tem `gradlew`, `settings.gradle.kts`, catálogo de versões e configuração de lint próprios. Não
há `settings.gradle.kts` na raiz.

- `backend` e `frontend` declaram `includeBuild("../shared")` e dependem da coordenada
  `com.bitcoins:shared`, substituída automaticamente pelo build incluído.
- Os Dockerfiles usam a própria pasta como contexto e recebem `/shared` como contexto nomeado
  (`additional_contexts` no compose, `--build-context shared=./shared` / `build-contexts` no CI).
- Um workflow do GitHub Actions por pasta, com filtro de caminhos; mudança em `shared/` dispara os
  três.

## Consequências

- Uma mudança no frontend não compila nem testa o backend, e vice-versa.
- `/shared` é consumido sem publicação; uma mudança de contrato quebra os dois lados no mesmo commit.
- Cada build resolve os próprios plugins: versões que precisam ser iguais (Kotlin,
  kotlinx.serialization) exigem verificação explícita (ADR 0005).
- Duas composições que incluem o mesmo `/shared` não devem rodar em paralelo no mesmo checkout.

## Alternativas consideradas

- **Um build multi-projeto**: todo pipeline configuraria Spring e Compose juntos, com versões de
  plugins acopladas.
- **Repositórios separados**: exigiria publicar `/shared` a cada mudança de contrato.
