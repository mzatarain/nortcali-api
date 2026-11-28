package com.nortcali.api.controller;

import com.nortcali.api.dto.request.SalesGoalsRequest;
import com.nortcali.api.dto.response.SalesGoalResponse;
import com.nortcali.api.service.SalesGoalService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Metas de venta diarias (Configuración → Metas de venta; las muestra la página de Órdenes). */
@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/sales-goals")
@Slf4j
public class SalesGoalController {

    private final SalesGoalService salesGoalService;

    public SalesGoalController(SalesGoalService salesGoalService) {
        this.salesGoalService = salesGoalService;
    }

    /** Lectura para cualquier empleado del restaurante: la página de Órdenes muestra la meta del día. */
    @GetMapping
    public ResponseEntity<List<SalesGoalResponse>> getAll(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(salesGoalService.getByRestaurant(restaurantId));
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'TENANT_ADMIN')")
    public ResponseEntity<List<SalesGoalResponse>> replace(@PathVariable Long restaurantId,
                                                           @Valid @RequestBody SalesGoalsRequest request) {
        return ResponseEntity.ok(salesGoalService.replace(restaurantId, request));
    }
}
