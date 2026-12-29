-- V38 — Borra el tenant de prueba 10 "Bar El Vagabundo" (prueba de pago real, cancelado 2026-12-29).
--
-- APLICADO en RDS el 2026-12-29 con COMMIT (23 filas; snapshot previo nortcali-pre-v38-20261229-1418).
-- En local no hace falta: el tenant 10 nunca existió ahí.
--
-- TERMINA EN ROLLBACK: tal cual está, es un ensayo y no guarda nada.
-- Para borrar de verdad (solo tras revisar el ensayo en RDS y con snapshot): cambiar el
-- ROLLBACK final por COMMIT.
--
-- Seguridad:
--   * El objetivo se resuelve por id, nombre, estado y cliente de Stripe. Si algo no coincide,
--     @t queda NULL y no se borra nada.
--   * Si el tenant tiene datos no contemplados (órdenes, platillos, caja…), las FK hacen fallar
--     el script; no usar `mysql --force`.
--   * En employee_restaurants, `restaurant_id` es el id del EMPLEADO y `restaurants_id` el del
--     restaurante (nombres heredados).

START TRANSACTION;

SET @t = (SELECT id FROM tenants
          WHERE id = 10 AND name = 'Bar El Vagabundo' AND status = 'cancelled'
            AND stripe_customer_id = 'cus_VoTD53PYKO7JFa');

-- Lo que se va a borrar
SELECT 'tenants' AS se_borra, COUNT(*) AS filas FROM tenants WHERE id = @t
UNION ALL SELECT 'restaurants', COUNT(*) FROM restaurants WHERE tenant_id = @t
UNION ALL SELECT 'employees', COUNT(*) FROM employees WHERE tenant_id = @t
UNION ALL SELECT 'employee_restaurants', COUNT(*) FROM employee_restaurants
  WHERE restaurant_id IN (SELECT id FROM employees WHERE tenant_id = @t)
     OR restaurants_id IN (SELECT id FROM restaurants WHERE tenant_id = @t)
UNION ALL SELECT 'sessions', COUNT(*) FROM sessions WHERE employee_id IN (SELECT id FROM employees WHERE tenant_id = @t)
UNION ALL SELECT 'password_reset_tokens', COUNT(*) FROM password_reset_tokens WHERE employee_id IN (SELECT id FROM employees WHERE tenant_id = @t)
UNION ALL SELECT 'impersonation_audit', COUNT(*) FROM impersonation_audit
  WHERE tenant_id = @t OR employee_id IN (SELECT id FROM employees WHERE tenant_id = @t)
UNION ALL SELECT 'legal_acceptances', COUNT(*) FROM legal_acceptances
  WHERE tenant_id = @t OR employee_id IN (SELECT id FROM employees WHERE tenant_id = @t)
UNION ALL SELECT 'menu_categories', COUNT(*) FROM menu_categories WHERE restaurant_id IN (SELECT id FROM restaurants WHERE tenant_id = @t)
UNION ALL SELECT 'sales_sources', COUNT(*) FROM sales_sources WHERE tenant_id = @t
UNION ALL SELECT 'units', COUNT(*) FROM units WHERE tenant_id = @t;

DELETE FROM sessions              WHERE employee_id IN (SELECT id FROM employees WHERE tenant_id = @t);
DELETE FROM password_reset_tokens WHERE employee_id IN (SELECT id FROM employees WHERE tenant_id = @t);
DELETE FROM impersonation_audit   WHERE tenant_id = @t OR employee_id IN (SELECT id FROM employees WHERE tenant_id = @t);
DELETE FROM legal_acceptances     WHERE tenant_id = @t OR employee_id IN (SELECT id FROM employees WHERE tenant_id = @t);
DELETE FROM employee_restaurants  WHERE restaurant_id  IN (SELECT id FROM employees WHERE tenant_id = @t)
                                     OR restaurants_id IN (SELECT id FROM restaurants WHERE tenant_id = @t);
DELETE FROM employees             WHERE tenant_id = @t;
DELETE FROM menu_categories       WHERE restaurant_id IN (SELECT id FROM restaurants WHERE tenant_id = @t);
DELETE FROM sales_sources         WHERE tenant_id = @t;
DELETE FROM units                 WHERE tenant_id = @t;
DELETE FROM restaurants           WHERE tenant_id = @t;
DELETE FROM tenants               WHERE id = @t;

-- Verificación: objetivo_encontrado = 1 y el resto 0
SELECT @t IS NOT NULL AS objetivo_encontrado,
       (SELECT COUNT(*) FROM tenants     WHERE id = 10)        AS tenants_restantes,
       (SELECT COUNT(*) FROM restaurants WHERE tenant_id = 10) AS restaurants_restantes,
       (SELECT COUNT(*) FROM employees   WHERE tenant_id = 10) AS employees_restantes;

ROLLBACK;
