package com.nortcali.api.service;

import com.nortcali.api.dto.request.SaleRequest;
import com.nortcali.api.dto.response.SaleResponse;
import com.nortcali.api.dto.response.SalesBySourceResponse;
import com.nortcali.api.entity.Customer;
import com.nortcali.api.entity.enums.PaymentMethod;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SaleService {

    Page<SaleResponse> getByRestaurant(Long restaurantId, LocalDate startDate, LocalDate endDate, Pageable pageable);

    SaleResponse getById(Long restaurantId, Long id);

    SaleResponse create(Long restaurantId, SaleRequest request);

    void deactivate(Long restaurantId, Long id);

    List<SalesBySourceResponse> getSalesBySource(Long restaurantId, LocalDate startDate, LocalDate endDate);

    void createFromOrder(Long orderId, Long employeeId, PaymentMethod paymentMethod);

    Optional<Long> findSaleIdByOrderId(Long orderId);

    /** Anula la venta de una orden cancelada: deja de contar en reportes, pero no se borra. */
    void voidLinkedSale(Long orderId);

    /** Copia a la venta el cliente que se asignó a la orden después de cerrarla. */
    void assignCustomerToLinkedSale(Long orderId, Customer customer);
}
