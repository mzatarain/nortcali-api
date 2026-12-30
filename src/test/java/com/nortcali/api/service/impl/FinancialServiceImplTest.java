package com.nortcali.api.service.impl;

import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.mapper.FinancialPeriodMapper;
import com.nortcali.api.repository.ExpenseRepository;
import com.nortcali.api.repository.FinancialPeriodRepository;
import com.nortcali.api.repository.IncomeRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.SaleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinancialServiceImplTest {

    @Mock FinancialPeriodRepository periodRepo;
    @Mock RestaurantRepository restaurantRepo;
    @Mock SaleRepository saleRepo;
    @Mock ExpenseRepository expenseRepo;
    @Mock IncomeRepository incomeRepo;
    @Mock FinancialPeriodMapper mapper;

    @InjectMocks FinancialServiceImpl service;

    @Test
    void utilidadDescuentaComisionesYGastos() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(new Restaurant()));
        when(saleRepo.sumByRestaurantAndPeriod(1L, from, to)).thenReturn(new BigDecimal("1000.00"));
        when(saleRepo.sumCommissionByRestaurantAndPeriod(1L, from, to)).thenReturn(new BigDecimal("300.00"));
        when(expenseRepo.sumByRestaurantAndPeriod(1L, from, to)).thenReturn(new BigDecimal("200.00"));
        when(incomeRepo.sumByRestaurantAndPeriod(1L, from, to)).thenReturn(new BigDecimal("50.00"));

        var summary = service.getSummary(1L, "monthly", "2026-12");

        assertThat(summary.totalCommissions()).isEqualByComparingTo("300.00");
        assertThat(summary.netProfit()).isEqualByComparingTo("550.00");
    }
}
