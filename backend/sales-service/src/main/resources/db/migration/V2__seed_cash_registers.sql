-- Cajas iniciales del Minimarket
INSERT INTO cash_registers (code, name, is_active) VALUES
    ('CAJA-01', 'Caja Principal', TRUE),
    ('CAJA-02', 'Caja Rápida',    TRUE)
ON CONFLICT (code) DO NOTHING;
