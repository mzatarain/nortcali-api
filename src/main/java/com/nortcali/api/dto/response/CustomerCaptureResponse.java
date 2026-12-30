package com.nortcali.api.dto.response;

/**
 * Captura de clientes por empleado (el que creó la orden).
 *
 * @param orders          órdenes en las que se debía pedir el cliente (sin apps ni canceladas)
 * @param declined        el cliente no quiso dar sus datos
 * @param pendingCreated  creadas con "Falta teléfono"
 * @param pendingResolved de esas, las que después se completaron con un cliente
 */
public record CustomerCaptureResponse(
        Long employeeId,
        String employeeName,
        Long orders,
        Long declined,
        Long pendingCreated,
        Long pendingResolved
) {}
