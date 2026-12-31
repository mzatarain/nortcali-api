package com.nortcali.api.controller;

import com.nortcali.api.dto.request.InventoryMovementRequest;
import com.nortcali.api.dto.request.SupplyPurchaseRequest;
import com.nortcali.api.dto.request.SupplyRequest;
import com.nortcali.api.dto.response.InventoryMovementResponse;
import com.nortcali.api.dto.response.SupplyPurchaseResponse;
import com.nortcali.api.dto.response.SupplyResponse;
import com.nortcali.api.service.InventoryMovementService;
import com.nortcali.api.service.SupplyPurchaseService;
import com.nortcali.api.service.SupplyService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Slf4j
public class InventoryController {

    private final SupplyService supplyService;
    private final InventoryMovementService movementService;
    private final SupplyPurchaseService purchaseService;

    public InventoryController(SupplyService supplyService,
                               InventoryMovementService movementService,
                               SupplyPurchaseService purchaseService) {
        this.supplyService = supplyService;
        this.movementService = movementService;
        this.purchaseService = purchaseService;
    }

    /* =====================
     * SUPPLIES
     * ===================== */

    @GetMapping("/restaurants/{restaurantId}/supplies")
    public ResponseEntity<List<SupplyResponse>> getSupplies(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(supplyService.getByRestaurant(restaurantId));
    }

    @GetMapping("/restaurants/{restaurantId}/supplies/low-stock")
    public ResponseEntity<List<SupplyResponse>> getLowStock(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(supplyService.getLowStock(restaurantId));
    }

    @GetMapping("/restaurants/{restaurantId}/supplies/{id}")
    public ResponseEntity<SupplyResponse> getSupplyById(@PathVariable Long restaurantId,
                                                        @PathVariable Long id) {
        return ResponseEntity.ok(supplyService.getById(restaurantId, id));
    }

    @PostMapping("/restaurants/{restaurantId}/supplies")
    public ResponseEntity<SupplyResponse> createSupply(@PathVariable Long restaurantId,
                                                       @Valid @RequestBody SupplyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(supplyService.create(restaurantId, request));
    }

    @PutMapping("/restaurants/{restaurantId}/supplies/{id}")
    public ResponseEntity<SupplyResponse> updateSupply(@PathVariable Long restaurantId,
                                                       @PathVariable Long id,
                                                       @Valid @RequestBody SupplyRequest request) {
        return ResponseEntity.ok(supplyService.update(restaurantId, id, request));
    }

    @DeleteMapping("/restaurants/{restaurantId}/supplies/{id}")
    public ResponseEntity<Void> deactivateSupply(@PathVariable Long restaurantId,
                                                 @PathVariable Long id) {
        supplyService.deactivate(restaurantId, id);
        return ResponseEntity.noContent().build();
    }

    /* =====================
     * MOVEMENTS
     * ===================== */

    @GetMapping("/restaurants/{restaurantId}/supplies/{supplyId}/movements")
    public ResponseEntity<List<InventoryMovementResponse>> getMovements(@PathVariable Long restaurantId,
                                                                        @PathVariable Long supplyId) {
        return ResponseEntity.ok(movementService.getBySupply(restaurantId, supplyId));
    }

    @PostMapping("/restaurants/{restaurantId}/supplies/{supplyId}/movements")
    public ResponseEntity<InventoryMovementResponse> registerMovement(@PathVariable Long restaurantId,
                                                                       @PathVariable Long supplyId,
                                                                       @Valid @RequestBody InventoryMovementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(movementService.register(restaurantId, supplyId, request));
    }

    /* =====================
     * PURCHASES
     * ===================== */

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'TENANT_ADMIN')")
    @PostMapping("/restaurants/{restaurantId}/supply-purchases")
    public ResponseEntity<SupplyPurchaseResponse> registerPurchase(@PathVariable Long restaurantId,
                                                                   @Valid @RequestBody SupplyPurchaseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(purchaseService.register(restaurantId, request));
    }
}
