-- Método de pago de cada venta: CASH (efectivo), TRANSFER (transferencia) o CARD (tarjeta).
-- Las ventas antiguas quedan sin dato.
ALTER TABLE sales ADD COLUMN payment_method VARCHAR(20);
