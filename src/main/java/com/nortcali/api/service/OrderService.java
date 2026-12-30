package com.nortcali.api.service;

import com.nortcali.api.dto.request.AddOrderItemsRequest;
import com.nortcali.api.dto.request.OrderCustomerRequest;
import com.nortcali.api.dto.request.OrderPaymentRequest;
import com.nortcali.api.dto.request.OrderRequest;
import com.nortcali.api.dto.request.OrderStatusUpdateRequest;
import com.nortcali.api.dto.response.CloseDayResponse;
import com.nortcali.api.dto.response.CustomerCaptureResponse;
import com.nortcali.api.dto.response.OrderResponse;
import com.nortcali.api.dto.response.OrderStatusHistoryResponse;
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

    /** Completa el cliente de una orden creada sin él (o registra que no quiso dar sus datos). */
    OrderResponse updateCustomer(Long restaurantId, Long orderId, OrderCustomerRequest request);

    /** Captura de clientes por empleado en un rango de fechas locales (ambas incluidas). */
    List<CustomerCaptureResponse> getCustomerCapture(Long restaurantId, LocalDate from, LocalDate to);

    /** Registra o cambia cómo se paga una orden abierta (uno o varios métodos). */
    OrderResponse updatePayment(Long restaurantId, Long orderId, OrderPaymentRequest request);

    /** Cierre manual desde el panel: el historial registra al empleado autenticado. */
    CloseDayResponse closeDay(Long restaurantId);

    /** Cierre automático de fin de día (scheduler): el historial queda sin empleado (= sistema). */
    CloseDayResponse closeDayAutomatically(Long restaurantId);
}
