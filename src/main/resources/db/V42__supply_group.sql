-- V42 — Grupo del insumo según cómo se compra (Mercado, Bebidas…); es la pestaña del inventario.
--
-- Es independiente de `supplier`: Fenner y RV Food son negocios distintos del mismo grupo.
-- Solo agrega una columna: la versión anterior de la API sigue funcionando con ella.
-- Ejecutar con --default-character-set=utf8mb4 (hay nombres con acentos y ñ).

ALTER TABLE supplies
    ADD COLUMN supply_group VARCHAR(60) NULL AFTER supplier;

-- Clasificación inicial de NortCali Pizzeria (restaurante 1), aprobada el 2026-12-30.
UPDATE supplies SET supply_group = 'Proveedores de pizza'
WHERE restaurant_id = 1 AND name IN (
    'Harina para pizza', 'Levadura instantanea', 'Salsa para pizza', 'Queso Mozarella', 'Pepperoni',
    'Champiñones', 'Piña en almibar', 'Jalapeño rebanado', 'Aceituna negra', 'Chiles secos quebrados',
    'Salsa Valentina sobre', 'Ranch', 'Salsa Barbacue', 'Salsa Buffalo', 'Salsa Mango Habanero', 'Chipotle');

UPDATE supplies SET supply_group = 'Mercado'
WHERE restaurant_id = 1 AND name IN (
    'Carne Paleta para asar', 'Chorizo', 'Jamon', 'Tocino', 'Pechuga de pollo', 'Alitas',
    'Cebolla morada', 'Chile Morrón verde', 'Queso Crema Philadelphia', 'Leche carnation clavel',
    'Margarina Table Maid', 'Aceite de cocina', 'Azucar', 'Sal', 'Ajo en polvo', 'Oregano', 'Frijoles',
    'Pasta espaguetti', 'Paquete de pasta espaguetti (200 gr)', -- mismo insumo: el segundo nombre es el de RDS
    'Galleta con chispas de chocolate');

UPDATE supplies SET supply_group = 'Bebidas'
WHERE restaurant_id = 1 AND name IN (
    'Coca Cola 600ml', 'Coca Cola 2L', 'Sprite 600ml', 'Sprite 2L', 'Fanta de fresa 600ml', 'Fanta de fresa 2L',
    'Fuze Tea 600ml', 'Jazz Tea', 'Jazz Tea Jamaica', 'Jugo del Valle', 'Agua embotellada');

UPDATE supplies SET supply_group = 'Desechables'
WHERE restaurant_id = 1 AND name IN ('Caja para pizza 8"', 'Caja para pizza 12"', 'Caja para pizza 16"');

UPDATE supplies SET supply_group = 'Preparados en casa'
WHERE restaurant_id = 1 AND name = 'Masa para pizza';

-- Verificar: 16 pizza, 19 mercado, 11 bebidas, 3 desechables, 1 preparados; ninguno en NULL
-- (los insumos creados después salen como "Sin grupo" y se clasifican desde el panel).
-- SELECT supply_group, COUNT(*) FROM supplies WHERE restaurant_id = 1 AND is_active = 1 GROUP BY supply_group;
