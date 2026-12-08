# 0003. Outbox no PostgreSQL e Kafka para notificações por email

- **Status**: Aceita
- **Data**: 2026-12-07
- **Referências**: FR-050, SC-008; plan.md, "Notificações" e Complexity Tracking; research.md R-14, R-16 (D-7, D-8)

## Contexto

Todo depósito, compra e venda gera uma notificação por email. Falha de email nunca pode desfazer
nem bloquear a operação, e toda operação confirmada precisa gerar uma tentativa de envio.

## Decisão

- A operação grava um `outbox_event` na **mesma transação** que altera saldo, investimentos e extrato.
- O `OutboxRelay`, agendado a cada 1 s em todas as réplicas, lê lotes com `FOR UPDATE SKIP LOCKED`,
  publica no tópico `notification.email.v1` e marca `published_at` após a confirmação do Kafka. Uma
  vez por dia remove os eventos publicados há mais de 7 dias.
- O `NotificationConsumer` monta o email em pt-BR e envia por SMTP (Mailpit local, Resend em
  produção). Após 3 tentativas com intervalo crescente, grava `notification_failure` com o
  `operationId` e segue.
- Entrega "pelo menos uma vez": em falha entre o envio e a confirmação, o email pode se repetir.
- A chave da mensagem é o `customerId`, de modo que os eventos de um cliente publicados por uma
  mesma réplica chegam ao consumidor na ordem em que foram publicados. **Entre réplicas a ordem não
  é garantida**: duas réplicas travam lotes disjuntos com `SKIP LOCKED` e publicam em paralelo, e um
  evento posterior de um cliente pode sair antes de um anterior. Isso é aceito porque os emails são
  informativos e independentes: cada um descreve uma única operação com a sua data e hora, e nenhum
  depende do anterior.

## Consequências

- O evento existe se, e somente se, a operação foi confirmada.
- Kafka ou SMTP fora do ar não afetam a resposta da operação; o evento fica pendente na outbox ou a
  falha fica registrada.
- Mais um componente de infraestrutura (Kafka) e um agendador por réplica.
- Com mais de uma réplica, o cliente pode receber os emails de duas operações próximas fora da ordem
  em que elas ocorreram. Garantir a ordem exigiria um único publicador (lock distribuído ou eleição
  de líder), o que o plano descarta por simplicidade (Constitution V).

## Alternativas consideradas

- **Enviar o email na requisição**: prende a resposta ao SMTP e perde a notificação se o processo
  cair após o commit.
- **Publicar no Kafka sem outbox**: banco e broker podem divergir, perdendo ou inventando eventos.
- **Deduplicação de emails**: exigiria mais um armazenamento; o email é informativo e traz a data e
  hora da operação.
