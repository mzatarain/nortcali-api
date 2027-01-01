package com.nortcali.api.controller;

import com.nortcali.api.dto.request.CustomerRequest;
import com.nortcali.api.dto.response.CustomerPurchaseStatsResponse;
import com.nortcali.api.dto.response.CustomerResponse;
import com.nortcali.api.service.CustomerService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/customers")
@Slf4j
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    public ResponseEntity<List<CustomerResponse>> getAll(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(customerService.getByRestaurant(restaurantId));
    }

    // CASHIER incluido: es quien identifica a los clientes sin compras recientes y les escribe por WhatsApp
    @GetMapping("/purchase-stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'TENANT_ADMIN', 'CASHIER')")
    public ResponseEntity<List<CustomerPurchaseStatsResponse>> getPurchaseStats(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(customerService.getPurchaseStats(restaurantId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CustomerResponse> getById(@PathVariable Long restaurantId,
                                                    @PathVariable Long id) {
        return ResponseEntity.ok(customerService.getById(restaurantId, id));
    }

    @PostMapping
    public ResponseEntity<CustomerResponse> create(@PathVariable Long restaurantId,
                                                   @Valid @RequestBody CustomerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(customerService.create(restaurantId, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CustomerResponse> update(@PathVariable Long restaurantId,
                                                   @PathVariable Long id,
                                                   @Valid @RequestBody CustomerRequest request) {
        return ResponseEntity.ok(customerService.update(restaurantId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivate(@PathVariable Long restaurantId,
                                           @PathVariable Long id) {
        customerService.deactivate(restaurantId, id);
        return ResponseEntity.noContent().build();
    }
}
