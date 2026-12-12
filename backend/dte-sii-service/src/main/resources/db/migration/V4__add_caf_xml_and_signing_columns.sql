-- Soporte para archivo CAF .xml oficial del SII y firma digital XMLDSig (.pfx/.p12)
ALTER TABLE caf_folios
    ADD COLUMN rut_emisor         VARCHAR(20),
    ADD COLUMN authorization_date DATE,
    ADD COLUMN caf_xml            TEXT,
    ADD COLUMN private_key_pem    TEXT,
    ADD COLUMN has_caf_xml        BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE dte_documents
    ADD COLUMN signed             BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN envio_dte_xml      TEXT;
