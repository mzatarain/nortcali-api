package com.nortcali.api.service;

import com.nortcali.api.dto.request.InventoryMovementRequest;
import com.nortcali.api.dto.response.InventoryMovementResponse;

import java.util.List;

public interface InventoryMovementService {

    List<InventoryMovementResponse> getBySupply(Long restaurantId, Long supplyId);

    InventoryMovementResponse register(Long restaurantId, Long supplyId, InventoryMovementRequest request);

    /** Solo para llamadas internas (p. ej. descuento de insumos de una orden): el empleado no viene del cliente. */
    InventoryMovementResponse registerAs(Long restaurantId, Long supplyId, InventoryMovementRequest request,
                                         Long employeeId);
}
