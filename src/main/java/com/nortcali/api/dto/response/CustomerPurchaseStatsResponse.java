package com.nortcali.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Compras de un cliente, solo con órdenes entregadas. Los clientes sin compras no aparecen en la lista.
 *
 * @param firstOrderAt primera orden (UTC); con lastOrderAt y orders se obtiene la frecuencia
 * @param lastOrderAt  última orden (UTC)
 */
public record CustomerPurchaseStatsResponse(
        Long customerId,
        Long orders,
        BigDecimal totalSpent,
        LocalDateTime firstOrderAt,
        LocalDateTime lastOrderAt
) {}
