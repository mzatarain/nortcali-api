package com.nortcali.api.service;

import com.nortcali.api.entity.Customer;
import com.nortcali.api.entity.DeliveryDriver;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.ExpenseCategory;
import com.nortcali.api.entity.IncomeCategory;
import com.nortcali.api.entity.MenuCategory;
import com.nortcali.api.entity.MenuItem;
import com.nortcali.api.entity.MenuItemVariant;
import com.nortcali.api.entity.Modifier;
import com.nortcali.api.entity.Supply;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.repository.CustomerRepository;
import com.nortcali.api.repository.DeliveryDriverRepository;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.ExpenseCategoryRepository;
import com.nortcali.api.repository.IncomeCategoryRepository;
import com.nortcali.api.repository.MenuCategoryRepository;
import com.nortcali.api.repository.MenuItemRepository;
import com.nortcali.api.repository.MenuItemVariantRepository;
import com.nortcali.api.repository.ModifierRepository;
import com.nortcali.api.repository.SupplyRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Auditoría de seguridad 2026-12-15 (HIGH "IDs de otros negocios en el cuerpo" y "employeeId
 * suplantable"): resuelve los IDs que llegan en el cuerpo de un request solo dentro del
 * restaurante de la ruta, y el empleado responsable a partir del token, nunca del cliente.
 * Si el registro existe pero es de otro restaurante responde 404, igual que si no existiera,
 * para no revelar que existe.
 */
@Component
public class TenantScopedLookup {

    private final EmployeeRepository employeeRepo;
    private final CustomerRepository customerRepo;
    private final DeliveryDriverRepository driverRepo;
    private final MenuItemRepository menuItemRepo;
    private final MenuItemVariantRepository variantRepo;
    private final MenuCategoryRepository menuCategoryRepo;
    private final ModifierRepository modifierRepo;
    private final SupplyRepository supplyRepo;
    private final ExpenseCategoryRepository expenseCategoryRepo;
    private final IncomeCategoryRepository incomeCategoryRepo;

    public TenantScopedLookup(EmployeeRepository employeeRepo,
                              CustomerRepository customerRepo,
                              DeliveryDriverRepository driverRepo,
                              MenuItemRepository menuItemRepo,
                              MenuItemVariantRepository variantRepo,
                              MenuCategoryRepository menuCategoryRepo,
                              ModifierRepository modifierRepo,
                              SupplyRepository supplyRepo,
                              ExpenseCategoryRepository expenseCategoryRepo,
                              IncomeCategoryRepository incomeCategoryRepo) {
        this.employeeRepo = employeeRepo;
        this.customerRepo = customerRepo;
        this.driverRepo = driverRepo;
        this.menuItemRepo = menuItemRepo;
        this.variantRepo = variantRepo;
        this.menuCategoryRepo = menuCategoryRepo;
        this.modifierRepo = modifierRepo;
        this.supplyRepo = supplyRepo;
        this.expenseCategoryRepo = expenseCategoryRepo;
        this.incomeCategoryRepo = incomeCategoryRepo;
    }

    /** Empleado autenticado (el principal es el email, ver EmployeeDetailsService). */
    public Employee authenticatedEmployee() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return employeeRepo.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Empleado autenticado no encontrado: " + email));
    }

    /** Empleado por id, solo si está asignado al restaurante (para llamadas internas con un id ya confiable). */
    public Employee employee(Long restaurantId, Long id) {
        return employeeRepo.findById(id)
                .filter(e -> e.getRestaurant().stream().anyMatch(r -> r.getId().equals(restaurantId)))
                .orElseThrow(() -> new ResourceNotFoundException("Employee", id));
    }

    public Customer customer(Long restaurantId, Long id) {
        return customerRepo.findById(id)
                .filter(c -> c.getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));
    }

    public DeliveryDriver driver(Long restaurantId, Long id) {
        return driverRepo.findById(id)
                .filter(d -> d.getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("DeliveryDriver", id));
    }

    public MenuItem menuItem(Long restaurantId, Long id) {
        return menuItemRepo.findById(id)
                .filter(m -> m.getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("MenuItem", id));
    }

    public MenuItemVariant variant(Long restaurantId, Long id) {
        return variantRepo.findById(id)
                .filter(v -> v.getMenuItem().getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("MenuItemVariant", id));
    }

    public MenuCategory menuCategory(Long restaurantId, Long id) {
        return menuCategoryRepo.findById(id)
                .filter(c -> c.getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("MenuCategory", id));
    }

    public Modifier modifier(Long restaurantId, Long id) {
        return modifierRepo.findById(id)
                .filter(m -> m.getGroup().getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("Modifier", id));
    }

    public Supply supply(Long restaurantId, Long id) {
        return supplyRepo.findById(id)
                .filter(s -> s.getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("Supply", id));
    }

    public ExpenseCategory expenseCategory(Long restaurantId, Long id) {
        return expenseCategoryRepo.findById(id)
                .filter(c -> c.getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("ExpenseCategory", id));
    }

    public IncomeCategory incomeCategory(Long restaurantId, Long id) {
        return incomeCategoryRepo.findById(id)
                .filter(c -> c.getRestaurant().getId().equals(restaurantId))
                .orElseThrow(() -> new ResourceNotFoundException("IncomeCategory", id));
    }
}
