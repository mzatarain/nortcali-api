package com.nortcali.api.service.impl;

import com.nortcali.api.service.TenantScopedLookup;
import com.nortcali.api.dto.request.ExpenseCategoryRequest;
import com.nortcali.api.dto.request.ExpensePaidRequest;
import com.nortcali.api.dto.request.ExpenseRequest;
import com.nortcali.api.dto.response.ExpenseCategoryResponse;
import com.nortcali.api.dto.response.ExpenseResponse;
import com.nortcali.api.entity.Expense;
import com.nortcali.api.entity.ExpenseCategory;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.mapper.ExpenseMapper;
import com.nortcali.api.repository.*;
import com.nortcali.api.service.ExpenseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
@Slf4j
public class ExpenseServiceImpl implements ExpenseService {

    private final TenantScopedLookup lookup;

    private final ExpenseRepository expenseRepo;
    private final ExpenseCategoryRepository categoryRepo;
    private final RestaurantRepository restaurantRepo;
    private final EmployeeRepository employeeRepo;
    private final ExpenseMapper mapper;

    public ExpenseServiceImpl(ExpenseRepository expenseRepo,
                              ExpenseCategoryRepository categoryRepo,
                              RestaurantRepository restaurantRepo,
                              EmployeeRepository employeeRepo,
                              ExpenseMapper mapper,
                              TenantScopedLookup lookup) {
        this.lookup = lookup;
        this.expenseRepo = expenseRepo;
        this.categoryRepo = categoryRepo;
        this.restaurantRepo = restaurantRepo;
        this.employeeRepo = employeeRepo;
        this.mapper = mapper;
    }

    @Override @Transactional(readOnly = true)
    public List<ExpenseCategoryResponse> getCategoriesByRestaurant(Long restaurantId) {
        return categoryRepo.findByRestaurantId(restaurantId).stream().map(mapper::toCategoryResponse).toList();
    }

    @Override
    public ExpenseCategoryResponse createCategory(Long restaurantId, ExpenseCategoryRequest request) {
        restaurantRepo.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        ExpenseCategory entity = mapper.toCategoryEntity(request);
        entity.setRestaurant(restaurantRepo.getReferenceById(restaurantId));
        return mapper.toCategoryResponse(categoryRepo.save(entity));
    }

    @Override
    public ExpenseCategoryResponse updateCategory(Long restaurantId, Long id, ExpenseCategoryRequest request) {
        ExpenseCategory entity = findOwnedCategory(restaurantId, id);
        mapper.updateCategory(request, entity);
        return mapper.toCategoryResponse(categoryRepo.save(entity));
    }

    @Override
    public void deleteCategory(Long restaurantId, Long id) {
        ExpenseCategory entity = findOwnedCategory(restaurantId, id);
        entity.setActive(false);
        categoryRepo.save(entity);
    }

    @Override @Transactional(readOnly = true)
    public Page<ExpenseResponse> getByRestaurant(Long restaurantId, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        if (startDate != null && endDate != null) {
            return expenseRepo.findByRestaurantIdAndExpenseDateBetweenAndIsActiveTrueOrderByExpenseDateDesc(
                    restaurantId, startDate, endDate, pageable).map(mapper::toResponse);
        }
        if (startDate != null) {
            return expenseRepo.findByRestaurantIdAndExpenseDateBetweenAndIsActiveTrueOrderByExpenseDateDesc(
                    restaurantId, startDate, LocalDate.of(9999, 12, 31), pageable).map(mapper::toResponse);
        }
        if (endDate != null) {
            return expenseRepo.findByRestaurantIdAndExpenseDateBetweenAndIsActiveTrueOrderByExpenseDateDesc(
                    restaurantId, LocalDate.of(1970, 1, 1), endDate, pageable).map(mapper::toResponse);
        }
        return expenseRepo.findByRestaurantIdAndIsActiveTrueOrderByExpenseDateDesc(restaurantId, pageable)
                .map(mapper::toResponse);
    }

    @Override @Transactional(readOnly = true)
    public ExpenseResponse getById(Long restaurantId, Long id) {
        return mapper.toResponse(findOwned(restaurantId, id));
    }

    @Override
    public ExpenseResponse create(Long restaurantId, ExpenseRequest request) {
        restaurantRepo.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        var category = lookup.expenseCategory(restaurantId, request.getCategoryId());
        // El responsable sale del token, nunca del cuerpo del request (auditoría 2026-12-15)
        var employee = lookup.authenticatedEmployee();

        Expense entity = mapper.toEntity(request);
        entity.setRestaurant(restaurantRepo.getReferenceById(restaurantId));
        entity.setCategory(category);
        entity.setEmployee(employee);
        // Un gasto se registra como pagado salvo que el cliente indique lo contrario
        entity.setPaid(request.getIsPaid() == null || request.getIsPaid());
        return mapper.toResponse(expenseRepo.save(entity));
    }

    @Override
    public ExpenseResponse update(Long restaurantId, Long id, ExpenseRequest request) {
        Expense entity = findOwned(restaurantId, id);
        var category = lookup.expenseCategory(restaurantId, request.getCategoryId());
        // Al editar se conserva quién registró el movimiento (no se acepta un employeeId del cliente)
        mapper.updateEntity(request, entity);
        entity.setCategory(category);
        // Sin isPaid en el request se conserva el estado actual
        if (request.getIsPaid() != null) {
            entity.setPaid(request.getIsPaid());
        }
        return mapper.toResponse(expenseRepo.save(entity));
    }

    @Override
    public ExpenseResponse updatePaidStatus(Long restaurantId, Long expenseId, ExpensePaidRequest request) {
        log.info("updatePaidStatus called - restaurantId={}, expenseId={}", restaurantId, expenseId);
        Expense entity = expenseRepo.findByIdAndRestaurantId(expenseId, restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense", expenseId));
        entity.setPaid(request.getIsPaid());
        return mapper.toResponse(expenseRepo.save(entity));
    }

    @Override
    public void deactivate(Long restaurantId, Long id) {
        Expense entity = findOwned(restaurantId, id);
        entity.setActive(false);
        expenseRepo.save(entity);
    }

    private Expense findOrThrow(Long id) {
        return expenseRepo.findById(id).orElseThrow(() -> new ResourceNotFoundException("Expense", id));
    }

    /** Busca el registro solo dentro del restaurante de la ruta — 404 si es de otro restaurante (no revela que existe). */
    private Expense findOwned(Long restaurantId, Long id) {
        Expense entity = findOrThrow(id);
        if (!entity.getRestaurant().getId().equals(restaurantId)) {
            throw new ResourceNotFoundException("Expense", id);
        }
        return entity;
    }

    private ExpenseCategory findOwnedCategory(Long restaurantId, Long id) {
        ExpenseCategory entity = categoryRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("ExpenseCategory", id));
        if (!entity.getRestaurant().getId().equals(restaurantId)) {
            throw new ResourceNotFoundException("ExpenseCategory", id);
        }
        return entity;
    }
}
