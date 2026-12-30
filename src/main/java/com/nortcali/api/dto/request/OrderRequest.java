package com.nortcali.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public class OrderRequest {

    @NotBlank(message = "El tipo de orden es obligatorio (dine_in, takeout, delivery)")
    @Pattern(regexp = "dine_in|takeout|delivery",
             message = "El tipo de orden debe ser uno de: dine_in, takeout, delivery")
    private String orderType;

    @NotBlank(message = "La fuente es obligatoria (pos, whatsapp, phone, rappi, uber_eats, didi_food, web)")
    @Pattern(regexp = "pos|whatsapp|phone|rappi|uber_eats|didi_food|web",
             message = "La fuente debe ser una de: pos, whatsapp, phone, rappi, uber_eats, didi_food, web")
    private String source;

    private Long customerId;

    /** Motivo por el que la orden no lleva cliente; se omite cuando hay {@code customerId}. */
    @Pattern(regexp = "pending_phone|declined",
             message = "El motivo sin cliente debe ser uno de: pending_phone, declined")
    private String customerDataStatus;

    @Size(max = 80, message = "La referencia del cliente no puede superar los 80 caracteres")
    private String customerReference;

    private Long driverId;

    private Long tableId;

    /** Se omite cuando el pago queda pendiente; se elige al entregar. */
    private String paymentMethod;

    @Size(max = 1000, message = "Las notas no pueden superar los 1000 caracteres")
    private String notes;

    @NotEmpty(message = "La orden debe tener al menos un ítem")
    @Valid
    private List<OrderItemRequest> items;

    public String getOrderType() { return orderType; }
    public void setOrderType(String orderType) { this.orderType = orderType; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public String getCustomerDataStatus() { return customerDataStatus; }
    public void setCustomerDataStatus(String customerDataStatus) { this.customerDataStatus = customerDataStatus; }

    public String getCustomerReference() { return customerReference; }
    public void setCustomerReference(String customerReference) { this.customerReference = customerReference; }

    public Long getDriverId() { return driverId; }
    public void setDriverId(Long driverId) { this.driverId = driverId; }

    public Long getTableId() { return tableId; }
    public void setTableId(Long tableId) { this.tableId = tableId; }

    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public List<OrderItemRequest> getItems() { return items; }
    public void setItems(List<OrderItemRequest> items) { this.items = items; }
}
