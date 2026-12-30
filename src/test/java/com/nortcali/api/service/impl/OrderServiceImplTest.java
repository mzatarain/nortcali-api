package com.nortcali.api.service.impl;

import com.nortcali.api.service.TenantScopedLookup;
import com.nortcali.api.dto.request.InventoryMovementRequest;
import com.nortcali.api.dto.request.OrderItemRequest;
import com.nortcali.api.dto.request.OrderRequest;
import com.nortcali.api.dto.request.OrderStatusUpdateRequest;
import com.nortcali.api.dto.request.PaymentRequest;
import com.nortcali.api.dto.response.OrderResponse;
import com.nortcali.api.entity.*;
import com.nortcali.api.entity.enums.OrderStatus;
import com.nortcali.api.entity.enums.PaymentMethod;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.mapper.OrderMapper;
import com.nortcali.api.repository.*;
import com.nortcali.api.service.DiningTableService;
import com.nortcali.api.service.InventoryMovementService;
import com.nortcali.api.service.SaleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock OrderRepository orderRepo;
    @Mock OrderStatusHistoryRepository historyRepo;
    @Mock RestaurantRepository restaurantRepo;
    @Mock EmployeeRepository employeeRepo;
    @Mock CustomerRepository customerRepo;
    @Mock DeliveryDriverRepository driverRepo;
    @Mock MenuItemRepository menuItemRepo;
    @Mock MenuItemVariantRepository variantRepo;
    @Mock ModifierRepository modifierRepo;
    @Mock RecipeRepository recipeRepo;
    @Mock InventoryMovementService inventoryService;
    @Mock SaleService saleService;
    @Mock DiningTableService diningTableService;
    @Mock OrderMapper mapper;

    @Mock TenantScopedLookup lookup;

    @InjectMocks
    OrderServiceImpl service;

    // ── helpers ────────────────────────────────────────────────────────────────

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void mockSecurityContext(String username) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                username, null, Collections.emptyList());
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(auth);
        SecurityContextHolder.setContext(ctx);
    }

    private Restaurant restaurant(Long id) {
        Restaurant r = new Restaurant();
        r.setId(id);
        return r;
    }

    private Employee employee(Long id) {
        Employee e = new Employee();
        e.setUsername("mesero01");
        return e;
    }

    private MenuItem menuItem(Long id, String name) {
        MenuItem m = new MenuItem();
        m.setId(id);
        m.setName(name);
        return m;
    }

    private OrderItemRequest itemRequest(Long menuItemId, int qty, BigDecimal price) {
        OrderItemRequest r = new OrderItemRequest();
        r.setMenuItemId(menuItemId);
        r.setQuantity(qty);
        r.setUnitPrice(price);
        return r;
    }

    private OrderStatusUpdateRequest statusRequest(String toStatus) {
        OrderStatusUpdateRequest r = new OrderStatusUpdateRequest();
        r.setToStatus(toStatus);
        return r;
    }

    /**
     * Construye un Order ya persistido con status dado y un item.
     * Útil para tests de updateStatus.
     */
    private Order orderWithStatus(Long orderId, OrderStatus status) {
        MenuItem item = menuItem(10L, "Tacos");
        OrderItem orderItem = new OrderItem();
        orderItem.setId(1L);
        orderItem.setMenuItem(item);
        orderItem.setQuantity(2);
        orderItem.setUnitPrice(new BigDecimal("50.00"));
        orderItem.setSubtotal(new BigDecimal("100.00"));

        Order order = new Order();
        order.setId(orderId);
        order.setFolio("ORD-1-20260415-0001");
        order.setStatus(status);
        order.setEmployee(employee(5L));
        order.setRestaurant(restaurant(1L));
        order.getItems().add(orderItem);
        return order;
    }

    // ── create: folio, total y primer historial ────────────────────────────────

    @Test
    void create_generaFolio_calculaTotal_yRegistraPrimerHistorial() {
        Long restaurantId = 1L;
        Long menuItemId = 10L;
        BigDecimal price = new BigDecimal("80.00");

        mockSecurityContext("mesero01");
        when(restaurantRepo.findByIdWithLock(restaurantId)).thenReturn(Optional.of(restaurant(restaurantId)));
        when(employeeRepo.findByEmail("mesero01")).thenReturn(Optional.of(employee(5L)));
        when(lookup.menuItem(anyLong(), eq(menuItemId))).thenReturn(menuItem(menuItemId, "Burrito"));
        when(orderRepo.findMaxSequenceByFolioPrefix(eq(restaurantId), anyString())).thenReturn(null);

        // El save devuelve la misma orden que le entra (con id simulado)
        when(orderRepo.save(any(Order.class))).thenAnswer(invocation -> {
            Order o = invocation.getArgument(0);
            o.setId(100L);
            return o;
        });
        when(historyRepo.save(any())).thenReturn(new OrderStatusHistory());
        when(mapper.toResponse(any(Order.class), any())).thenReturn(mock(OrderResponse.class));

        DiningTable table = new DiningTable();
        table.setId(7L);
        when(diningTableService.occupy(7L, restaurantId)).thenReturn(table);

        OrderRequest request = new OrderRequest();
        request.setOrderType("dine_in");
        request.setSource("pos");
        request.setTableId(7L);
        request.setCustomerDataStatus("declined");
        request.setItems(List.of(itemRequest(menuItemId, 2, price)));

        service.create(restaurantId, request);

        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepo).save(orderCaptor.capture());
        Order persisted = orderCaptor.getValue();

        // total = 80 * 2 = 160
        assertThat(persisted.getTotal()).isEqualByComparingTo("160.00");
        // folio debe tener el formato ORD-1-{fecha}-0001 (seq = 0 + 1)
        assertThat(persisted.getFolio()).startsWith("ORD-1-").endsWith("-0001");
        // status inicial = CONFIRMED (las órdenes nuevas nacen confirmadas)
        assertThat(persisted.getStatus()).isEqualTo(OrderStatus.CONFIRMED);

        // Verifica que se guardó el historial con fromStatus = null, toStatus = CONFIRMED
        ArgumentCaptor<OrderStatusHistory> histCaptor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(historyRepo).save(histCaptor.capture());
        assertThat(histCaptor.getValue().getFromStatus()).isNull();
        assertThat(histCaptor.getValue().getToStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void create_guardaLaNotaEnSuPlatillo_yUnaNotaEnBlancoQuedaNula() {
        mockSecurityContext("mesero01");
        when(restaurantRepo.findByIdWithLock(1L)).thenReturn(Optional.of(restaurant(1L)));
        when(employeeRepo.findByEmail("mesero01")).thenReturn(Optional.of(employee(5L)));
        when(lookup.menuItem(anyLong(), eq(10L))).thenReturn(menuItem(10L, "Pizza mexicana"));
        when(orderRepo.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderItemRequest withNote = itemRequest(10L, 1, new BigDecimal("180.00"));
        withNote.setNotes("  mitad pepperoni ");
        OrderItemRequest blankNote = itemRequest(10L, 1, new BigDecimal("180.00"));
        blankNote.setNotes("   ");

        OrderRequest request = new OrderRequest();
        request.setOrderType("takeout");
        request.setSource("pos");
        request.setCustomerDataStatus("declined");
        request.setItems(List.of(withNote, blankNote));

        service.create(1L, request);

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepo).save(captor.capture());
        assertThat(captor.getValue().getItems()).extracting(OrderItem::getNotes)
                .containsExactly("mitad pepperoni", null);
        assertThat(captor.getValue().getNotes()).isNull();
    }

    @Test
    void create_variosItems_sumaTotalCorrectamente() {
        Long restaurantId = 1L;

        mockSecurityContext("mesero01");
        when(restaurantRepo.findByIdWithLock(restaurantId)).thenReturn(Optional.of(restaurant(restaurantId)));
        when(employeeRepo.findByEmail("mesero01")).thenReturn(Optional.of(employee(5L)));
        when(lookup.menuItem(anyLong(), eq(10L))).thenReturn(menuItem(10L, "Tacos"));
        when(lookup.menuItem(anyLong(), eq(11L))).thenReturn(menuItem(11L, "Refresco"));
        when(orderRepo.findMaxSequenceByFolioPrefix(eq(restaurantId), anyString())).thenReturn(3);
        when(orderRepo.save(any(Order.class))).thenAnswer(inv -> { Order o = inv.getArgument(0); o.setId(1L); return o; });
        when(historyRepo.save(any())).thenReturn(new OrderStatusHistory());
        when(mapper.toResponse(any(Order.class), any())).thenReturn(mock(OrderResponse.class));

        OrderRequest request = new OrderRequest();
        request.setOrderType("takeout");
        request.setSource("pos");
        request.setCustomerDataStatus("declined");
        request.setItems(List.of(
                itemRequest(10L, 3, new BigDecimal("30.00")),  // 90
                itemRequest(11L, 2, new BigDecimal("20.00"))   // 40
        ));

        service.create(restaurantId, request);

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepo).save(captor.capture());
        // total = 90 + 40 = 130
        assertThat(captor.getValue().getTotal()).isEqualByComparingTo("130.00");
        // folio: seq = 3 + 1 = 4 → termina en -0004
        assertThat(captor.getValue().getFolio()).endsWith("-0004");
    }

    @Test
    void create_restauranteNoEncontrado_lanzaResourceNotFoundException() {
        when(restaurantRepo.findByIdWithLock(99L)).thenReturn(Optional.empty());

        OrderRequest req = new OrderRequest();
        req.setOrderType("dine_in");
        req.setSource("pos");
        req.setItems(List.of());

        assertThatThrownBy(() -> service.create(99L, req))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(orderRepo, never()).save(any());
    }

    // ── updateStatus: transición válida ───────────────────────────────────────

    @Test
    void updateStatus_transiciónVálida_actualizaEstadoYGuardaHistorial() {
        Long restaurantId = 1L;
        Long orderId = 1L;
        Order order = orderWithStatus(orderId, OrderStatus.PENDING);

        mockSecurityContext("mesero01");
        when(orderRepo.findById(orderId)).thenReturn(Optional.of(order));
        when(employeeRepo.findByEmail("mesero01")).thenReturn(Optional.of(employee(5L)));
        when(orderRepo.save(any())).thenReturn(order);
        when(historyRepo.save(any())).thenReturn(new OrderStatusHistory());
        when(mapper.toResponse(any(Order.class), any())).thenReturn(mock(OrderResponse.class));

        service.updateStatus(restaurantId, orderId, statusRequest("confirmed"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);

        ArgumentCaptor<OrderStatusHistory> captor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(historyRepo).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(captor.getValue().getToStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    // ── updateStatus: transición inválida ────────────────────────────────────

    @Test
    void updateStatus_transiciónInválida_lanzaBusinessRuleException() {
        Long restaurantId = 1L;
        Long orderId = 1L;
        Order order = orderWithStatus(orderId, OrderStatus.DELIVERED);

        mockSecurityContext("mesero01");
        when(orderRepo.findById(orderId)).thenReturn(Optional.of(order));
        when(employeeRepo.findByEmail("mesero01")).thenReturn(Optional.of(employee(5L)));

        // DELIVERED → CONFIRMED no está permitido
        assertThatThrownBy(() -> service.updateStatus(restaurantId, orderId, statusRequest("confirmed")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Transición de estado no permitida");

        verify(orderRepo, never()).save(any());
    }

    @Test
    void updateStatus_estadoFinalCancelled_noPermiteOtraTransición() {
        Long restaurantId = 1L;
        Long orderId = 1L;
        Order order = orderWithStatus(orderId, OrderStatus.CANCELLED);

        mockSecurityContext("mesero01");
        when(orderRepo.findById(orderId)).thenReturn(Optional.of(order));
        when(employeeRepo.findByEmail("mesero01")).thenReturn(Optional.of(employee(5L)));

        assertThatThrownBy(() -> service.updateStatus(restaurantId, orderId, statusRequest("pending")))
                .isInstanceOf(BusinessRuleException.class);
    }

    // ── updateStatus: CONFIRMED descuenta inventario ──────────────────────────

    @Test
    void updateStatus_aConfirmed_descuentaInventarioPorReceta() {
        Long restaurantId = 1L;
        Long orderId = 1L;
        Order order = orderWithStatus(orderId, OrderStatus.PENDING);
        // item: menuItem id=10, qty=2

        Supply supply = new Supply();
        supply.setId(20L);

        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setSupply(supply);
        ingredient.setQuantity(new BigDecimal("0.5")); // 0.5 * 2 items = 1.0 en total

        Recipe recipe = new Recipe();
        recipe.getIngredients().add(ingredient);

        mockSecurityContext("mesero01");
        when(orderRepo.findById(orderId)).thenReturn(Optional.of(order));
        when(employeeRepo.findByEmail("mesero01")).thenReturn(Optional.of(employee(5L)));
        when(orderRepo.save(any())).thenReturn(order);
        when(historyRepo.save(any())).thenReturn(new OrderStatusHistory());
        when(mapper.toResponse(any(Order.class), any())).thenReturn(mock(OrderResponse.class));
        when(recipeRepo.findByMenuItemIdAndVariantIdIsNullAndIsActiveTrue(10L)).thenReturn(Optional.of(recipe));

        service.updateStatus(restaurantId, orderId, statusRequest("confirmed"));

        // Debe llamarse register para el suministro con qty = 0.5 * 2 = 1.0
        ArgumentCaptor<InventoryMovementRequest> movCaptor =
                ArgumentCaptor.forClass(InventoryMovementRequest.class);
        verify(inventoryService).registerAs(eq(1L), eq(20L), movCaptor.capture(), any());

        InventoryMovementRequest movReq = movCaptor.getValue();
        assertThat(movReq.getMovementType()).isEqualTo("salida");
        assertThat(movReq.getQuantity()).isEqualByComparingTo("1.0");
    }

    @Test
    void updateStatus_aConfirmed_siInventarioFalla_continúaSinExcepción() {
        Long restaurantId = 1L;
        Long orderId = 1L;
        Order order = orderWithStatus(orderId, OrderStatus.PENDING);

        Supply supply = new Supply();
        supply.setId(20L);
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setSupply(supply);
        ingredient.setQuantity(new BigDecimal("1.0"));
        Recipe recipe = new Recipe();
        recipe.getIngredients().add(ingredient);

        mockSecurityContext("mesero01");
        when(orderRepo.findById(orderId)).thenReturn(Optional.of(order));
        when(employeeRepo.findByEmail("mesero01")).thenReturn(Optional.of(employee(5L)));
        when(orderRepo.save(any())).thenReturn(order);
        when(historyRepo.save(any())).thenReturn(new OrderStatusHistory());
        when(mapper.toResponse(any(Order.class), any())).thenReturn(mock(OrderResponse.class));
        when(recipeRepo.findByMenuItemIdAndVariantIdIsNullAndIsActiveTrue(10L)).thenReturn(Optional.of(recipe));
        // Simula que el descuento falla (ej. stock insuficiente)
        doThrow(new BusinessRuleException("Stock insuficiente"))
                .when(inventoryService).registerAs(anyLong(), anyLong(), any(), any());

        // La orden igual cambia de estado; el error de inventario solo se loguea
        service.updateStatus(restaurantId, orderId, statusRequest("confirmed"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    // ── updateStatus: orden no encontrada ────────────────────────────────────

    @Test
    void updateStatus_ordenNoEncontrada_lanzaResourceNotFoundException() {
        when(orderRepo.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStatus(1L, 99L, statusRequest("confirmed")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ── getByRestaurant: sin filtro devuelve todas ────────────────────────────

    @Test
    void getByRestaurant_sinFiltro_llamaQuerySinStatus() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Order> emptyPage = new PageImpl<>(List.of());
        when(orderRepo.findByRestaurantIdOrderByCreatedAtDesc(1L, pageable)).thenReturn(emptyPage);

        service.getByRestaurant(1L, null, null, pageable);

        verify(orderRepo).findByRestaurantIdOrderByCreatedAtDesc(1L, pageable);
        verify(orderRepo, never()).findByRestaurantIdAndStatusOrderByCreatedAtDesc(any(), any(), any());
    }

    @Test
    void getByRestaurant_listaVacia_llamaQuerySinStatus() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Order> emptyPage = new PageImpl<>(List.of());
        when(orderRepo.findByRestaurantIdOrderByCreatedAtDesc(1L, pageable)).thenReturn(emptyPage);

        service.getByRestaurant(1L, List.of(), null, pageable);

        verify(orderRepo).findByRestaurantIdOrderByCreatedAtDesc(1L, pageable);
        verify(orderRepo, never()).findByRestaurantIdAndStatusOrderByCreatedAtDesc(any(), any(), any());
    }

    // ── getByRestaurant: con filtro de status ─────────────────────────────────

    @Test
    void getByRestaurant_unStatus_llamaQueryConStatus() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Order> emptyPage = new PageImpl<>(List.of());
        when(orderRepo.findByRestaurantIdAndStatusOrderByCreatedAtDesc(1L, OrderStatus.PENDING, pageable))
                .thenReturn(emptyPage);

        service.getByRestaurant(1L, List.of("pending"), null, pageable);

        verify(orderRepo).findByRestaurantIdAndStatusOrderByCreatedAtDesc(1L, OrderStatus.PENDING, pageable);
        verify(orderRepo, never()).findByRestaurantIdOrderByCreatedAtDesc(any(), any());
        verify(orderRepo, never()).findByRestaurantIdAndStatusInOrderByCreatedAtDesc(any(), any(), any());
    }

    @Test
    void getByRestaurant_unStatusEnMayúsculas_esAceptado() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Order> emptyPage = new PageImpl<>(List.of());
        when(orderRepo.findByRestaurantIdAndStatusOrderByCreatedAtDesc(1L, OrderStatus.CONFIRMED, pageable))
                .thenReturn(emptyPage);

        service.getByRestaurant(1L, List.of("CONFIRMED"), null, pageable);

        verify(orderRepo).findByRestaurantIdAndStatusOrderByCreatedAtDesc(1L, OrderStatus.CONFIRMED, pageable);
    }

    @Test
    void getByRestaurant_variosStatus_llamaQueryIN() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Order> emptyPage = new PageImpl<>(List.of());
        List<OrderStatus> expected = List.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY);
        when(orderRepo.findByRestaurantIdAndStatusInOrderByCreatedAtDesc(1L, expected, pageable))
                .thenReturn(emptyPage);

        service.getByRestaurant(1L, List.of("confirmed", "preparing", "ready"), null, pageable);

        verify(orderRepo).findByRestaurantIdAndStatusInOrderByCreatedAtDesc(1L, expected, pageable);
        verify(orderRepo, never()).findByRestaurantIdOrderByCreatedAtDesc(any(), any());
        verify(orderRepo, never()).findByRestaurantIdAndStatusOrderByCreatedAtDesc(any(), any(), any());
    }

    @Test
    void getByRestaurant_statusInválido_lanzaBusinessRuleException() {
        Pageable pageable = PageRequest.of(0, 20);

        assertThatThrownBy(() -> service.getByRestaurant(1L, List.of("inexistente"), null, pageable))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Valor inválido para status");
    }

    // ── getByRestaurant: filtro de fecha ──────────────────────────────────────

    @Test
    void getByRestaurant_soloFecha_llamaQueryDateSinStatus() {
        LocalDate date = LocalDate.of(2026, 4, 20);
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        Pageable pageable = PageRequest.of(0, 20);
        Page<Order> emptyPage = new PageImpl<>(List.of());
        when(orderRepo.findByRestaurantAndDate(1L, start, end, pageable)).thenReturn(emptyPage);

        service.getByRestaurant(1L, null, date, pageable);

        verify(orderRepo).findByRestaurantAndDate(1L, start, end, pageable);
        verify(orderRepo, never()).findByRestaurantIdOrderByCreatedAtDesc(any(), any());
    }

    @Test
    void getByRestaurant_fechaYUnStatus_llamaQueryDateStatus() {
        LocalDate date = LocalDate.of(2026, 4, 20);
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        Pageable pageable = PageRequest.of(0, 20);
        Page<Order> emptyPage = new PageImpl<>(List.of());
        when(orderRepo.findByRestaurantAndStatusAndDate(1L, OrderStatus.DELIVERED, start, end, pageable))
                .thenReturn(emptyPage);

        service.getByRestaurant(1L, List.of("delivered"), date, pageable);

        verify(orderRepo).findByRestaurantAndStatusAndDate(1L, OrderStatus.DELIVERED, start, end, pageable);
        verify(orderRepo, never()).findByRestaurantAndDate(any(), any(), any(), any());
    }

    @Test
    void getByRestaurant_fechaYVariosStatus_llamaQueryDateStatusIn() {
        LocalDate date = LocalDate.of(2026, 4, 20);
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        Pageable pageable = PageRequest.of(0, 20);
        List<OrderStatus> expected = List.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY);
        Page<Order> emptyPage = new PageImpl<>(List.of());
        when(orderRepo.findByRestaurantAndStatusInAndDate(1L, expected, start, end, pageable))
                .thenReturn(emptyPage);

        service.getByRestaurant(1L, List.of("confirmed", "preparing", "ready"), date, pageable);

        verify(orderRepo).findByRestaurantAndStatusInAndDate(1L, expected, start, end, pageable);
        verify(orderRepo, never()).findByRestaurantAndDate(any(), any(), any(), any());
    }

    // ── close-day ──────────────────────────────────────────────────────────────

    private Order activeOrder(Long id, Restaurant r, Employee creator) {
        Order o = new Order();
        o.setId(id);
        o.setRestaurant(r);
        o.setEmployee(creator);
        o.setStatus(OrderStatus.PREPARING);
        o.setTotal(new BigDecimal("100.00"));
        o.setPaymentMethod(PaymentMethod.EFECTIVO);
        return o;
    }

    @Test
    void closeDayAutomatically_usesLocalDayRangeConvertedToUtc_andRecordsNoEmployee() {
        Restaurant r = restaurant(1L);
        r.setTimezone("America/Tijuana");
        Employee creator = employee(5L);
        Order order = activeOrder(10L, r, creator);
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(r));
        when(orderRepo.findActiveOrdersForDay(eq(1L), anyList(), any(), any())).thenReturn(List.of(order));

        var result = service.closeDayAutomatically(1L);

        assertThat(result.closedCount()).isEqualTo(1);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);

        // Rango: desde la medianoche local de ayer hasta la medianoche local de mañana, en UTC
        ZoneId zone = ZoneId.of("America/Tijuana");
        LocalDate today = LocalDate.now(zone);
        LocalDateTime expectedStart = today.minusDays(1).atStartOfDay(zone)
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime expectedEnd = today.plusDays(1).atStartOfDay(zone)
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        verify(orderRepo).findActiveOrdersForDay(eq(1L), anyList(), eq(expectedStart), eq(expectedEnd));
        // Mexicali va detrás de UTC: la medianoche local cae a las 07:00 u 08:00 UTC, nunca a las 00:00
        assertThat(expectedStart.getHour()).isIn(7, 8);

        // El historial del cierre automático queda sin empleado (= sistema)
        ArgumentCaptor<OrderStatusHistory> captor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(historyRepo).save(captor.capture());
        assertThat(captor.getValue().getEmployee()).isNull();
        assertThat(captor.getValue().getToStatus()).isEqualTo(OrderStatus.DELIVERED);
        verify(employeeRepo, never()).findByEmail(any());
    }

    @Test
    void closeDay_manual_recordsAuthenticatedEmployeeInsteadOfOrderCreator() {
        mockSecurityContext("cajero@nortcali.com");
        Employee cashier = employee(7L);
        Employee creator = employee(5L);
        Restaurant r = restaurant(1L);
        r.setTimezone("America/Tijuana");
        Order order = activeOrder(11L, r, creator);
        when(employeeRepo.findByEmail("cajero@nortcali.com")).thenReturn(Optional.of(cashier));
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(r));
        when(orderRepo.findActiveOrdersForDay(eq(1L), anyList(), any(), any())).thenReturn(List.of(order));

        service.closeDay(1L);

        ArgumentCaptor<OrderStatusHistory> captor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(historyRepo).save(captor.capture());
        assertThat(captor.getValue().getEmployee()).isSameAs(cashier);
    }

    @Test
    void closeDay_manual_conPagoPendiente_noCierraNinguna() {
        mockSecurityContext("cajero@nortcali.com");
        Restaurant r = restaurant(1L);
        r.setTimezone("America/Tijuana");
        Order paid = activeOrder(12L, r, employee(5L));
        Order unpaid = activeOrder(13L, r, employee(5L));
        unpaid.setPaymentMethod(null);
        unpaid.setFolio("ORD-13");
        when(employeeRepo.findByEmail("cajero@nortcali.com")).thenReturn(Optional.of(employee(7L)));
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(r));
        when(orderRepo.findActiveOrdersForDay(eq(1L), anyList(), any(), any())).thenReturn(List.of(paid, unpaid));

        assertThatThrownBy(() -> service.closeDay(1L))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("ORD-13");
        assertThat(paid.getStatus()).isEqualTo(OrderStatus.PREPARING);
    }

    @Test
    void closeDayAutomatically_dejaAbiertasLasDePagoPendiente() {
        Restaurant r = restaurant(1L);
        r.setTimezone("America/Tijuana");
        Order paid = activeOrder(12L, r, employee(5L));
        Order unpaid = activeOrder(13L, r, employee(5L));
        unpaid.setPaymentMethod(null);
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(r));
        when(orderRepo.findActiveOrdersForDay(eq(1L), anyList(), any(), any())).thenReturn(List.of(paid, unpaid));

        assertThat(service.closeDayAutomatically(1L).closedCount()).isEqualTo(1);
        assertThat(paid.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(unpaid.getStatus()).isEqualTo(OrderStatus.PREPARING);
    }

    @Test
    void updateStatus_aEntregada_registraElPagoYLoPasaALaVenta() {
        mockSecurityContext("cajero@nortcali.com");
        Order order = orderWithStatus(20L, OrderStatus.READY);
        order.setSource(com.nortcali.api.entity.enums.OrderSource.POS);
        order.setTotal(new BigDecimal("100.00"));
        when(orderRepo.findById(20L)).thenReturn(Optional.of(order));
        when(employeeRepo.findByEmail("cajero@nortcali.com")).thenReturn(Optional.of(employee(7L)));

        assertThatThrownBy(() -> service.updateStatus(1L, 20L, statusRequest("delivered")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.READY);

        PaymentRequest cash = new PaymentRequest();
        cash.setMethod("efectivo");
        OrderStatusUpdateRequest request = statusRequest("delivered");
        request.setPayments(List.of(cash));
        service.updateStatus(1L, 20L, request);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(order.getPayments()).hasSize(1);
        verify(saleService).createFromOrder(eq(20L), any(), eq(PaymentMethod.EFECTIVO));
    }

    // ── cancelar ───────────────────────────────────────────────────────────────

    private OrderStatusUpdateRequest cancelRequest(String reason) {
        OrderStatusUpdateRequest r = statusRequest("cancelled");
        r.setReason(reason);
        return r;
    }

    private Order cancellable(OrderStatus status, Employee employee, String... roles) {
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(new UsernamePasswordAuthenticationToken("x@nortcali.com", null,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList(roles)));
        SecurityContextHolder.setContext(ctx);
        Order order = orderWithStatus(30L, status);
        DiningTable table = new DiningTable();
        table.setId(4L);
        order.setTable(table);
        when(orderRepo.findById(30L)).thenReturn(Optional.of(order));
        when(employeeRepo.findByEmail("x@nortcali.com")).thenReturn(Optional.of(employee));
        return order;
    }

    @Test
    void cancelar_sinMotivo_seRechaza() {
        Order order = cancellable(OrderStatus.CONFIRMED, employee(7L), "ROLE_ADMIN");
        assertThatThrownBy(() -> service.updateStatus(1L, 30L, cancelRequest("  ")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void cancelar_ordenActiva_registraMotivoYResponsable_yLiberaMesa() {
        Employee cashier = employee(7L);
        Order order = cancellable(OrderStatus.PREPARING, cashier, "ROLE_CASHIER");
        service.updateStatus(1L, 30L, cancelRequest(" El cliente canceló "));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancelReason()).isEqualTo("El cliente canceló");
        assertThat(order.getCancelledBy()).isSameAs(cashier);
        assertThat(order.getCancelledAt()).isNotNull();
        verify(diningTableService).release(4L);
        verify(saleService, never()).voidLinkedSale(any());
    }

    @Test
    void cancelar_entregada_porCajero_seRechaza() {
        Order order = cancellable(OrderStatus.DELIVERED, employee(7L), "ROLE_CASHIER");
        assertThatThrownBy(() -> service.updateStatus(1L, 30L, cancelRequest("Error")))
                .isInstanceOf(com.nortcali.api.exception.ForbiddenException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        verify(saleService, never()).voidLinkedSale(any());
    }

    @Test
    void cancelar_entregada_porAdmin_anulaLaVenta_sinTocarLaMesa() {
        Order order = cancellable(OrderStatus.DELIVERED, employee(7L), "ROLE_ADMIN");
        service.updateStatus(1L, 30L, cancelRequest("Error al capturar"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        verify(saleService).voidLinkedSale(30L);
        verify(diningTableService, never()).release(any());
    }
}
