-- V41 — Nota por platillo: "mitad pepperoni" va en esa pizza y no en la orden completa.
--
-- orders.notes se conserva para lo que aplica a toda la orden.
-- Solo agrega una columna: la versión anterior de la API sigue funcionando con ella.

ALTER TABLE order_items
    ADD COLUMN notes VARCHAR(255) NULL AFTER group_label;
