-- Identidade e conta (data-model.md seção 3). O email é gravado já normalizado em minúsculas, e a
-- unicidade é garantida aqui, inclusive em cadastros simultâneos (FR-002).
CREATE TABLE customer (
    id            UUID         PRIMARY KEY,
    name          VARCHAR(120) NOT NULL,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    registered_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_customer_email UNIQUE (email),
    CONSTRAINT ck_customer_email_normalized CHECK (email = lower(btrim(email)))
);

-- Conta do cliente: um para um com customer; ponto de serialização das operações (FR-052).
CREATE TABLE account (
    customer_id UUID          PRIMARY KEY,
    balance     NUMERIC(19,2) NOT NULL,
    CONSTRAINT fk_account_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    CONSTRAINT ck_account_balance_not_negative CHECK (balance >= 0)
);
