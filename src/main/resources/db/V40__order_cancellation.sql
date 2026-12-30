-- V40 — Las órdenes ya no se borran: se cancelan con motivo y queda registrado quién lo hizo.
--
-- cancel_reason y cancelled_at ya existían desde el esquema original (sin uso hasta ahora);
-- solo falta quién canceló. NULL = no cancelada, o cancelada antes de esta regla.
-- Antes de aplicar, confirmar que existen: SHOW COLUMNS FROM orders LIKE 'cancel%';
--
-- Solo agrega una columna: la versión anterior de la API sigue funcionando con ella.

ALTER TABLE orders
    ADD COLUMN cancelled_by BIGINT NULL AFTER cancel_reason,
    ADD CONSTRAINT fk_orders_cancelled_by FOREIGN KEY (cancelled_by) REFERENCES employees (id);
