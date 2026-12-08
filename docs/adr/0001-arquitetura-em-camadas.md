# 0001. Arquitetura em camadas com módulos Gradle por camada

- **Status**: Aceita
- **Data**: 2026-12-07
- **Referências**: Constitution, princípios I, II e III; plan.md, "Arquitetura do backend"

## Contexto

A Constitution exige camadas com dependência em um só sentido, regra de negócio isolada e erros
previsíveis como valores. Convenção de pacotes não impede que um `import` atravesse uma camada; a
violação só apareceria na revisão.

## Decisão

O backend é dividido em módulos Gradle, um por camada, no estilo Clean Architecture + Hexagonal +
DDD:

```text
bootstrap ──▶ api ──────────────┐
    │                           ▼
    ├───────▶ infrastructure ─▶ application ─▶ domain
```

- `domain`: Kotlin puro. Value objects (`Money`, `BitcoinAmount`, `BitcoinPrice`), agregados e toda
  regra de negócio: conversão, arredondamento, FIFO, reinvestimento e avaliação da posição.
- `application`: casos de uso e portas, sem framework. Cada caso de uso retorna `Outcome<T, E>` com
  `E` selado.
- `infrastructure`: adaptadores (JPA, Redis, Kafka, SMTP, fonte de cotação). Converte toda exceção
  da tecnologia em `Outcome` na fronteira.
- `api`: borda HTTP, validação de formato e o único `ErrorResponseMapper`.
- `bootstrap`: único módulo que conhece todos; composição e configuração.

`domain` e `application` aplicam só o plugin Kotlin JVM: a ausência de Spring, JPA, Jakarta e
`/shared` no classpath é o que garante a regra. `api` e `infrastructure` não dependem uma da outra.
Entidades JPA são separadas das entidades de domínio.

## Consequências

- Uma dependência proibida não compila; a regra é verificada pelo build, não pela revisão.
- Regras de negócio são testadas com testes unitários puros, sem contêiner.
- Há mapeamento entre entidades JPA e de domínio, e cada adaptador precisa converter as falhas da
  sua tecnologia em `Outcome`.
- O frontend não estima quantidades nem valores: mostra o que a API devolve.

## Alternativas consideradas

- **Um único módulo com pacotes por camada**: mais simples, mas a regra de dependência dependeria de
  disciplina ou de ferramenta extra (ArchUnit).
- **Entidades de domínio anotadas com JPA**: o domínio passaria a depender da infraestrutura e a
  expor estado mutável, construtor sem argumentos e classes abertas.
