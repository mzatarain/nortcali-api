package com.nortcali.api.service;

import com.nortcali.api.entity.Customer;
import com.nortcali.api.entity.Order;
import com.nortcali.api.entity.enums.CustomerDataStatus;
import com.nortcali.api.entity.enums.OrderSource;
import com.nortcali.api.entity.enums.OrderStatus;
import com.nortcali.api.entity.enums.OrderType;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.util.PhoneNormalizer;

import java.util.EnumSet;
import java.util.Set;

/**
 * Reglas del cliente en una orden (decididas con el dueño, 2026-12-29):
 * <ul>
 *   <li>Apps (Uber Eats, Rappi, DiDi): no se pide, aunque sea a domicilio.</li>
 *   <li>A domicilio: cliente con teléfono y dirección, sin excepción.</li>
 *   <li>Teléfono: obligatorio; si ya colgó puede quedar "pending_phone" con una referencia.</li>
 *   <li>WhatsApp: obligatorio, sin excepción (el número está en el chat).</li>
 *   <li>Mostrador / en mesa: obligatorio, salvo que el cliente no quiera dar sus datos.</li>
 * </ul>
 */
public final class OrderCustomerPolicy {

    private static final Set<OrderSource> APP_SOURCES =
            EnumSet.of(OrderSource.UBER_EATS, OrderSource.RAPPI, OrderSource.DIDI_FOOD);

    private OrderCustomerPolicy() {}

    /** Valida y fija los datos del cliente de una orden nueva (tipo, fuente y cliente ya asignados). */
    public static void applyOnCreate(Order order, CustomerDataStatus requested, String reference) {
        String cleanReference = reference == null || reference.isBlank() ? null : reference.trim();
        order.setCustomerReference(cleanReference);

        if (APP_SOURCES.contains(order.getSource())) {
            order.setCustomerDataStatus(order.getCustomer() != null
                    ? CustomerDataStatus.COMPLETE : CustomerDataStatus.NOT_REQUIRED);
            return;
        }
        if (order.getCustomer() != null) {
            requireContactData(order, order.getCustomer());
            order.setCustomerDataStatus(CustomerDataStatus.COMPLETE);
            return;
        }
        if (order.getOrderType() == OrderType.DELIVERY) {
            throw new BusinessRuleException(
                    "Las órdenes a domicilio necesitan un cliente con nombre, teléfono y dirección");
        }
        if (requested == CustomerDataStatus.PENDING_PHONE && order.getSource() == OrderSource.PHONE) {
            if (cleanReference == null) {
                throw new BusinessRuleException("Escribe el nombre o una referencia para identificar la orden");
            }
            order.setCustomerDataStatus(CustomerDataStatus.PENDING_PHONE);
            order.setPhoneWasPending(true);
            return;
        }
        if (requested == CustomerDataStatus.DECLINED && order.getSource() == OrderSource.POS) {
            order.setCustomerDataStatus(CustomerDataStatus.DECLINED);
            return;
        }
        throw new BusinessRuleException("La orden necesita un cliente con nombre y teléfono");
    }

    /** Asigna un cliente a una orden que se creó sin él. */
    public static void assignCustomer(Order order, Customer customer) {
        requireOpenForCustomer(order);
        requireContactData(order, customer);
        order.setCustomer(customer);
        order.setCustomerDataStatus(CustomerDataStatus.COMPLETE);
    }

    /** El cliente está recogiendo la orden y no quiso dar su teléfono. */
    public static void decline(Order order) {
        requireOpenForCustomer(order);
        if (order.getCustomerDataStatus() != CustomerDataStatus.PENDING_PHONE
                || order.getStatus() != OrderStatus.READY) {
            throw new BusinessRuleException(
                    "Solo al entregar una orden con teléfono pendiente se puede marcar que no quiso dar sus datos");
        }
        order.setCustomerDataStatus(CustomerDataStatus.DECLINED);
    }

    public static void requireResolvedForDelivery(Order order) {
        if (order.getCustomerDataStatus() == CustomerDataStatus.PENDING_PHONE) {
            throw new BusinessRuleException("Falta el teléfono del cliente. Pídelo antes de entregar la orden");
        }
    }

    private static void requireOpenForCustomer(Order order) {
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BusinessRuleException("La orden está cancelada");
        }
        if (order.getCustomer() != null) {
            throw new BusinessRuleException("La orden ya tiene un cliente asignado");
        }
    }

    private static void requireContactData(Order order, Customer customer) {
        String phone = customer.getPhone();
        if (phone == null || phone.isBlank() || PhoneNormalizer.isPlaceholder(phone)) {
            throw new BusinessRuleException("El cliente no tiene teléfono registrado. Agrégalo para continuar");
        }
        if (order.getOrderType() == OrderType.DELIVERY
                && (customer.getAddress() == null || customer.getAddress().isBlank())) {
            throw new BusinessRuleException("El cliente no tiene dirección registrada. Agrégala para continuar");
        }
    }
}
