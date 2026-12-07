# 0004. Portão de cotação ao vivo (`LiveQuoteGate`)

- **Status**: Aceita
- **Data**: 2026-12-07
- **Referências**: FR-017 a FR-021, FR-031; research.md R-12; plan.md, "Cotação" e Complexity Tracking

## Contexto

Compra e venda devem usar uma cotação obtida **durante** a operação, nunca uma armazenada antes
(FR-021, FR-031). A fonte (`GET /tickers` do Mercado Bitcoin) aceita 1 requisição por segundo. Com
1.000 clientes, uma chamada por operação estoura o limite já no cenário mais leve (cerca de 1,7
operações por segundo).

## Decisão

Toda consulta ao vivo passa por um portão no adaptador da fonte:

1. **Voo compartilhado estrito**: operações que chegam embarcam no próximo voo, isto é, numa chamada
   à fonte iniciada depois da chegada delas. Todas as operações do mesmo voo recebem a mesma resposta.
   Nada é lido de armazenamento.
2. **Cadência entre réplicas**: um voo só decola após obter a vaga do segundo corrente no Redis
   (`SET quote:live:slot <id> NX PX 1000`). Sem Redis, cai para cadência local de 1 chamada por
   segundo por réplica e registra aviso.

Espera máxima de 3 s (configurável); estourada, `QUOTE_UNAVAILABLE`. Após 403 ou 429 da fonte, as
chamadas ficam suspensas por 10 s. A cotação é obtida antes de travar a conta; já com a conta
travada, o caso de uso recusa com `QUOTE_UNAVAILABLE` a cotação recebida há mais de 5 s.

As telas (cotação atual, posição) usam cache de 30 s no Redis (`quote:current`) e, com a fonte
fora do ar, a última cotação conhecida (`quote:last-known`) com `stale = true`.

## Consequências

- A vazão de compra e venda deixa de depender do limite da fonte.
- Cada operação espera, no pior caso, a próxima vaga mais a latência da fonte.
- A vaga é um quarto uso do Redis; ela guarda quem pode chamar a fonte, nunca um preço.
- Com a fonte fora do ar, 100% das compras e vendas são recusadas (SC-006), coberto por
  `QuoteSourceDownTest`.

## Alternativas consideradas

- **Uma chamada por operação**: estoura o limite da fonte.
- **Voo compartilhado sem a regra estrita**: quem chega no meio de um voo receberia resposta de
  chamada iniciada antes da sua operação.
- **WebSocket ou micro-cache de menos de 1 s**: escalam melhor, mas são cotação recebida antes da
  operação; violam a spec como escrita. Se a spec for revista, o WebSocket com limite de frescor é a
  opção mais simples.
- **Cadência só local**: exige reconfigurar a cada mudança no número de réplicas.
