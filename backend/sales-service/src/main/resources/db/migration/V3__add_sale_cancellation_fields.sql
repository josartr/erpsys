-- Estado de venta y trazabilidad de anulación con Nota de Crédito (DTE 61)
ALTER TABLE sales
    ADD COLUMN status               VARCHAR(20)  NOT NULL DEFAULT 'COMPLETED'
                                    CHECK (status IN ('COMPLETED', 'CANCELLED')),
    ADD COLUMN cancelled_at         TIMESTAMPTZ,
    ADD COLUMN cancelled_by         BIGINT,
    ADD COLUMN cancellation_reason  VARCHAR(255),
    ADD COLUMN credit_note_folio    BIGINT,
    ADD COLUMN credit_note_track_id VARCHAR(100),
    ADD COLUMN credit_note_status   VARCHAR(30);

CREATE INDEX idx_sales_status ON sales (status);
