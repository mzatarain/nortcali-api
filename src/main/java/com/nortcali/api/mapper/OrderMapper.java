package com.nortcali.api.mapper;

import com.nortcali.api.dto.response.*;
import com.nortcali.api.entity.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface OrderMapper {

    @Mapping(source = "restaurant.id", target = "restaurantId")
    @Mapping(expression = "java(entity.getOrderType().name().toLowerCase())", target = "orderType")
    @Mapping(expression = "java(entity.getSource().name().toLowerCase())", target = "source")
    @Mapping(expression = "java(entity.getStatus().name().toLowerCase())", target = "status")
    @Mapping(expression = "java(entity.getPaymentMethod() != null ? entity.getPaymentMethod().name().toLowerCase() : null)", target = "paymentMethod")
    @Mapping(source = "customer.id", target = "customerId")
    @Mapping(source = "customer.firstName", target = "customerFirstName")
    @Mapping(source = "customer.phone", target = "customerPhone")
    @Mapping(source = "employee.id", target = "employeeId")
    @Mapping(source = "employee.username", target = "employeeUsername")
    @Mapping(source = "driver.id", target = "driverId")
    @Mapping(source = "driver.firstName", target = "driverFirstName")
    @Mapping(source = "table.id", target = "tableId")
    @Mapping(source = "table.name", target = "tableName")
    @Mapping(expression = "java(entity.getCustomerDataStatus() != null ? entity.getCustomerDataStatus().name().toLowerCase() : null)", target = "customerDataStatus")
    @Mapping(expression = "java(fullName(entity.getCancelledBy()))", target = "cancelledByName")
    @Mapping(target = "saleId", ignore = true)
    @Mapping(expression = "java(com.nortcali.api.service.OrderPaymentPolicy.isPending(entity))", target = "paymentPending")
    OrderResponse toResponse(Order entity);

    default OrderResponse toResponse(Order entity, Long saleId) {
        OrderResponse r = toResponse(entity);
        return new OrderResponse(r.id(), r.restaurantId(), r.folio(), r.orderType(), r.source(),
                r.status(), r.total(), r.paymentMethod(), r.customerId(), r.customerFirstName(), r.customerPhone(),
                r.employeeId(), r.employeeUsername(), r.driverId(), r.driverFirstName(), r.tableId(), r.tableName(),
                r.createdAt(), r.preparingAt(), r.readyAt(), r.preparationTimeSeconds(), r.items(), saleId, r.notes(),
                r.customerDataStatus(), r.customerReference(), r.payments(), r.paymentPending(),
                r.cancelReason(), r.cancelledByName(), r.cancelledAt());
    }

    default String fullName(Employee employee) {
        if (employee == null) {
            return null;
        }
        return employee.getLastName() == null ? employee.getFirstName()
                : employee.getFirstName() + " " + employee.getLastName();
    }

    @Mapping(source = "menuItem.id", target = "menuItemId")
    @Mapping(source = "menuItem.name", target = "menuItemName")
    @Mapping(source = "variant.id", target = "variantId")
    @Mapping(source = "variant.name", target = "variantName")
    OrderItemResponse toItemResponse(OrderItem entity);

    @Mapping(source = "modifier.id", target = "modifierId")
    OrderItemModifierResponse toModifierResponse(OrderItemModifier entity);

    @Mapping(source = "order.id", target = "id")
    @Mapping(expression = "java(entity.getFromStatus() != null ? entity.getFromStatus().name().toLowerCase() : null)", target = "fromStatus")
    @Mapping(expression = "java(entity.getToStatus().name().toLowerCase())", target = "toStatus")
    @Mapping(source = "employee.id", target = "employeeId")
    @Mapping(source = "employee.username", target = "employeeUsername")
    OrderStatusHistoryResponse toHistoryResponse(OrderStatusHistory entity);

    @Mapping(expression = "java(entity.getMethod().name().toLowerCase())", target = "method")
    @Mapping(source = "registeredBy.id", target = "registeredBy")
    PaymentResponse toPaymentResponse(Payment entity);
}
