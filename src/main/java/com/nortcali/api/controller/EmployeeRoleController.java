package com.nortcali.api.controller;

import com.nortcali.api.dto.response.EmployeeRoleResponse;
import com.nortcali.api.service.EmployeeRoleService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Catálogo global de roles, compartido por todos los restaurantes. Solo lectura a propósito:
 * los permisos dependen del nombre del rol, así que nadie (ni ADMIN) puede crearlos, modificarlos
 * o borrarlos. Un rol nuevo se agrega con una migración SQL.
 */
@RestController
@RequestMapping("/api/v1/employee-roles")
@Slf4j
public class EmployeeRoleController {

    private final EmployeeRoleService employeeRoleService;

    public EmployeeRoleController(EmployeeRoleService employeeRoleService) {
        this.employeeRoleService = employeeRoleService;
    }

    @GetMapping
    public ResponseEntity<List<EmployeeRoleResponse>> getAll() {
        return ResponseEntity.ok(employeeRoleService.getAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<EmployeeRoleResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(employeeRoleService.getById(id));
    }
}
