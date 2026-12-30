package com.nortcali.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Pago de una orden: un método, o varios cuyos montos suman el total. */
public class OrderPaymentRequest {

    @NotEmpty(message = "Selecciona un método de pago")
    @Valid
    private List<PaymentRequest> payments;

    public List<PaymentRequest> getPayments() { return payments; }
    public void setPayments(List<PaymentRequest> payments) { this.payments = payments; }
}
