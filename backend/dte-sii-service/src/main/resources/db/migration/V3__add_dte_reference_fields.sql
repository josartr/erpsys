-- Campos de referencia SII para Notas de Crédito Electrónicas (DTE 61)
ALTER TABLE dte_documents
    ADD COLUMN ref_dte_type INTEGER,
    ADD COLUMN ref_folio    BIGINT,
    ADD COLUMN ref_date     DATE,
    ADD COLUMN ref_cod_ref  INTEGER,
    ADD COLUMN ref_reason   VARCHAR(255);

CREATE INDEX idx_dte_documents_reference ON dte_documents (ref_dte_type, ref_folio);
