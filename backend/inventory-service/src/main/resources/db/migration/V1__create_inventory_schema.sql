-- Extensiones PostgreSQL para búsqueda parcial rápida por nombre
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 1. Impuestos SII Chile (IVA / ILA / Exento)
CREATE TABLE taxes (
    id              BIGSERIAL PRIMARY KEY,
    sii_code        VARCHAR(10)   NOT NULL UNIQUE,
    name            VARCHAR(120)  NOT NULL,
    rate            NUMERIC(5, 2) NOT NULL CHECK (rate >= 0),
    description     TEXT,
    is_active       BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

-- 2. Categorías
CREATE TABLE categories (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(100) NOT NULL UNIQUE,
    description     TEXT,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- 3. Productos
CREATE TABLE products (
    id              BIGSERIAL PRIMARY KEY,
    category_id     BIGINT         REFERENCES categories(id) ON DELETE SET NULL,
    sku             VARCHAR(50)    UNIQUE,
    plu_code        VARCHAR(20)    UNIQUE,
    name            VARCHAR(200)   NOT NULL,
    description     TEXT,
    unit_type       VARCHAR(20)    NOT NULL CHECK (unit_type IN ('UNIT', 'WEIGHT')),
    cost_price      NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (cost_price >= 0),
    sale_price      NUMERIC(12, 2) NOT NULL CHECK (sale_price >= 0),
    stock_quantity  NUMERIC(12, 3) NOT NULL DEFAULT 0,
    min_stock       NUMERIC(12, 3) NOT NULL DEFAULT 0,
    is_active       BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_products_name_trgm ON products USING GIN (name gin_trgm_ops);
CREATE INDEX idx_products_plu_code ON products (plu_code) WHERE plu_code IS NOT NULL;

CREATE TABLE product_taxes (
    product_id      BIGINT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    tax_id          BIGINT NOT NULL REFERENCES taxes(id) ON DELETE RESTRICT,
    PRIMARY KEY (product_id, tax_id)
);

-- 4. Códigos de barras múltiples / Packs
CREATE TABLE product_barcodes (
    id                  BIGSERIAL PRIMARY KEY,
    product_id          BIGINT         NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    barcode             VARCHAR(64)    NOT NULL UNIQUE,
    pack_name           VARCHAR(100),
    conversion_factor   NUMERIC(10, 3) NOT NULL DEFAULT 1.000 CHECK (conversion_factor > 0),
    override_sale_price NUMERIC(12, 2) CHECK (override_sale_price IS NULL OR override_sale_price >= 0),
    is_primary          BOOLEAN        NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_product_barcodes_product_id ON product_barcodes (product_id);

-- 5. Lotes y fechas de vencimiento
CREATE TABLE inventory_batches (
    id                BIGSERIAL PRIMARY KEY,
    product_id        BIGINT         NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    batch_number      VARCHAR(100)   NOT NULL,
    expiration_date   DATE,
    initial_quantity  NUMERIC(12, 3) NOT NULL CHECK (initial_quantity >= 0),
    current_quantity  NUMERIC(12, 3) NOT NULL CHECK (current_quantity >= 0),
    cost_price        NUMERIC(12, 2) CHECK (cost_price IS NULL OR cost_price >= 0),
    received_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    UNIQUE (product_id, batch_number)
);

CREATE INDEX idx_inventory_batches_expiration ON inventory_batches (expiration_date);
