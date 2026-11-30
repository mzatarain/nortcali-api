-- V36 — order_status_history.employee_id pasa a aceptar NULL.
--
-- El cierre automático de fin de día (EndOfDayScheduler → closeDayAutomatically) registra el
-- cambio de estado con employee = NULL para identificar al sistema. V2 declaraba la columna
-- como NULL, pero en las bases reales (local y RDS) quedó NOT NULL, así que el INSERT fallaba y
-- el cierre hacía rollback, con lo que las órdenes abiertas no se cerraban. Los tests no lo
-- detectaban porque H2 crea el esquema desde la entidad (nullable). La FK
-- fk_history_employee se conserva.

ALTER TABLE order_status_history MODIFY employee_id BIGINT NULL;
