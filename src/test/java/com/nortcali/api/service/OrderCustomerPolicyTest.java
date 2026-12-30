package com.nortcali.api.service;

import com.nortcali.api.entity.Customer;
import com.nortcali.api.entity.Order;
import com.nortcali.api.entity.enums.CustomerDataStatus;
import com.nortcali.api.entity.enums.OrderSource;
import com.nortcali.api.entity.enums.OrderStatus;
import com.nortcali.api.entity.enums.OrderType;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.util.PhoneNormalizer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static com.nortcali.api.entity.enums.CustomerDataStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderCustomerPolicyTest {

    private static Order order(OrderSource source, OrderType type) {
        Order order = new Order();
        order.setSource(source);
        order.setOrderType(type);
        order.setStatus(OrderStatus.CONFIRMED);
        return order;
    }

    private static Customer customer(String phone, String address) {
        Customer customer = new Customer();
        customer.setPhone(phone);
        customer.setAddress(address);
        return customer;
    }

    private static Order pendingOrder(OrderStatus status) {
        Order order = order(OrderSource.PHONE, OrderType.TAKEOUT);
        OrderCustomerPolicy.applyOnCreate(order, PENDING_PHONE, "Juan");
        order.setStatus(status);
        return order;
    }

    @ParameterizedTest
    @EnumSource(value = OrderSource.class, names = {"UBER_EATS", "RAPPI", "DIDI_FOOD"})
    void apps_noPidenCliente_niADomicilio(OrderSource source) {
        Order order = order(source, OrderType.DELIVERY);
        OrderCustomerPolicy.applyOnCreate(order, null, null);
        assertThat(order.getCustomerDataStatus()).isEqualTo(NOT_REQUIRED);
    }

    @ParameterizedTest
    @CsvSource({"PHONE,DECLINED", "WHATSAPP,DECLINED", "WHATSAPP,PENDING_PHONE", "POS,PENDING_PHONE",
            "PHONE,", "WHATSAPP,", "POS,", "PHONE,COMPLETE"})
    void sinCliente_seRechazaSiLaFuenteNoPermiteEsaSalida(OrderSource source, CustomerDataStatus requested) {
        Order order = order(source, OrderType.TAKEOUT);
        assertThatThrownBy(() -> OrderCustomerPolicy.applyOnCreate(order, requested, "Juan"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @ParameterizedTest
    @CsvSource({"PHONE,PENDING_PHONE", "POS,DECLINED"})
    void aDomicilio_noAdmiteNingunaSalida(OrderSource source, CustomerDataStatus requested) {
        Order order = order(source, OrderType.DELIVERY);
        assertThatThrownBy(() -> OrderCustomerPolicy.applyOnCreate(order, requested, "Juan"))
                .hasMessageContaining("domicilio");
    }

    @Test
    void mostrador_puedeOmitirSiNoQuisoDarDatos() {
        Order order = order(OrderSource.POS, OrderType.TAKEOUT);
        OrderCustomerPolicy.applyOnCreate(order, DECLINED, "  ");
        assertThat(order.getCustomerDataStatus()).isEqualTo(DECLINED);
        assertThat(order.getCustomerReference()).isNull();
        assertThat(order.isPhoneWasPending()).isFalse();
    }

    @Test
    void telefono_pendienteExigeReferencia() {
        Order order = order(OrderSource.PHONE, OrderType.TAKEOUT);
        assertThatThrownBy(() -> OrderCustomerPolicy.applyOnCreate(order, PENDING_PHONE, " "))
                .hasMessageContaining("referencia");

        OrderCustomerPolicy.applyOnCreate(order, PENDING_PHONE, " Señor de las 2 pizzas ");
        assertThat(order.getCustomerDataStatus()).isEqualTo(PENDING_PHONE);
        assertThat(order.getCustomerReference()).isEqualTo("Señor de las 2 pizzas");
        assertThat(order.isPhoneWasPending()).isTrue();
    }

    @Test
    void clienteSinTelefonoOSinDireccion_seRechaza() {
        Order takeout = order(OrderSource.WHATSAPP, OrderType.TAKEOUT);
        takeout.setCustomer(customer(PhoneNormalizer.NO_PHONE_PLACEHOLDER, null));
        assertThatThrownBy(() -> OrderCustomerPolicy.applyOnCreate(takeout, null, null)).hasMessageContaining("teléfono");

        Order delivery = order(OrderSource.PHONE, OrderType.DELIVERY);
        delivery.setCustomer(customer("6862279910", " "));
        assertThatThrownBy(() -> OrderCustomerPolicy.applyOnCreate(delivery, null, null)).hasMessageContaining("dirección");
    }

    @Test
    void entregar_seBloqueaMientrasFalteElTelefono() {
        Order order = pendingOrder(OrderStatus.READY);
        assertThatThrownBy(() -> OrderCustomerPolicy.requireResolvedForDelivery(order))
                .isInstanceOf(BusinessRuleException.class);

        OrderCustomerPolicy.assignCustomer(order, customer("6862279910", null));

        OrderCustomerPolicy.requireResolvedForDelivery(order);
        assertThat(order.getCustomerDataStatus()).isEqualTo(COMPLETE);
        assertThat(order.isPhoneWasPending()).as("se conserva para el reporte").isTrue();
    }

    @Test
    void noQuisoDarDatos_soloAlEntregar() {
        assertThatThrownBy(() -> OrderCustomerPolicy.decline(pendingOrder(OrderStatus.PREPARING)))
                .isInstanceOf(BusinessRuleException.class);

        Order ready = pendingOrder(OrderStatus.READY);
        OrderCustomerPolicy.decline(ready);
        assertThat(ready.getCustomerDataStatus()).isEqualTo(DECLINED);
    }

    @Test
    void noReemplazaUnClienteYaAsignado() {
        Order order = order(OrderSource.PHONE, OrderType.TAKEOUT);
        order.setCustomer(customer("6862279910", null));
        assertThatThrownBy(() -> OrderCustomerPolicy.assignCustomer(order, customer("6861112233", null)))
                .hasMessageContaining("ya tiene");
    }
}
