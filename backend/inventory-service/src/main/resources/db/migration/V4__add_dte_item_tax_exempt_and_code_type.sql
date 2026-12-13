-- Agrega tipo de código de ítem (ej: EAN13, INT1) e indicador de exención SII (<IndExe>) en ítems de factura proveedor
ALTER TABLE supplier_invoice_items
    ADD COLUMN item_code_type VARCHAR(30),
    ADD COLUMN is_exempt      BOOLEAN NOT NULL DEFAULT FALSE;
