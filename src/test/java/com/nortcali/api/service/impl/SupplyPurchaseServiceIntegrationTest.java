package com.nortcali.api.service.impl;

import com.nortcali.api.dto.request.SupplyPurchaseRequest;
import com.nortcali.api.dto.response.SupplyPurchaseResponse;
import com.nortcali.api.entity.*;
import com.nortcali.api.entity.enums.MovementType;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.repository.InventoryMovementRepository;
import com.nortcali.api.service.SupplyPurchaseService;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Los datos se guardan en H2 y se deshacen al final de cada prueba. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SupplyPurchaseServiceIntegrationTest {

    private static final String EMAIL = "compras@prueba.test";
    private static final LocalDate DATE = LocalDate.of(2026, 12, 29);

    @Autowired SupplyPurchaseService service;
    @Autowired InventoryMovementRepository movementRepo;
    @Autowired EntityManager em;
    @Autowired Validator validator;

    private Restaurant restaurant;
    private Restaurant other;
    private Unit unit;
    private ExpenseCategory category;
    private Supply cheese;
    private Supply pepperoni;

    @BeforeEach
    void setUp() {
        Country country = new Country();
        country.setName("México");
        em.persist(country);
        State state = new State();
        state.setName("Baja California");
        state.setCountry(country);
        em.persist(state);
        City city = new City();
        city.setName("Tijuana");
        city.setState(state);
        em.persist(city);
        Tenant tenant = new Tenant();
        tenant.setName("Compras");
        em.persist(tenant);
        restaurant = restaurant("Compras", tenant, city, state, country);
        other = restaurant("Otro", tenant, city, state, country);
        unit = new Unit();
        unit.setName("Kilogramo");
        unit.setAbbreviation("kg");
        unit.setTenant(tenant);
        em.persist(unit);
        category = category(restaurant);

        Employee employee = new Employee();
        employee.setFirstName("Ana");
        employee.setLastName("Prueba");
        employee.setUsername("compras");
        employee.setEmail(EMAIL);
        employee.setPassword("x");
        employee.setRole("MANAGER");
        employee.setStatus("ACTIVE");
        employee.setHireDate(DATE);
        employee.setTenantId(tenant.getId());
        em.persist(employee);

        cheese = supply(restaurant, "Queso", "0.045", "82.00");
        pepperoni = supply(restaurant, "Pepperoni", "0", "136.00");
        em.flush();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(EMAIL, null, List.of()));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void addsStockSetsLastCostAndCreatesOneExpenseForTheTotal() {
        SupplyPurchaseResponse response = service.register(restaurant.getId(), request(category.getId(),
                line(cheese, "5", "425", "3"), line(pepperoni, "1.5", "210", null)));
        reload();

        assertThat(cheese.getCurrentStock()).isEqualByComparingTo("5.045");
        assertThat(cheese.getUnitCost()).isEqualByComparingTo("85");
        assertThat(cheese.getMinimumStock()).isEqualByComparingTo("3");
        assertThat(pepperoni.getCurrentStock()).isEqualByComparingTo("1.5");
        assertThat(pepperoni.getUnitCost()).isEqualByComparingTo("140");
        assertThat(pepperoni.getMinimumStock()).as("sin mínimo en el request se conserva").isEqualByComparingTo("1");

        assertThat(movementRepo.findBySupplyIdOrderByCreatedAtDesc(cheese.getId())).singleElement()
                .satisfies(m -> {
                    assertThat(m.getMovementType()).isEqualTo(MovementType.ENTRADA);
                    assertThat(m.getQuantity()).isEqualByComparingTo("5");
                    assertThat(m.getEmployee().getEmail()).isEqualTo(EMAIL);
                });

        SupplyPurchase purchase = em.find(SupplyPurchase.class, response.id());
        assertThat(purchase.getTotal()).isEqualByComparingTo("635");
        assertThat(purchase.getItems()).hasSize(2);
        Expense expense = purchase.getExpense();
        assertThat(expense.getConcept()).isEqualTo("Fenner");
        assertThat(expense.getAmount()).isEqualByComparingTo("635");
        assertThat(expense.getExpenseDate()).isEqualTo(DATE);
        assertThat(expense.getCategory().getId()).isEqualTo(category.getId());
        assertThat(expense.isPaid()).isTrue();
        assertThat(expenseCount()).isEqualTo(1);
    }

    @Test
    void withoutCategoryItDoesNotCreateAnExpense() {
        SupplyPurchaseResponse response = service.register(restaurant.getId(),
                request(null, line(cheese, "3", "250", null)));
        reload();

        assertThat(response.expenseId()).isNull();
        assertThat(expenseCount()).isZero();
        assertThat(cheese.getUnitCost()).as("redondeado a centavos").isEqualByComparingTo("83.33");
    }

    @Test
    void rejectsSuppliesAndCategoriesFromAnotherRestaurant() {
        Supply foreign = supply(other, "Ajeno", "0", "10");
        Long foreignCategory = category(other).getId();

        assertThatThrownBy(() -> service.register(restaurant.getId(), request(null, line(foreign, "1", "10", null))))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.register(restaurant.getId(),
                request(foreignCategory, line(cheese, "1", "10", null))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsRepeatedOrInactiveSupplies() {
        assertThatThrownBy(() -> service.register(restaurant.getId(),
                request(null, line(cheese, "1", "80", null), line(cheese, "2", "160", null))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("repetido");

        pepperoni.setActive(false);
        assertThatThrownBy(() -> service.register(restaurant.getId(), request(null, line(pepperoni, "1", "80", null))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("inactivo");
    }

    /** Sin la transacción de la prueba: el fallo del segundo renglón debe deshacer el primero. */
    @Test
    void failureInOneLineSavesNothing() {
        pepperoni.setActive(false);
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            assertThatThrownBy(() -> service.register(restaurant.getId(), request(category.getId(),
                    line(cheese, "5", "425", null), line(pepperoni, "1", "140", null))))
                    .isInstanceOf(BusinessRuleException.class);

            Supply saved = em.find(Supply.class, cheese.getId());
            assertThat(saved.getCurrentStock()).isEqualByComparingTo("0.045");
            assertThat(saved.getUnitCost()).isEqualByComparingTo("82");
            assertThat(movementRepo.findBySupplyIdOrderByCreatedAtDesc(cheese.getId())).isEmpty();
            assertThat(expenseCount()).isZero();
        } finally {
            // Esta prueba sí guardó sus datos: se borran para no afectar a otras que comparten H2
            TestTransaction.start();
            TestTransaction.flagForCommit();
            deleteCommitted();
            TestTransaction.end();
        }
    }

    @Test
    void validatesAmountsDateAndEmptyPurchases() {
        assertThat(validator.validate(request(null, line(cheese, "0", "10", null)))).hasSize(1);
        assertThat(validator.validate(request(null, line(cheese, "1", "0", null)))).hasSize(1);
        assertThat(validator.validate(request(null, line(cheese, "1.2345", "10", null)))).hasSize(1);
        assertThat(validator.validate(request(null))).hasSize(1);
        SupplyPurchaseRequest future = request(null, line(cheese, "1", "10", null));
        future.setPurchaseDate(LocalDate.now().plusDays(2));
        assertThat(validator.validate(future)).hasSize(1);
        assertThat(validator.validate(request(null, line(cheese, "1.234", "10.50", "0")))).isEmpty();
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private void reload() {
        em.flush();
        em.clear();
        cheese = em.find(Supply.class, cheese.getId());
        pepperoni = em.find(Supply.class, pepperoni.getId());
    }

    private long expenseCount() {
        return em.createQuery("SELECT COUNT(e) FROM Expense e WHERE e.restaurant.id = :id", Long.class)
                .setParameter("id", restaurant.getId()).getSingleResult();
    }

    private void deleteCommitted() {
        List<Long> restaurants = List.of(restaurant.getId(), other.getId());
        em.createQuery("DELETE FROM Supply s WHERE s.restaurant.id IN :ids").setParameter("ids", restaurants).executeUpdate();
        em.createQuery("DELETE FROM ExpenseCategory c WHERE c.restaurant.id IN :ids").setParameter("ids", restaurants).executeUpdate();
        em.createQuery("DELETE FROM Employee e WHERE e.email = :email").setParameter("email", EMAIL).executeUpdate();
        em.createQuery("DELETE FROM Unit u WHERE u.id = :id").setParameter("id", unit.getId()).executeUpdate();
        City city = restaurant.getCity();
        em.createQuery("DELETE FROM Restaurant r WHERE r.id IN :ids").setParameter("ids", restaurants).executeUpdate();
        em.createQuery("DELETE FROM Tenant t WHERE t.id = :id").setParameter("id", restaurant.getTenant().getId()).executeUpdate();
        em.createQuery("DELETE FROM City c WHERE c.id = :id").setParameter("id", city.getId()).executeUpdate();
        em.createQuery("DELETE FROM State s WHERE s.id = :id").setParameter("id", city.getState().getId()).executeUpdate();
        em.createQuery("DELETE FROM Country c WHERE c.id = :id")
                .setParameter("id", city.getState().getCountry().getId()).executeUpdate();
    }

    private static SupplyPurchaseRequest request(Long categoryId, SupplyPurchaseRequest.Item... items) {
        SupplyPurchaseRequest request = new SupplyPurchaseRequest();
        request.setPurchaseDate(DATE);
        request.setPlace(" Fenner ");
        request.setExpenseCategoryId(categoryId);
        request.setItems(List.of(items));
        return request;
    }

    private static SupplyPurchaseRequest.Item line(Supply supply, String quantity, String total, String minimum) {
        SupplyPurchaseRequest.Item item = new SupplyPurchaseRequest.Item();
        item.setSupplyId(supply.getId());
        item.setQuantity(new BigDecimal(quantity));
        item.setTotalCost(new BigDecimal(total));
        item.setMinimumStock(minimum == null ? null : new BigDecimal(minimum));
        return item;
    }

    private Restaurant restaurant(String name, Tenant tenant, City city, State state, Country country) {
        Restaurant r = new Restaurant();
        r.setName(name);
        r.setTenant(tenant);
        r.setTimezone("America/Tijuana");
        r.setCity(city);
        r.setState(state);
        r.setCountry(country);
        em.persist(r);
        return r;
    }

    private ExpenseCategory category(Restaurant owner) {
        ExpenseCategory c = new ExpenseCategory();
        c.setName("Compra de Insumos");
        c.setRestaurant(owner);
        em.persist(c);
        return c;
    }

    private Supply supply(Restaurant owner, String name, String stock, String cost) {
        Supply s = new Supply();
        s.setName(name);
        s.setRestaurant(owner);
        s.setUnit(unit);
        s.setCurrentStock(new BigDecimal(stock));
        s.setMinimumStock(BigDecimal.ONE);
        s.setUnitCost(new BigDecimal(cost));
        em.persist(s);
        return s;
    }
}
