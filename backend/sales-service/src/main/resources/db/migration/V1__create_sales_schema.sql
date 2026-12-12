-- Cajas, Turnos de Caja y Ventas POS (DTE SII Chile)
CREATE TABLE cash_registers (
    id              BIGSERIAL PRIMARY KEY,
    code            VARCHAR(30)  NOT NULL UNIQUE,
    name            VARCHAR(100) NOT NULL,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE cash_shifts (
    id               BIGSERIAL PRIMARY KEY,
    cash_register_id BIGINT         NOT NULL REFERENCES cash_registers(id),
    user_id          BIGINT         NOT NULL,
    opened_at        TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    closed_at        TIMESTAMPTZ,
    opening_amount   NUMERIC(12, 2) NOT NULL DEFAULT 0,
    closing_amount   NUMERIC(12, 2),
    expected_amount  NUMERIC(12, 2),
    status           VARCHAR(20)    NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED'))
);

CREATE INDEX idx_cash_shifts_user_status ON cash_shifts (user_id, status);

CREATE TABLE sales (
    id              BIGSERIAL PRIMARY KEY,
    cash_shift_id   BIGINT         NOT NULL REFERENCES cash_shifts(id),
    user_id         BIGINT         NOT NULL,
    sale_number     VARCHAR(50)    NOT NULL UNIQUE,
    subtotal_net    NUMERIC(12, 2) NOT NULL DEFAULT 0,
    tax_total       NUMERIC(12, 2) NOT NULL DEFAULT 0,
    total_amount    NUMERIC(12, 2) NOT NULL DEFAULT 0,
    payment_method  VARCHAR(30)    NOT NULL CHECK (payment_method IN ('CASH', 'DEBIT', 'CREDIT', 'TRANSFER', 'MIXED')),
    sii_dte_type    INTEGER,
    sii_folio       BIGINT,
    sii_track_id    VARCHAR(100),
    sii_status      VARCHAR(30)    NOT NULL DEFAULT 'PENDING'
                    CHECK (sii_status IN ('PENDING', 'GENERATED', 'SENT', 'ACCEPTED', 'REJECTED', 'NOT_APPLICABLE')),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_sales_sii_folio ON sales (sii_dte_type, sii_folio);
CREATE INDEX idx_sales_user_id ON sales (user_id);

CREATE TABLE sale_items (
    id                BIGSERIAL PRIMARY KEY,
    sale_id           BIGINT         NOT NULL REFERENCES sales(id) ON DELETE CASCADE,
    product_id        BIGINT         NOT NULL,
    barcode_scanned   VARCHAR(64),
    product_name      VARCHAR(200)   NOT NULL,
    unit_type         VARCHAR(20)    NOT NULL CHECK (unit_type IN ('UNIT', 'WEIGHT')),
    quantity          NUMERIC(12, 3) NOT NULL CHECK (quantity > 0),
    conversion_factor NUMERIC(10, 3) NOT NULL DEFAULT 1.000,
    unit_price        NUMERIC(12, 2) NOT NULL,
    discount_amount   NUMERIC(12, 2) NOT NULL DEFAULT 0,
    tax_amount        NUMERIC(12, 2) NOT NULL DEFAULT 0,
    line_total        NUMERIC(12, 2) NOT NULL
);

CREATE INDEX idx_sale_items_sale_id ON sale_items (sale_id);
