package com.nortcali.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** {@code expenseId} es null si no se creó gasto; {@code supplies} trae los insumos ya actualizados. */
public record SupplyPurchaseResponse(
        Long id,
        LocalDate purchaseDate,
        String place,
        BigDecimal total,
        Long expenseId,
        List<SupplyResponse> supplies
) {}
