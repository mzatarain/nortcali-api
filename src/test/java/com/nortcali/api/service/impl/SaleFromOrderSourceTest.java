package com.nortcali.api.service.impl;

import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.Order;
import com.nortcali.api.entity.OrderItem;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.entity.Sale;
import com.nortcali.api.entity.SalesSource;
import com.nortcali.api.entity.Tenant;
import com.nortcali.api.entity.enums.OrderSource;
import com.nortcali.api.entity.enums.PaymentMethod;
import com.nortcali.api.repository.CashSessionRepository;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.OrderRepository;
import com.nortcali.api.repository.SaleRepository;
import com.nortcali.api.repository.SalesSourceRepository;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** La venta creada al entregar una orden conserva el canal por el que llegó. */
@ExtendWith(MockitoExtension.class)
class SaleFromOrderSourceTest {

    @Mock SaleRepository saleRepo;
    @Mock SalesSourceRepository sourceRepo;
    @Mock EmployeeRepository employeeRepo;
    @Mock OrderRepository orderRepo;
    @Mock CashSessionRepository cashSessionRepo;

    @InjectMocks SaleServiceImpl service;

    @ParameterizedTest
    @CsvSource({"POS,Mostrador", "PHONE,Teléfono", "WHATSAPP,WhatsApp",
            "RAPPI,Rappi", "UBER_EATS,Uber Eats", "DIDI_FOOD,Didi Food"})
    void ventaUsaLaFuenteDeLaOrden(OrderSource orderSource, String expectedName) {
        Tenant tenant = new Tenant();
        tenant.setId(1L);
        Restaurant restaurant = new Restaurant();
        restaurant.setId(1L);
        restaurant.setTenant(tenant);
        restaurant.setTimezone("America/Tijuana");
        Order order = new Order();
        order.setRestaurant(restaurant);
        order.setSource(orderSource);
        OrderItem item = new OrderItem();
        item.setQuantity(1);
        item.setUnitPrice(new BigDecimal("200.00"));
        item.setSubtotal(new BigDecimal("200.00"));
        order.setItems(List.of(item));
        SalesSource source = new SalesSource();
        source.setName(expectedName);
        source.setCommissionPct(new BigDecimal("30.00"));

        when(orderRepo.findById(5L)).thenReturn(Optional.of(order));
        when(employeeRepo.findById(2L)).thenReturn(Optional.of(new Employee()));
        when(cashSessionRepo.findByRestaurantIdAndStatus(any(), any())).thenReturn(Optional.empty());
        when(sourceRepo.findByNameIgnoreCaseAndIsActiveTrueAndTenantId(expectedName, 1L))
                .thenReturn(Optional.of(source));

        service.createFromOrder(5L, 2L, PaymentMethod.MIXTO);

        ArgumentCaptor<Sale> sale = ArgumentCaptor.forClass(Sale.class);
        verify(saleRepo).save(sale.capture());
        assertThat(sale.getValue().getSource()).isSameAs(source);
        assertThat(sale.getValue().getPaymentMethod()).isEqualTo(PaymentMethod.MIXTO);
        assertThat(sale.getValue().getCommission()).isEqualByComparingTo("60.00");
    }
}
