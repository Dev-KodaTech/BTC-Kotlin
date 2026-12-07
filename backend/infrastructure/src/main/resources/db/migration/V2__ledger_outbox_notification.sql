-- Extrato, outbox de notificações e registro de falhas de envio (data-model.md seção 3).

-- Extrato imutável: o repositório só insere e lê (data-model.md seção 2.5). As chaves estrangeiras
-- de investment_id e source_investment_id para investment entram com a tabela investment (V3).
CREATE TABLE ledger_entry (
    id                   UUID          PRIMARY KEY,
    sequence             BIGINT        GENERATED ALWAYS AS IDENTITY,
    customer_id          UUID          NOT NULL,
    operation_id         UUID          NOT NULL,
    type                 VARCHAR(12)   NOT NULL,
    occurred_at          TIMESTAMPTZ   NOT NULL,
    brl_amount           NUMERIC(19,2) NOT NULL,
    btc_quantity         NUMERIC(18,8),
    price                NUMERIC(19,2),
    investment_id        UUID,
    source_investment_id UUID,
    CONSTRAINT uq_ledger_entry_sequence UNIQUE (sequence),
    CONSTRAINT fk_ledger_entry_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    CONSTRAINT ck_ledger_entry_type CHECK (type IN ('DEPOSIT', 'PURCHASE', 'REDEMPTION', 'REINVESTMENT')),
    CONSTRAINT ck_ledger_entry_brl_amount_not_negative CHECK (brl_amount >= 0),
    -- Quantidade, preço e investimento: ausentes somente no depósito.
    CONSTRAINT ck_ledger_entry_bitcoin_fields CHECK (
        (type = 'DEPOSIT') = (btc_quantity IS NULL)
        AND (type = 'DEPOSIT') = (price IS NULL)
        AND (type = 'DEPOSIT') = (investment_id IS NULL)
    ),
    -- Investimento de origem: presente somente no reinvestimento.
    CONSTRAINT ck_ledger_entry_source_investment CHECK ((type = 'REINVESTMENT') = (source_investment_id IS NOT NULL)),
    CONSTRAINT ck_ledger_entry_btc_quantity_positive CHECK (btc_quantity IS NULL OR btc_quantity > 0),
    CONSTRAINT ck_ledger_entry_price_positive CHECK (price IS NULL OR price > 0)
);

-- Extrato paginado do cliente: occurred_at DESC, sequence DESC.
CREATE INDEX ix_ledger_entry_statement ON ledger_entry (customer_id, occurred_at DESC, sequence DESC);

-- Volume do dia: a única consulta sem customer_id sobre dados de cliente (FR-010).
CREATE INDEX ix_ledger_entry_daily_volume ON ledger_entry (occurred_at) INCLUDE (type, btc_quantity)
    WHERE type IN ('PURCHASE', 'REDEMPTION');

-- Outbox: inserido na mesma transação da operação; publicado no Kafka pelo OutboxRelay.
CREATE TABLE outbox_event (
    id           UUID        PRIMARY KEY,
    sequence     BIGINT      GENERATED ALWAYS AS IDENTITY,
    customer_id  UUID        NOT NULL,
    operation_id UUID        NOT NULL,
    event_type   VARCHAR(24) NOT NULL,
    payload      TEXT        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    CONSTRAINT uq_outbox_event_sequence UNIQUE (sequence),
    CONSTRAINT fk_outbox_event_customer FOREIGN KEY (customer_id) REFERENCES customer (id)
);

-- Lotes do publicador, na ordem de gravação, só entre os ainda não publicados.
CREATE INDEX ix_outbox_event_unpublished ON outbox_event (sequence) WHERE published_at IS NULL;

-- Um registro por evento que não pôde ser entregue (FR-050); reentrega não duplica (ON CONFLICT).
CREATE TABLE notification_failure (
    event_id     UUID         PRIMARY KEY,
    operation_id UUID         NOT NULL,
    customer_id  UUID         NOT NULL,
    event_type   VARCHAR(24)  NOT NULL,
    reason       VARCHAR(500) NOT NULL,
    failed_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_notification_failure_customer FOREIGN KEY (customer_id) REFERENCES customer (id)
);
