package com.nortcali.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public class CloseCashSessionRequest {

    /** Ignorado: el empleado responsable sale del token (auditoría 2026-12-15). Se conserva para no
     *  romper clientes que todavía lo envían. */
    private Long closedBy;

    @NotEmpty(message = "Debe proveer el conteo por método de pago")
    @Valid
    private List<CashSessionItemCountRequest> countedAmounts;

    public Long getClosedBy() { return closedBy; }
    public void setClosedBy(Long closedBy) { this.closedBy = closedBy; }

    public List<CashSessionItemCountRequest> getCountedAmounts() { return countedAmounts; }
    public void setCountedAmounts(List<CashSessionItemCountRequest> countedAmounts) { this.countedAmounts = countedAmounts; }
}
