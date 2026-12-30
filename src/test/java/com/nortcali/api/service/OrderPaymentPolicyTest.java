package com.nortcali.api.service;

import com.nortcali.api.dto.request.PaymentRequest;
import com.nortcali.api.entity.Order;
import com.nortcali.api.entity.enums.OrderSource;
import com.nortcali.api.entity.enums.OrderStatus;
import com.nortcali.api.entity.enums.PaymentMethod;
import com.nortcali.api.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderPaymentPolicyTest {

    private static Order order(OrderSource source, String total) {
        Order order = new Order();
        order.setSource(source);
        order.setStatus(OrderStatus.READY);
        order.setTotal(new BigDecimal(total));
        return order;
    }

    private static PaymentRequest pay(String method, String amount) {
        PaymentRequest request = new PaymentRequest();
        request.setMethod(method);
        request.setAmount(amount == null ? null : new BigDecimal(amount));
        return request;
    }

    @Test
    void sinMetodo_quedaPendiente_yNoSePuedeEntregar() {
        Order order = order(OrderSource.PHONE, "100.00");
        OrderPaymentPolicy.applyOnCreate(order, null);

        assertThat(OrderPaymentPolicy.isPending(order)).isTrue();
        assertThatThrownBy(() -> OrderPaymentPolicy.settleForDelivery(order, null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @ParameterizedTest
    @CsvSource({"UBER_EATS,UBER_EATS", "RAPPI,RAPPI", "DIDI_FOOD,DIDI_FOOD"})
    void apps_fijanElMetodoAunqueSePidaOtro(OrderSource source, PaymentMethod expected) {
        Order order = order(source, "100.00");
        OrderPaymentPolicy.applyOnCreate(order, "tarjeta_credito");

        assertThat(order.getPaymentMethod()).isEqualTo(expected);
        assertThatThrownBy(() -> OrderPaymentPolicy.setPayments(order, List.of(pay("efectivo", null)), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mixto", "rappi", "pendiente"})
    void metodosNoElegibles_seRechazan(String method) {
        Order order = order(OrderSource.POS, "100.00");
        assertThatThrownBy(() -> OrderPaymentPolicy.applyOnCreate(order, method))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void metodoElegidoAlCrear_alEntregarRegistraElTotal() {
        Order order = order(OrderSource.POS, "100.00");
        OrderPaymentPolicy.applyOnCreate(order, "efectivo");
        OrderPaymentPolicy.settleForDelivery(order, null);

        assertThat(order.getPayments()).singleElement().satisfies(p -> {
            assertThat(p.getMethod()).isEqualTo(PaymentMethod.EFECTIVO);
            assertThat(p.getAmount()).isEqualByComparingTo("100.00");
        });
    }

    @Test
    void unMetodo_cubreElTotalAunqueSeAgreguenPlatillos() {
        Order order = order(OrderSource.POS, "100.00");
        OrderPaymentPolicy.setPayments(order, List.of(pay("transferencia", null)), null);
        order.setTotal(new BigDecimal("130.00"));
        OrderPaymentPolicy.settleForDelivery(order, null);

        assertThat(order.getPayments()).singleElement()
                .satisfies(p -> assertThat(p.getAmount()).isEqualByComparingTo("130.00"));
    }

    @Test
    void pagoDividido_efectivoTarjetaYTransferencia() {
        Order order = order(OrderSource.POS, "100.00");
        OrderPaymentPolicy.setPayments(order,
                List.of(pay("efectivo", "50"), pay("tarjeta_credito", "30.50"), pay("transferencia", "19.50")), null);

        assertThat(order.getPaymentMethod()).isEqualTo(PaymentMethod.MIXTO);
        assertThat(OrderPaymentPolicy.isPending(order)).isFalse();
        OrderPaymentPolicy.settleForDelivery(order, null);
        assertThat(order.getPayments()).hasSize(3);
    }

    @Test
    void pagoDividido_vuelveAPendienteSiCambiaElTotal() {
        Order order = order(OrderSource.POS, "100.00");
        OrderPaymentPolicy.setPayments(order, List.of(pay("efectivo", "50"), pay("transferencia", "50")), null);
        order.setTotal(new BigDecimal("130.00"));

        assertThat(OrderPaymentPolicy.isPending(order)).isTrue();
    }

    @Test
    void pagosInvalidos_seRechazanSinTocarLaOrden() {
        Order order = order(OrderSource.POS, "100.00");
        for (var invalid : List.of(
                List.of(pay("efectivo", "50"), pay("transferencia", "40")),
                List.of(pay("efectivo", "50"), pay("efectivo", "50")),
                List.of(pay("efectivo", "50"), pay("transferencia", null)),
                List.of(pay("efectivo", "90")))) {
            assertThatThrownBy(() -> OrderPaymentPolicy.setPayments(order, invalid, null))
                    .isInstanceOf(BusinessRuleException.class);
        }
        assertThat(order.getPayments()).isEmpty();
        assertThat(order.getPaymentMethod()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"DELIVERED", "CANCELLED"})
    void ordenCerrada_noCambiaDePago(OrderStatus status) {
        Order order = order(OrderSource.POS, "100.00");
        order.setStatus(status);
        assertThatThrownBy(() -> OrderPaymentPolicy.setPayments(order, List.of(pay("efectivo", null)), null))
                .isInstanceOf(BusinessRuleException.class);
    }
}
