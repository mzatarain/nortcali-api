package com.nortcali.api.service;

import com.nortcali.api.dto.request.PaymentRequest;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.Order;
import com.nortcali.api.entity.Payment;
import com.nortcali.api.entity.enums.OrderSource;
import com.nortcali.api.entity.enums.OrderStatus;
import com.nortcali.api.entity.enums.PaymentMethod;
import com.nortcali.api.exception.BusinessRuleException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reglas del pago de una orden (decididas con el dueño, 2026-12-29):
 * <ul>
 *   <li>Al crear se elige un método o queda pendiente ({@code paymentMethod == null}).</li>
 *   <li>Ninguna orden se entrega con el pago pendiente, tampoco en el cierre del día.</li>
 *   <li>Se puede dividir entre varios métodos ({@code MIXTO}); la suma debe ser el total.</li>
 *   <li>Apps (Uber Eats, Rappi, DiDi): la app cobra, el método se fija según la fuente.</li>
 * </ul>
 * Toda orden entregada queda con sus filas en {@code payments} sumando el total.
 */
public final class OrderPaymentPolicy {

    private static final Map<OrderSource, PaymentMethod> APP_METHODS = Map.of(
            OrderSource.UBER_EATS, PaymentMethod.UBER_EATS,
            OrderSource.RAPPI, PaymentMethod.RAPPI,
            OrderSource.DIDI_FOOD, PaymentMethod.DIDI_FOOD);

    private static final Set<PaymentMethod> SELECTABLE = EnumSet.of(
            PaymentMethod.EFECTIVO, PaymentMethod.TARJETA_CREDITO, PaymentMethod.TARJETA_DEBITO,
            PaymentMethod.TRANSFERENCIA, PaymentMethod.OTRO);

    private OrderPaymentPolicy() {}

    /** Fija el método de una orden nueva (fuente ya asignada); {@code null} o vacío = pendiente. */
    public static void applyOnCreate(Order order, String requestedMethod) {
        PaymentMethod appMethod = APP_METHODS.get(order.getSource());
        if (appMethod != null) {
            order.setPaymentMethod(appMethod);
        } else if (requestedMethod != null && !requestedMethod.isBlank()) {
            order.setPaymentMethod(parseSelectable(requestedMethod));
        }
    }

    /** Reemplaza el pago de una orden abierta por uno o varios métodos. */
    public static void setPayments(Order order, List<PaymentRequest> requests, Employee registeredBy) {
        if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new BusinessRuleException("La orden ya está cerrada; no se puede cambiar su pago");
        }
        if (APP_METHODS.containsKey(order.getSource())) {
            throw new BusinessRuleException("El pago de esta orden lo cobra la app");
        }

        boolean single = requests.size() == 1;
        Set<PaymentMethod> used = EnumSet.noneOf(PaymentMethod.class);
        List<Payment> payments = new ArrayList<>();
        for (PaymentRequest request : requests) {
            PaymentMethod method = parseSelectable(request.getMethod());
            if (!used.add(method)) {
                throw new BusinessRuleException("Cada método de pago solo puede aparecer una vez");
            }
            // Con un solo método el monto es opcional: siempre cubre el total
            BigDecimal amount = single && request.getAmount() == null ? order.getTotal() : request.getAmount();
            if (amount == null) {
                throw new BusinessRuleException("Indica el monto de cada método de pago");
            }
            payments.add(newPayment(order, method, amount, request.getReference(), registeredBy));
        }
        if (sum(payments).compareTo(order.getTotal()) != 0) {
            throw new BusinessRuleException("Los pagos suman $" + sum(payments)
                    + " y el total de la orden es $" + order.getTotal());
        }

        order.getPayments().clear();
        order.getPayments().addAll(payments);
        order.setPaymentMethod(single ? payments.getFirst().getMethod() : PaymentMethod.MIXTO);
    }

    /** Pendiente: sin método, o pago dividido que ya no cubre el total (se agregaron platillos). */
    public static boolean isPending(Order order) {
        return order.getPaymentMethod() == null
                || (order.getPaymentMethod() == PaymentMethod.MIXTO
                    && sum(order.getPayments()).compareTo(order.getTotal()) != 0);
    }

    /** Exige el pago y deja registrado su monto. Llamar antes de pasar la orden a entregada. */
    public static void settleForDelivery(Order order, Employee registeredBy) {
        if (isPending(order)) {
            throw new BusinessRuleException("Selecciona cómo pagó el cliente antes de cerrar la orden");
        }
        if (order.getPaymentMethod() == PaymentMethod.MIXTO) {
            return;
        }
        List<Payment> payments = order.getPayments();
        if (payments.size() == 1 && payments.getFirst().getMethod() == order.getPaymentMethod()) {
            payments.getFirst().setAmount(order.getTotal()); // pudo cambiar al agregar platillos
            return;
        }
        payments.clear();
        payments.add(newPayment(order, order.getPaymentMethod(), order.getTotal(), null, registeredBy));
    }

    private static Payment newPayment(Order order, PaymentMethod method, BigDecimal amount,
                                      String reference, Employee registeredBy) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setMethod(method);
        payment.setAmount(amount);
        payment.setReference(reference == null || reference.isBlank() ? null : reference.trim());
        payment.setRegisteredBy(registeredBy);
        return payment;
    }

    private static BigDecimal sum(List<Payment> payments) {
        return payments.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static PaymentMethod parseSelectable(String value) {
        for (PaymentMethod method : SELECTABLE) {
            if (method.name().equalsIgnoreCase(value)) {
                return method;
            }
        }
        throw new BusinessRuleException("Valor inválido para payment_method: " + value);
    }
}
