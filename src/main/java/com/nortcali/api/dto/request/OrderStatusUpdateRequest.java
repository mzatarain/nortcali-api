package com.nortcali.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public class OrderStatusUpdateRequest {

    @NotBlank(message = "El nuevo estado es obligatorio")
    private String toStatus;

    /** Solo al entregar: cómo pagó el cliente. Obligatorio si la orden tiene el pago pendiente. */
    @Valid
    private List<PaymentRequest> payments;

    /** Obligatorio al cancelar. */
    @Size(max = 200, message = "El motivo no puede superar los 200 caracteres")
    private String reason;

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getToStatus() { return toStatus; }
    public void setToStatus(String toStatus) { this.toStatus = toStatus; }

    public List<PaymentRequest> getPayments() { return payments; }
    public void setPayments(List<PaymentRequest> payments) { this.payments = payments; }
}
