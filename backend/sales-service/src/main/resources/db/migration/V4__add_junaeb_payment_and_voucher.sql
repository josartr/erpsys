-- Soporte de medio de pago JUNAEB (Beca BAES) y comprobante de transacción JUNAEB
ALTER TABLE sales
    DROP CONSTRAINT IF EXISTS sales_payment_method_check;

ALTER TABLE sales
    ADD CONSTRAINT sales_payment_method_check
    CHECK (payment_method IN ('CASH', 'DEBIT', 'CREDIT', 'TRANSFER', 'MIXED', 'JUNAEB'));

ALTER TABLE sales
    ADD COLUMN junaeb_voucher_code    VARCHAR(80),
    ADD COLUMN junaeb_provider        VARCHAR(40),
    ADD COLUMN junaeb_beneficiary_rut VARCHAR(20),
    ADD COLUMN junaeb_card_last4      VARCHAR(4);

CREATE INDEX idx_sales_junaeb_voucher ON sales (junaeb_voucher_code) WHERE junaeb_voucher_code IS NOT NULL;
