-- V43 — Compras de insumos: qué se compró, dónde y cuánto costó cada renglón.
--
-- Registrar una compra también suma existencias, actualiza supplies.unit_cost y (opcional) crea el gasto.
-- Solo agrega tablas: la versión anterior de la API sigue funcionando con ellas.

CREATE TABLE supply_purchases (
    id            BIGINT         NOT NULL AUTO_INCREMENT,
    restaurant_id BIGINT         NOT NULL,
    purchase_date DATE           NOT NULL,
    place         VARCHAR(100)   NOT NULL,
    total         DECIMAL(10,2)  NOT NULL,
    expense_id    BIGINT         NULL,
    employee_id   BIGINT         NOT NULL,
    created_at    TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_supply_purchases_restaurant_date (restaurant_id, purchase_date),
    CONSTRAINT fk_supply_purchases_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id) ON DELETE RESTRICT,
    CONSTRAINT fk_supply_purchases_expense    FOREIGN KEY (expense_id)    REFERENCES expenses (id)    ON DELETE SET NULL,
    CONSTRAINT fk_supply_purchases_employee   FOREIGN KEY (employee_id)   REFERENCES employees (id)   ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE supply_purchase_items (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    purchase_id BIGINT         NOT NULL,
    supply_id   BIGINT         NOT NULL,
    quantity    DECIMAL(12,3)  NOT NULL,
    total_cost  DECIMAL(10,2)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_supply_purchase_items_supply (supply_id),
    CONSTRAINT fk_supply_purchase_items_purchase FOREIGN KEY (purchase_id) REFERENCES supply_purchases (id) ON DELETE CASCADE,
    CONSTRAINT fk_supply_purchase_items_supply   FOREIGN KEY (supply_id)   REFERENCES supplies (id)         ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
