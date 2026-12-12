-- Seed inicial de usuarios por defecto (admin@minimarket.cl / admin123, cajero1@minimarket.cl / cajero123)
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO users (email, username, password_hash, full_name, role, active)
VALUES
    ('admin@minimarket.cl',   'admin',   crypt('admin123',  gen_salt('bf', 10)), 'Administrador Minimarket', 'ADMIN',   TRUE),
    ('cajero1@minimarket.cl', 'cajero1', crypt('cajero123', gen_salt('bf', 10)), 'Cajero Principal',         'CASHIER', TRUE)
ON CONFLICT (email) DO NOTHING;
