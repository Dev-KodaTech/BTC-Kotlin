# Registros de decisões de arquitetura (ADRs)

Cada ADR registra uma decisão, o contexto que a motivou e suas consequências. A pesquisa completa
está em [specs/001-bitcoin-investment-platform/research.md](../../specs/001-bitcoin-investment-platform/research.md)
e a justificativa de complexidade em [plan.md](../../specs/001-bitcoin-investment-platform/plan.md).

| ADR | Decisão | Status |
|---|---|---|
| [0001](0001-arquitetura-em-camadas.md) | Arquitetura em camadas com módulos Gradle por camada | Aceita |
| [0002](0002-monorepo-com-tres-builds.md) | Monorepo com três builds Gradle autônomos | Aceita |
| [0003](0003-outbox-e-kafka-para-notificacoes.md) | Outbox no PostgreSQL e Kafka para notificações por email | Aceita |
| [0004](0004-portao-de-cotacao-ao-vivo.md) | Portão de cotação ao vivo (`LiveQuoteGate`) | Aceita |
| [0005](0005-alinhamento-da-versao-do-kotlin.md) | Alinhamento da versão do Kotlin entre os três builds | Aceita |
| [0006](0006-detekt-em-versao-alpha.md) | detekt em versão alpha | Aceita |
| [0007](0007-termos-de-uso-da-fonte-de-cotacao.md) | Termos de uso da fonte de cotação (risco aceito) | Aceita |

Novo ADR: copie o formato (Status, Contexto, Decisão, Consequências, Alternativas consideradas) com
o próximo número. Um ADR aceito não é editado; uma decisão nova o substitui e o marca como
"Substituída por".
