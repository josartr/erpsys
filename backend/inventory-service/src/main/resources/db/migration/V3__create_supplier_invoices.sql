-- Facturas XML de proveedores (DTE SII Tipo 33 / 34) importadas al inventario
CREATE TABLE supplier_invoices (
    id              BIGSERIAL PRIMARY KEY,
    supplier_rut    VARCHAR(20)    NOT NULL,
    supplier_name   VARCHAR(200)   NOT NULL,
    dte_type        INTEGER        NOT NULL DEFAULT 33,
    folio           BIGINT         NOT NULL,
    issue_date      DATE,
    net_amount      NUMERIC(14, 2) NOT NULL DEFAULT 0,
    tax_amount      NUMERIC(14, 2) NOT NULL DEFAULT 0,
    total_amount    NUMERIC(14, 2) NOT NULL DEFAULT 0,
    items_processed INTEGER        NOT NULL DEFAULT 0,
    imported_by     VARCHAR(150),
    imported_at     TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    UNIQUE (supplier_rut, dte_type, folio)
);

CREATE TABLE supplier_invoice_items (
    id              BIGSERIAL PRIMARY KEY,
    invoice_id      BIGINT         NOT NULL REFERENCES supplier_invoices(id) ON DELETE CASCADE,
    product_id      BIGINT         NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    item_code       VARCHAR(64),
    item_name       VARCHAR(200)   NOT NULL,
    quantity        NUMERIC(12, 3) NOT NULL CHECK (quantity > 0),
    unit_cost       NUMERIC(12, 2) NOT NULL CHECK (unit_cost >= 0),
    line_total      NUMERIC(14, 2) NOT NULL DEFAULT 0,
    action          VARCHAR(30)    NOT NULL CHECK (action IN ('UPDATED_STOCK', 'CREATED_PRODUCT'))
);

CREATE INDEX idx_supplier_invoices_rut ON supplier_invoices (supplier_rut);
CREATE INDEX idx_supplier_invoice_items_invoice ON supplier_invoice_items (invoice_id);
