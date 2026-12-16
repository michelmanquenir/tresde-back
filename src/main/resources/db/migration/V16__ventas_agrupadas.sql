-- Venta con varios productos: cada producto sigue siendo una fila (stock, estadísticas y cuadraturas),
-- y order_id las une para mostrarlas y anularlas como una sola venta. Las ventas antiguas quedan sin dato.
ALTER TABLE sales ADD COLUMN order_id VARCHAR(36);
CREATE INDEX idx_sales_order_id ON sales (order_id);
