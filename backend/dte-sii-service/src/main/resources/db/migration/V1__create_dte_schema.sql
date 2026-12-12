-- Rangos de folios autorizados CAF (Código de Autorización de Folios SII Chile)
CREATE TABLE caf_folios (
    id              BIGSERIAL PRIMARY KEY,
    dte_type        INTEGER      NOT NULL CHECK (dte_type IN (33, 39, 61)),
    range_start     BIGINT       NOT NULL CHECK (range_start > 0),
    range_end       BIGINT       NOT NULL CHECK (range_end >= range_start),
    current_folio   BIGINT       NOT NULL,
    environment     VARCHAR(20)  NOT NULL DEFAULT 'CERTIFICACION' CHECK (environment IN ('CERTIFICACION', 'PRODUCCION')),
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    loaded_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_caf_folios_type_active ON caf_folios (dte_type, active);

-- Documentos Tributarios Electrónicos emitidos (Boletas 39, Facturas 33, Notas de Crédito 61)
CREATE TABLE dte_documents (
    id                      BIGSERIAL PRIMARY KEY,
    sale_id                 BIGINT,
    dte_type                INTEGER        NOT NULL CHECK (dte_type IN (33, 39, 61)),
    folio                   BIGINT         NOT NULL,
    rut_emisor              VARCHAR(20)    NOT NULL,
    rut_receptor            VARCHAR(20)    NOT NULL,
    razon_social_receptor   VARCHAR(200)   NOT NULL,
    monto_neto              NUMERIC(14, 2) NOT NULL DEFAULT 0,
    monto_iva               NUMERIC(14, 2) NOT NULL DEFAULT 0,
    monto_total             NUMERIC(14, 2) NOT NULL DEFAULT 0,
    sii_track_id            VARCHAR(100),
    sii_status              VARCHAR(30)    NOT NULL DEFAULT 'GENERATED'
                            CHECK (sii_status IN ('PENDING', 'GENERATED', 'SENT', 'ACCEPTED', 'REJECTED')),
    sii_glosa               VARCHAR(255),
    xml_content             TEXT           NOT NULL,
    ted_xml                 TEXT,
    emitted_by              VARCHAR(150),
    emitted_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    UNIQUE (dte_type, folio)
);

CREATE INDEX idx_dte_documents_sale_id ON dte_documents (sale_id);
CREATE INDEX idx_dte_documents_status ON dte_documents (sii_status);
