-- Impuestos oficiales SII Chile
INSERT INTO taxes (sii_code, name, rate, description) VALUES
    ('14',  'IVA 19%',   19.00, 'Impuesto al Valor Agregado tasa general'),
    ('27',  'ILA 10%',   10.00, 'Bebidas analcohólicas, aguas minerales y energéticas (bajo azúcar)'),
    ('271', 'ILA 18%',   18.00, 'Bebidas analcohólicas con elevado contenido de azúcares'),
    ('24',  'ILA 20.5%', 20.50, 'Vinos, chichas, sidras, cervezas y otras bebidas alcohólicas'),
    ('25',  'ILA 31.5%', 31.50, 'Licores, piscos, whisky, aguardientes y destilados'),
    ('0',   'Exento',     0.00, 'Operación o producto exento de IVA')
ON CONFLICT (sii_code) DO NOTHING;

-- Categorías iniciales
INSERT INTO categories (name, description) VALUES
    ('Bebidas y Jugos', 'Bebidas gaseosas, aguas y jugos'),
    ('Panadería',       'Pan fresco y productos de panadería a granel'),
    ('Abarrotes',       'Productos de despensa y consumo diario')
ON CONFLICT (name) DO NOTHING;

-- Producto 1: Bebida con código unitario y Pack 6
INSERT INTO products (category_id, sku, plu_code, name, description, unit_type, cost_price, sale_price, stock_quantity, min_stock)
VALUES (
    (SELECT id FROM categories WHERE name = 'Bebidas y Jugos'),
    'BEB-COLA-350',
    NULL,
    'Bebida Cola Lata 350ml',
    'Bebida gaseosa sabor cola formato lata 350ml',
    'UNIT',
    650.00,
    1000.00,
    120.000,
    24.000
) ON CONFLICT (sku) DO NOTHING;

INSERT INTO product_taxes (product_id, tax_id)
SELECT p.id, t.id
FROM products p
JOIN taxes t ON t.sii_code IN ('14', '271')
WHERE p.sku = 'BEB-COLA-350'
ON CONFLICT DO NOTHING;

INSERT INTO product_barcodes (product_id, barcode, pack_name, conversion_factor, override_sale_price, is_primary)
VALUES
    ((SELECT id FROM products WHERE sku = 'BEB-COLA-350'), '7801610001011', 'Unidad 350ml', 1.000, NULL,    TRUE),
    ((SELECT id FROM products WHERE sku = 'BEB-COLA-350'), '7801610001066', 'Pack 6 Latas', 6.000, 5400.00, FALSE)
ON CONFLICT (barcode) DO NOTHING;

INSERT INTO inventory_batches (product_id, batch_number, expiration_date, initial_quantity, current_quantity, cost_price)
VALUES (
    (SELECT id FROM products WHERE sku = 'BEB-COLA-350'),
    'LOTE-2026-001',
    '2027-06-30',
    120.000,
    120.000,
    650.00
) ON CONFLICT (product_id, batch_number) DO NOTHING;

-- Producto 2: Pan Marraqueta a granel con PLU 101
INSERT INTO products (category_id, sku, plu_code, name, description, unit_type, cost_price, sale_price, stock_quantity, min_stock)
VALUES (
    (SELECT id FROM categories WHERE name = 'Panadería'),
    'PAN-MARRAQ-KG',
    '101',
    'Pan Marraqueta',
    'Pan marraqueta fresco venta a granel por kilogramo',
    'WEIGHT',
    1200.00,
    2190.00,
    45.500,
    10.000
) ON CONFLICT (sku) DO NOTHING;

INSERT INTO product_taxes (product_id, tax_id)
SELECT p.id, t.id
FROM products p
JOIN taxes t ON t.sii_code = '14'
WHERE p.plu_code = '101'
ON CONFLICT DO NOTHING;
