package com.nortcali.api.repository;

import com.nortcali.api.dto.response.CustomerPurchaseStatsResponse;
import com.nortcali.api.entity.enums.OrderStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class CustomerPurchaseStatsIntegrationTest {

    private static final long RESTAURANT = 9001L;
    private static final long OTHER_RESTAURANT = 9002L;

    @Autowired OrderRepository orderRepo;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        // Solo interesan clientes y órdenes: se omiten restaurante, empleado, etc.
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        customer(9101, true);
        customer(9102, true);
        customer(9103, false);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM orders WHERE restaurant_id IN (?, ?)", RESTAURANT, OTHER_RESTAURANT);
        jdbc.update("DELETE FROM customers WHERE restaurant_id = ?", RESTAURANT);
        jdbc.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }

    @Test
    void sumsOnlyDeliveredOrdersOfActiveCustomersInTheRestaurant() {
        order("A", RESTAURANT, 9101L, "delivered", "150.50", "2026-10-01T18:00:00");
        order("B", RESTAURANT, 9101L, "delivered", "200.00", "2026-11-10T18:00:00");
        order("C", RESTAURANT, 9101L, "cancelled", "999.00", "2026-12-20T18:00:00");
        order("D", OTHER_RESTAURANT, 9101L, "delivered", "999.00", "2026-12-21T18:00:00");
        order("E", RESTAURANT, 9103L, "delivered", "80.00", "2026-12-01T18:00:00");
        order("F", RESTAURANT, null, "delivered", "70.00", "2026-12-01T18:00:00");

        List<CustomerPurchaseStatsResponse> stats =
                orderRepo.findCustomerPurchaseStats(RESTAURANT, OrderStatus.DELIVERED);

        assertThat(stats).singleElement().satisfies(s -> {
            assertThat(s.customerId()).isEqualTo(9101L);
            assertThat(s.orders()).isEqualTo(2L);
            assertThat(s.totalSpent()).isEqualByComparingTo("350.50");
            assertThat(s.firstOrderAt()).isEqualTo(createdAt("A"));
            assertThat(s.lastOrderAt()).isEqualTo(createdAt("B"));
        });
    }

    /** La fecha como la lee Hibernate (UTC): el INSERT directo por JDBC usa la zona de la JVM. */
    private LocalDateTime createdAt(String folio) {
        Long id = jdbc.queryForObject("SELECT id FROM orders WHERE folio = ?", Long.class, "STATS-" + folio);
        return orderRepo.findById(id).orElseThrow().getCreatedAt();
    }

    private void customer(long id, boolean active) {
        jdbc.update("INSERT INTO customers (id, first_name, phone, is_active, restaurant_id) VALUES (?, 'Cliente', ?, ?, ?)",
                id, "555000" + id, active, RESTAURANT);
    }

    private void order(String folio, long restaurantId, Long customerId, String status, String total, String createdAt) {
        jdbc.update("""
                INSERT INTO orders (folio, order_type, source, status, total, created_at, restaurant_id,
                                    customer_id, employee_id, phone_was_pending)
                VALUES (?, 'takeout', 'pos', ?, ?, ?, ?, ?, 1, FALSE)""",
                "STATS-" + folio, status, new BigDecimal(total), LocalDateTime.parse(createdAt),
                restaurantId, customerId);
    }
}
