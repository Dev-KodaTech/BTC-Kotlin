-- Investimentos do cliente (data-model.md seções 2.3 e 3).
CREATE TABLE investment (
    id                   UUID          PRIMARY KEY,
    sequence             BIGINT        GENERATED ALWAYS AS IDENTITY,
    customer_id          UUID          NOT NULL,
    purchased_at         TIMESTAMPTZ   NOT NULL,
    invested_amount      NUMERIC(19,2) NOT NULL,
    purchase_price       NUMERIC(19,2) NOT NULL,
    quantity             NUMERIC(18,8) NOT NULL,
    status               VARCHAR(12)   NOT NULL,
    origin               VARCHAR(12)   NOT NULL,
    source_investment_id UUID,
    created_at           TIMESTAMPTZ   NOT NULL,
    liquidated_at        TIMESTAMPTZ,
    CONSTRAINT uq_investment_sequence UNIQUE (sequence),
    CONSTRAINT fk_investment_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    CONSTRAINT fk_investment_source FOREIGN KEY (source_investment_id) REFERENCES investment (id),
    CONSTRAINT ck_investment_invested_amount_not_negative CHECK (invested_amount >= 0),
    CONSTRAINT ck_investment_purchase_price_positive CHECK (purchase_price > 0),
    CONSTRAINT ck_investment_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_investment_status CHECK (status IN ('OPEN', 'LIQUIDATED')),
    CONSTRAINT ck_investment_origin CHECK (origin IN ('PURCHASE', 'REINVESTMENT')),
    -- Investimento de origem: presente se, e somente se, é reinvestimento.
    CONSTRAINT ck_investment_source CHECK ((origin = 'REINVESTMENT') = (source_investment_id IS NOT NULL)),
    -- Data de liquidação: presente se, e somente se, está liquidado.
    CONSTRAINT ck_investment_liquidated_at CHECK ((status = 'LIQUIDATED') = (liquidated_at IS NOT NULL))
);

-- Posição e liquidação FIFO: só os abertos, em purchased_at, sequence.
CREATE INDEX ix_investment_open_fifo ON investment (customer_id, purchased_at, sequence) WHERE status = 'OPEN';

-- Chaves estrangeiras do extrato adiadas na V2, que veio antes desta tabela.
ALTER TABLE ledger_entry
    ADD CONSTRAINT fk_ledger_entry_investment FOREIGN KEY (investment_id) REFERENCES investment (id),
    ADD CONSTRAINT fk_ledger_entry_source_investment FOREIGN KEY (source_investment_id) REFERENCES investment (id);
