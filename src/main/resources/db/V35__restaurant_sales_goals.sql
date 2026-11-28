-- V35 — Metas de venta diarias por restaurante (antes hardcodeadas en el panel, OrdersPage).
--
-- Una fila por (restaurante, día de la semana). day_of_week usa la convención de JavaScript
-- Date.getDay(): 0 = domingo … 6 = sábado. goal_amount = 0 significa "cerrado" ese día.
-- Si no hay fila para un día, ese día no tiene meta y el panel no muestra el recuadro.

CREATE TABLE IF NOT EXISTS restaurant_sales_goals (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurant_id BIGINT NOT NULL,
    day_of_week INT NOT NULL,
    goal_amount DECIMAL(10,2) NOT NULL,
    CONSTRAINT fk_sales_goals_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants(id),
    CONSTRAINT uq_sales_goals_restaurant_day UNIQUE (restaurant_id, day_of_week),
    CONSTRAINT chk_sales_goals_day CHECK (day_of_week BETWEEN 0 AND 6),
    CONSTRAINT chk_sales_goals_amount CHECK (goal_amount >= 0)
);

-- Conserva los valores que estaban hardcodeados, solo para los restaurantes del tenant
-- original (NortCali, el primero). Los demás negocios empiezan sin metas.
INSERT INTO restaurant_sales_goals (restaurant_id, day_of_week, goal_amount)
SELECT r.id, g.day_of_week, g.goal_amount
FROM restaurants r
JOIN (
    SELECT 0 AS day_of_week, 4000.00 AS goal_amount UNION ALL  -- domingo
    SELECT 1, 0.00    UNION ALL                                -- lunes (cerrado)
    SELECT 2, 2000.00 UNION ALL                                -- martes
    SELECT 3, 2000.00 UNION ALL                                -- miércoles
    SELECT 4, 2500.00 UNION ALL                                -- jueves
    SELECT 5, 3000.00 UNION ALL                                -- viernes
    SELECT 6, 4000.00                                          -- sábado
) g
WHERE r.tenant_id = (SELECT id FROM tenants ORDER BY id LIMIT 1)
  AND NOT EXISTS (SELECT 1 FROM restaurant_sales_goals x WHERE x.restaurant_id = r.id);
