# 0007. Termos de uso da fonte de cotação (risco aceito)

- **Status**: Aceita
- **Data**: 2026-12-07
- **Referências**: research.md R-12 e R-13

## Contexto

A fonte de cotação é a API pública do Mercado Bitcoin. Os termos
(https://www.mercadobitcoin.com.br/politicas-termo-api) concedem licença gratuita, limitada e
revogável, e vedam "usá-la para a prestação de serviços comerciais" e "desenvolver um produto ou
serviço que entre em concorrência com produtos ou serviços oferecidos pelo Mercado Bitcoin". A API é
fornecida sem garantia e pode ser limitada, suspensa ou cobrada sem aviso. A API fica atrás do
Cloudflare e recusa com 403 clientes sem `User-Agent` aceito.

## Decisão

Manter o Mercado Bitcoin como fonte e registrar o risco. A plataforma não movimenta dinheiro real, o
que reduz o risco prático. **Antes de qualquer uso comercial é necessário obter autorização por
escrito ou trocar de fonte.** Testes de carga usam sempre o simulador `quote-stub`, nunca a API real.

## Consequências

- A fonte fica atrás da porta `QuoteProvider`: trocá-la exige um novo adaptador em
  `infrastructure`, sem tocar em `domain`, `application`, `api` ou `frontend`.
- O `User-Agent` é configurável (`QUOTE_SOURCE_USER_AGENT`).
- Se a fonte for suspensa, compra e venda ficam indisponíveis (SC-006) e as telas mostram a última
  cotação conhecida como defasada.
- Esta leitura dos termos não é parecer jurídico.

## Alternativas consideradas

- **Outra fonte pública de BTC-BRL com bid e ask**: não avaliada, pois a fonte foi definida na
  entrada do plano.
- **Pedir autorização e aumento de limite ao Mercado Bitcoin** (trade.support@mercadobitcoin.com.br):
  recomendável, mas não pode ser pré-requisito do projeto de estudo.
