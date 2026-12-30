package com.nortcali.api.dto.request;

/** Completa los datos del cliente de una orden ya creada: un cliente, o {@code declined = true}. */
public class OrderCustomerRequest {

    private Long customerId;

    private boolean declined;

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public boolean isDeclined() { return declined; }
    public void setDeclined(boolean declined) { this.declined = declined; }
}
