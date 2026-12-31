package com.nortcali.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class SupplyPurchaseRequest {

    @NotNull(message = "La fecha de la compra es obligatoria")
    @PastOrPresent(message = "La fecha de la compra no puede ser futura")
    private LocalDate purchaseDate;

    @NotBlank(message = "El lugar de compra es obligatorio")
    @Size(max = 100, message = "El lugar de compra admite máximo 100 caracteres")
    private String place;

    /** Categoría del gasto que se crea por el total; null = no crear gasto. */
    private Long expenseCategoryId;

    @NotEmpty(message = "Agrega al menos un insumo")
    @Valid
    private List<@NotNull Item> items;

    public LocalDate getPurchaseDate() { return purchaseDate; }
    public void setPurchaseDate(LocalDate purchaseDate) { this.purchaseDate = purchaseDate; }

    public String getPlace() { return place; }
    public void setPlace(String place) { this.place = place; }

    public Long getExpenseCategoryId() { return expenseCategoryId; }
    public void setExpenseCategoryId(Long expenseCategoryId) { this.expenseCategoryId = expenseCategoryId; }

    public List<Item> getItems() { return items; }
    public void setItems(List<Item> items) { this.items = items; }

    public static class Item {

        @NotNull(message = "El insumo es obligatorio")
        private Long supplyId;

        @NotNull(message = "La cantidad es obligatoria")
        @Positive(message = "La cantidad debe ser mayor a cero")
        @Digits(integer = 7, fraction = 3, message = "La cantidad admite máximo 3 decimales")
        private BigDecimal quantity;

        @NotNull(message = "El total pagado es obligatorio")
        @Positive(message = "El total pagado debe ser mayor a cero")
        @Digits(integer = 6, fraction = 2, message = "El total pagado admite máximo 2 decimales")
        private BigDecimal totalCost;

        /** Null = conservar el mínimo actual. */
        @PositiveOrZero(message = "El mínimo no puede ser negativo")
        @Digits(integer = 7, fraction = 3, message = "El mínimo admite máximo 3 decimales")
        private BigDecimal minimumStock;

        public Long getSupplyId() { return supplyId; }
        public void setSupplyId(Long supplyId) { this.supplyId = supplyId; }

        public BigDecimal getQuantity() { return quantity; }
        public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }

        public BigDecimal getTotalCost() { return totalCost; }
        public void setTotalCost(BigDecimal totalCost) { this.totalCost = totalCost; }

        public BigDecimal getMinimumStock() { return minimumStock; }
        public void setMinimumStock(BigDecimal minimumStock) { this.minimumStock = minimumStock; }
    }
}
