-- Chaves de idempotência de depósito, compra e venda (FR-055; data-model.md seções 2.9 e 3).
-- Gravadas na transação da operação efetivada; expurgadas após 24 horas.
CREATE TABLE idempotency_key (
    customer_id      UUID          NOT NULL REFERENCES customer (id),
    idempotency_key  UUID          NOT NULL,
    operation_type   VARCHAR(8)    NOT NULL,
    amount           NUMERIC(19,2) NOT NULL,
    operation_id     UUID          NOT NULL,
    response         TEXT          NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL,
    CONSTRAINT idempotency_key_pk PRIMARY KEY (customer_id, idempotency_key),
    CONSTRAINT idempotency_key_operation_type_check CHECK (operation_type IN ('DEPOSIT', 'PURCHASE', 'SALE')),
    CONSTRAINT idempotency_key_amount_check CHECK (amount > 0)
);

CREATE INDEX idempotency_key_created_at_idx ON idempotency_key (created_at);
