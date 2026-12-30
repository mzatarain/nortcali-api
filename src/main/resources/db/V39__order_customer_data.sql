-- V39 — Captura obligatoria del cliente al crear una orden.
--
-- customer_data_status: 'complete' (cliente con teléfono) | 'pending_phone' (llamada: colgó antes de
--   dar el teléfono; se pide al entregar) | 'declined' (no quiso dar sus datos) | 'not_required'
--   (Uber Eats, Rappi, DiDi). NULL = orden anterior a esta regla.
-- customer_reference: nombre o referencia para identificar la orden cuando no hay cliente.
-- phone_was_pending: 1 si la orden nació sin teléfono; no se borra al completarla (reporte por empleado).
--
-- Solo agrega columnas: la versión anterior de la API sigue funcionando con ellas.

ALTER TABLE orders
    ADD COLUMN customer_data_status VARCHAR(20) NULL,
    ADD COLUMN customer_reference   VARCHAR(80) NULL,
    ADD COLUMN phone_was_pending    TINYINT(1)  NOT NULL DEFAULT 0;
