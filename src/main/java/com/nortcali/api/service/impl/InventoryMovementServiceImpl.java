package com.nortcali.api.service.impl;

import com.nortcali.api.service.TenantScopedLookup;
import com.nortcali.api.dto.request.InventoryMovementRequest;
import com.nortcali.api.dto.response.InventoryMovementResponse;
import com.nortcali.api.entity.InventoryMovement;
import com.nortcali.api.entity.Supply;
import com.nortcali.api.entity.enums.MovementType;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.mapper.InventoryMovementMapper;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.InventoryMovementRepository;
import com.nortcali.api.repository.SupplyRepository;
import com.nortcali.api.service.InventoryMovementService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional
@Slf4j
public class InventoryMovementServiceImpl implements InventoryMovementService {

    private final TenantScopedLookup lookup;

    private final InventoryMovementRepository movementRepo;
    private final SupplyRepository supplyRepo;
    private final EmployeeRepository employeeRepo;
    private final InventoryMovementMapper mapper;

    public InventoryMovementServiceImpl(InventoryMovementRepository movementRepo,
                                        SupplyRepository supplyRepo,
                                        EmployeeRepository employeeRepo,
                                        InventoryMovementMapper mapper,
                                        TenantScopedLookup lookup) {
        this.lookup = lookup;
        this.movementRepo = movementRepo;
        this.supplyRepo = supplyRepo;
        this.employeeRepo = employeeRepo;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryMovementResponse> getBySupply(Long restaurantId, Long supplyId) {
        Supply supply = supplyRepo.findById(supplyId)
                .orElseThrow(() -> new ResourceNotFoundException("Supply", supplyId));
        if (!supply.getRestaurant().getId().equals(restaurantId)) {
            throw new ResourceNotFoundException("Supply", supplyId);
        }
        return movementRepo.findBySupplyIdOrderByCreatedAtDesc(supplyId)
                .stream().map(mapper::toResponse).toList();
    }

    /** Movimiento desde el panel: el responsable sale del token, nunca del cuerpo (auditoría 2026-12-15). */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public InventoryMovementResponse register(Long restaurantId, Long supplyId, InventoryMovementRequest request) {
        return doRegister(restaurantId, supplyId, request, lookup.authenticatedEmployee());
    }

    /** Movimiento interno (descuento por orden): se atribuye al empleado de la orden, validado contra el restaurante. */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public InventoryMovementResponse registerAs(Long restaurantId, Long supplyId, InventoryMovementRequest request,
                                                Long employeeId) {
        return doRegister(restaurantId, supplyId, request, lookup.employee(restaurantId, employeeId));
    }

    private InventoryMovementResponse doRegister(Long restaurantId, Long supplyId, InventoryMovementRequest request,
                                                 com.nortcali.api.entity.Employee employee) {
        Supply supply = supplyRepo.findById(supplyId)
                .orElseThrow(() -> new ResourceNotFoundException("Supply", supplyId));

        if (!supply.getRestaurant().getId().equals(restaurantId)) {
            throw new ResourceNotFoundException("Supply", supplyId);
        }

        if (!supply.isActive()) {
            throw new BusinessRuleException("El insumo está inactivo y no puede recibir movimientos");
        }

        MovementType type;
        try {
            type = MovementType.valueOf(request.getMovementType().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Tipo de movimiento inválido: " + request.getMovementType()
                    + ". Valores permitidos: entrada, salida, merma, ajuste");
        }

        BigDecimal qty = request.getQuantity();
        BigDecimal newStock = switch (type) {
            case ENTRADA -> supply.getCurrentStock().add(qty);
            case SALIDA, MERMA -> {
                BigDecimal result = supply.getCurrentStock().subtract(qty);
                if (result.compareTo(BigDecimal.ZERO) < 0) {
                    throw new BusinessRuleException(
                            "Stock insuficiente para el movimiento. Stock actual: " + supply.getCurrentStock());
                }
                yield result;
            }
            case AJUSTE -> qty;
        };

        supply.setCurrentStock(newStock);
        supplyRepo.save(supply);

        // Advertencia si cae por debajo del mínimo
        if (newStock.compareTo(supply.getMinimumStock()) < 0) {
            log.warn("ALERTA: insumo '{}' (id={}) está por debajo del stock mínimo. Stock: {}, Mínimo: {}",
                    supply.getName(), supply.getId(), newStock, supply.getMinimumStock());
        }

        InventoryMovement movement = new InventoryMovement();
        movement.setSupply(supply);
        movement.setEmployee(employee);
        movement.setMovementType(type);
        movement.setQuantity(qty);

        log.info("Movimiento {} de {} unidades en insumo {}", type, qty, supplyId);
        return mapper.toResponse(movementRepo.save(movement));
    }
}
