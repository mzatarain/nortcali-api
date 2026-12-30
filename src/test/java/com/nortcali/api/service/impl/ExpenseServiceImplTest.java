package com.nortcali.api.service.impl;

import com.nortcali.api.dto.request.ExpenseRequest;
import com.nortcali.api.entity.Expense;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.mapper.ExpenseMapper;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.ExpenseCategoryRepository;
import com.nortcali.api.repository.ExpenseRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.service.TenantScopedLookup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceImplTest {

    @Mock ExpenseRepository expenseRepo;
    @Mock ExpenseCategoryRepository categoryRepo;
    @Mock RestaurantRepository restaurantRepo;
    @Mock EmployeeRepository employeeRepo;
    @Mock ExpenseMapper mapper;
    @Mock TenantScopedLookup lookup;

    @InjectMocks ExpenseServiceImpl service;

    @Test
    void create_withoutIsPaid_savesAsPaid() {
        assertThat(createWith(null).isPaid()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void create_withIsPaid_respectsRequest(boolean isPaid) {
        assertThat(createWith(isPaid).isPaid()).isEqualTo(isPaid);
    }

    @ParameterizedTest
    @CsvSource({"true,,true", "false,,false", "true,false,false", "false,true,true"})
    void update_keepsCurrentStatusUnlessRequested(boolean current, Boolean requested, boolean expected) {
        Restaurant restaurant = new Restaurant();
        restaurant.setId(1L);
        Expense entity = new Expense();
        entity.setRestaurant(restaurant);
        entity.setPaid(current);
        when(expenseRepo.findById(5L)).thenReturn(Optional.of(entity));

        ExpenseRequest request = new ExpenseRequest();
        request.setIsPaid(requested);
        service.update(1L, 5L, request);

        assertThat(entity.isPaid()).isEqualTo(expected);
    }

    private Expense createWith(Boolean isPaid) {
        ExpenseRequest request = new ExpenseRequest();
        request.setIsPaid(isPaid);
        Expense entity = new Expense();
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(new Restaurant()));
        when(mapper.toEntity(request)).thenReturn(entity);
        service.create(1L, request);
        return entity;
    }
}
