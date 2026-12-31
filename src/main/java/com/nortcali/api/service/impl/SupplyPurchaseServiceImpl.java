package com.nortcali.api.service.impl;

import com.nortcali.api.dto.request.ExpenseRequest;
import com.nortcali.api.dto.request.SupplyPurchaseRequest;
import com.nortcali.api.dto.response.SupplyPurchaseResponse;
import com.nortcali.api.dto.response.SupplyResponse;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.InventoryMovement;
import com.nortcali.api.entity.Supply;
import com.nortcali.api.entity.SupplyPurchase;
import com.nortcali.api.entity.SupplyPurchaseItem;
import com.nortcali.api.entity.enums.MovementType;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.mapper.SupplyMapper;
import com.nortcali.api.repository.ExpenseRepository;
import com.nortcali.api.repository.InventoryMovementRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.SupplyPurchaseRepository;
import com.nortcali.api.service.ExpenseService;
import com.nortcali.api.service.SupplyPurchaseService;
import com.nortcali.api.service.TenantScopedLookup;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Una compra suma existencias, fija el costo unitario al último precio pagado y crea el gasto, todo en
 * una transacción. Por eso guarda los movimientos directamente: {@code InventoryMovementService}
 * abre una transacción nueva por movimiento y dejaría la compra a medias si algo falla después.
 */
@Service
@Transactional
@Slf4j
public class SupplyPurchaseServiceImpl implements SupplyPurchaseService {

    /** Decimales de {@code supplies.unit_cost} en MySQL. */
    private static final int UNIT_COST_SCALE = 2;

    private final SupplyPurchaseRepository purchaseRepo;
    private final InventoryMovementRepository movementRepo;
    private final ExpenseRepository expenseRepo;
    private final RestaurantRepository restaurantRepo;
    private final ExpenseService expenseService;
    private final SupplyMapper supplyMapper;
    private final TenantScopedLookup lookup;

    public SupplyPurchaseServiceImpl(SupplyPurchaseRepository purchaseRepo,
                                     InventoryMovementRepository movementRepo,
                                     ExpenseRepository expenseRepo,
                                     RestaurantRepository restaurantRepo,
                                     ExpenseService expenseService,
                                     SupplyMapper supplyMapper,
                                     TenantScopedLookup lookup) {
        this.purchaseRepo = purchaseRepo;
        this.movementRepo = movementRepo;
        this.expenseRepo = expenseRepo;
        this.restaurantRepo = restaurantRepo;
        this.expenseService = expenseService;
        this.supplyMapper = supplyMapper;
        this.lookup = lookup;
    }

    @Override
    public SupplyPurchaseResponse register(Long restaurantId, SupplyPurchaseRequest request) {
        Employee employee = lookup.authenticatedEmployee();

        SupplyPurchase purchase = new SupplyPurchase();
        purchase.setRestaurant(restaurantRepo.getReferenceById(restaurantId));
        purchase.setEmployee(employee);
        purchase.setPurchaseDate(request.getPurchaseDate());
        purchase.setPlace(request.getPlace().trim());

        BigDecimal total = BigDecimal.ZERO;
        Set<Long> seen = new HashSet<>();
        List<SupplyResponse> updated = new ArrayList<>();
        for (SupplyPurchaseRequest.Item line : request.getItems()) {
            if (!seen.add(line.getSupplyId())) {
                throw new BusinessRuleException("Un insumo está repetido en la compra");
            }
            Supply supply = lookup.supply(restaurantId, line.getSupplyId());
            if (!supply.isActive()) {
                throw new BusinessRuleException("El insumo '" + supply.getName() + "' está inactivo");
            }
            receive(supply, line, employee);
            updated.add(supplyMapper.toResponse(supply));

            SupplyPurchaseItem item = new SupplyPurchaseItem();
            item.setSupply(supply);
            item.setQuantity(line.getQuantity());
            item.setTotalCost(line.getTotalCost());
            purchase.addItem(item);
            total = total.add(line.getTotalCost());
        }
        purchase.setTotal(total);

        Long expenseId = null;
        if (request.getExpenseCategoryId() != null) {
            expenseId = createExpense(restaurantId, request.getExpenseCategoryId(), purchase);
            purchase.setExpense(expenseRepo.getReferenceById(expenseId));
        }

        purchaseRepo.save(purchase);
        log.info("Compra {} registrada en restaurante {}: {} insumos", purchase.getId(), restaurantId, updated.size());
        return new SupplyPurchaseResponse(purchase.getId(), purchase.getPurchaseDate(), purchase.getPlace(),
                total, expenseId, updated);
    }

    private void receive(Supply supply, SupplyPurchaseRequest.Item line, Employee employee) {
        supply.setCurrentStock(supply.getCurrentStock().add(line.getQuantity()));
        supply.setUnitCost(line.getTotalCost().divide(line.getQuantity(), UNIT_COST_SCALE, RoundingMode.HALF_UP));
        if (line.getMinimumStock() != null) {
            supply.setMinimumStock(line.getMinimumStock());
        }

        InventoryMovement movement = new InventoryMovement();
        movement.setSupply(supply);
        movement.setEmployee(employee);
        movement.setMovementType(MovementType.ENTRADA);
        movement.setQuantity(line.getQuantity());
        movementRepo.save(movement);
    }

    private Long createExpense(Long restaurantId, Long categoryId, SupplyPurchase purchase) {
        ExpenseRequest expense = new ExpenseRequest();
        expense.setConcept(purchase.getPlace());
        expense.setAmount(purchase.getTotal());
        expense.setExpenseDate(purchase.getPurchaseDate());
        expense.setCategoryId(categoryId);
        return expenseService.create(restaurantId, expense).id();
    }
}
