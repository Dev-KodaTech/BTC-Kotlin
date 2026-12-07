-- Histórico de cotações (data-model.md seções 2.6 e 3; FR-044 a FR-047). Global, sem customer_id.
CREATE TABLE quote_history_point (
    -- Chave: um único ponto por marca, mesmo com várias réplicas coletando (INSERT ... ON CONFLICT DO NOTHING).
    mark_at     TIMESTAMPTZ   PRIMARY KEY,
    buy_price   NUMERIC(19,2) NOT NULL,
    sell_price  NUMERIC(19,2) NOT NULL,
    quoted_at   TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_quote_history_point_buy_price_positive CHECK (buy_price > 0),
    CONSTRAINT ck_quote_history_point_sell_not_below_buy CHECK (sell_price >= buy_price),
    -- Marca de 10 minutos: múltiplo exato de 600 s na época Unix, sem frações. Equivale à marca em
    -- America/Sao_Paulo porque o offset do fuso é de horas inteiras; independe do TimeZone da sessão.
    CONSTRAINT ck_quote_history_point_ten_minute_mark CHECK (MOD(EXTRACT(EPOCH FROM mark_at), 600) = 0)
);
