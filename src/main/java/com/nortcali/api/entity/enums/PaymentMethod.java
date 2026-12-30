package com.nortcali.api.entity.enums;

public enum PaymentMethod {
    EFECTIVO, TARJETA_CREDITO, TARJETA_DEBITO, TRANSFERENCIA, RAPPI, UBER_EATS, DIDI_FOOD, OTRO,
    /** Pago dividido entre varios métodos; el desglose está en {@code payments}. */
    MIXTO
}
