package com.nortcali.api.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class OpenCashSessionRequest {

    @NotNull(message = "El monto de apertura es obligatorio")
    @DecimalMin(value = "0.0", message = "El monto de apertura no puede ser negativo")
    private BigDecimal openingAmount;

    /** Ignorado: el empleado responsable sale del token (auditoría 2026-12-15). Se conserva para no
     *  romper clientes que todavía lo envían. */
    private Long openedBy;

    public BigDecimal getOpeningAmount() { return openingAmount; }
    public void setOpeningAmount(BigDecimal openingAmount) { this.openingAmount = openingAmount; }

    public Long getOpenedBy() { return openedBy; }
    public void setOpenedBy(Long openedBy) { this.openedBy = openedBy; }
}
