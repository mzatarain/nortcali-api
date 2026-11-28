package com.nortcali.api.service;

import com.nortcali.api.dto.request.AddOrderItemsRequest;
import com.nortcali.api.dto.request.OrderRequest;
import com.nortcali.api.dto.request.OrderStatusUpdateRequest;
import com.nortcali.api.dto.request.PaymentRequest;
import com.nortcali.api.dto.response.CloseDayResponse;
import com.nortcali.api.dto.response.OrderResponse;
import com.nortcali.api.dto.response.OrderStatusHistoryResponse;
import com.nortcali.api.dto.response.PaymentResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface OrderService {

    Page<OrderResponse> getByRestaurant(Long restaurantId, List<String> statuses, LocalDate date, Pageable pageable);

    OrderResponse getById(Long restaurantId, Long id);

    OrderResponse create(Long restaurantId, OrderRequest request);

    OrderResponse updateStatus(Long restaurantId, Long id, OrderStatusUpdateRequest request);

    OrderResponse addItems(Long restaurantId, Long orderId, AddOrderItemsRequest request);

    List<OrderStatusHistoryResponse> getHistory(Long restaurantId, Long orderId);

    PaymentResponse addPayment(Long restaurantId, Long orderId, PaymentRequest request);

    void delete(Long restaurantId, Long orderId);

    /** Cierre manual desde el panel: el historial registra al empleado autenticado. */
    CloseDayResponse closeDay(Long restaurantId);

    /** Cierre automático de fin de día (scheduler): el historial queda sin empleado (= sistema). */
    CloseDayResponse closeDayAutomatically(Long restaurantId);
}
