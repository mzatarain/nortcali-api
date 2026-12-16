package com.nortcali.api.service.impl;

import com.nortcali.api.dto.request.EmployeeRequest;
import com.nortcali.api.dto.request.EmployeeStatusRequest;
import com.nortcali.api.dto.request.EmployeeUpdateRequest;
import com.nortcali.api.dto.response.EmployeeResponse;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.DuplicateResourceException;
import com.nortcali.api.exception.ForbiddenException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.mapper.EmployeeMapper;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.SessionRepository;
import com.nortcali.api.service.EmployeeService;
import com.nortcali.api.service.PlanLimits;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional
@Slf4j
public class EmployeeServiceImpl implements EmployeeService {

    private final EmployeeRepository employeeRepo;
    private final RestaurantRepository restaurantRepo;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeMapper mapper;
    private final SessionRepository sessionRepo;

    /**
     * Auditoría 2026-12-15 (HIGH "MANAGER → dueño"): jerarquía explícita de roles. ADMIN y
     * TENANT_ADMIN comparten el nivel más alto: los dos son dueño del negocio (ADMIN es el rol
     * legacy de los negocios anteriores al SaaS y también controla la facturación).
     */
    private static final int OWNER_RANK = 3;
    private static final Map<String, Integer> ROLE_RANK = Map.of(
            "TENANT_ADMIN", OWNER_RANK, "ADMIN", OWNER_RANK, "MANAGER", 2,
            "CASHIER", 1, "WAITER", 1, "KITCHEN", 1, "DELIVERY", 1);

    public EmployeeServiceImpl(EmployeeRepository employeeRepo,
                               RestaurantRepository restaurantRepo,
                               PasswordEncoder passwordEncoder,
                               EmployeeMapper mapper,
                               SessionRepository sessionRepo) {
        this.sessionRepo = sessionRepo;
        this.employeeRepo = employeeRepo;
        this.restaurantRepo = restaurantRepo;
        this.passwordEncoder = passwordEncoder;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeResponse> getByRestaurant(Long restaurantId) {
        return employeeRepo.findByRestaurantsId(restaurantId)
                .stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeResponse getById(Long restaurantId, Long id) {
        Employee employee = findOrThrow(id);
        if (!employee.getRestaurantId().equals(restaurantId)) {
            throw new ResourceNotFoundException("Employee", id);
        }
        return mapper.toResponse(employee);
    }

    @Override
    public EmployeeResponse create(Long restaurantId, EmployeeRequest request) {
        var targetRestaurant = restaurantRepo.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        var tenant = targetRestaurant.getTenant();
        enforceEmployeeLimit(tenant);

        // Fase SaaS: username escopado por tenant (V29) — dos negocios distintos pueden tener
        // cada uno un empleado con el mismo username sin chocar.
        if (employeeRepo.findByTenantIdAndUsername(tenant.getId(), request.getUsername()).isPresent()) {
            throw new DuplicateResourceException("Ya existe un empleado con el username '" + request.getUsername() + "'");
        }
        // Fase 2 (plan SaaS): email es el identificador de login — employees.email tiene
        // constraint UNIQUE en BD (V20), este check da un 409 legible en vez del error crudo
        // de la BD.
        if (employeeRepo.findByEmail(request.getEmail()).isPresent()) {
            throw new DuplicateResourceException("Ya existe un empleado con el email '" + request.getEmail() + "'");
        }

        Employee employee = new Employee();
        employee.setFirstName(request.getFirstName());
        employee.setLastName(request.getLastName());
        employee.setUsername(request.getUsername());
        // BCrypt: nunca guardar password en texto plano
        employee.setPassword(passwordEncoder.encode(request.getPassword()));
        employee.setPhone(request.getPhone());
        employee.setEmail(request.getEmail());
        enforceAssignableRole(request.getRole());
        employee.setRole(request.getRole());
        employee.setStatus(request.getStatus() != null ? request.getStatus() : "ACTIVE");
        employee.setHireDate(request.getHireDate());

        // Asociar al restaurante (ManyToMany + columna legacy restaurant_id)
        var restaurant = restaurantRepo.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        Set<com.nortcali.api.entity.Restaurant> restaurants = new HashSet<>();
        restaurants.add(restaurant);
        employee.setRestaurant(restaurants);
        employee.setRestaurantId(restaurantId);
        employee.setTenantId(tenant.getId());

        log.info("Creando empleado '{}' para restaurante {}", request.getUsername(), restaurantId);
        return mapper.toResponse(employeeRepo.save(employee));
    }

    @Override
    public EmployeeResponse update(Long restaurantId, Long id, EmployeeUpdateRequest request) {
        Employee employee = findOrThrow(id);
        if (!employee.getRestaurantId().equals(restaurantId)) {
            throw new ResourceNotFoundException("Employee", id);
        }
        enforceCanModify(employee);
        enforceAssignableRole(request.getRole());
        boolean emailChanged = !employee.getEmail().equalsIgnoreCase(request.getEmail());
        boolean passwordChanged = request.getPassword() != null && !request.getPassword().isBlank();
        boolean statusChanged = !java.util.Objects.equals(employee.getStatus(), request.getStatus());
        if ((emailChanged || passwordChanged) && !canChangeCredentialsOf(employee)) {
            throw new ForbiddenException("No puedes cambiar el email ni la contraseña de un empleado de tu mismo rango");
        }
        employeeRepo.findByEmail(request.getEmail())
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new DuplicateResourceException("Ya existe un empleado con el email '" + request.getEmail() + "'");
                });
        employee.setFirstName(request.getFirstName());
        employee.setLastName(request.getLastName());
        employee.setPhone(request.getPhone());
        employee.setEmail(request.getEmail());
        employee.setRole(request.getRole());
        employee.setStatus(request.getStatus());
        employee.setHireDate(request.getHireDate());
        // Solo re-encodear si se envía nueva contraseña
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            employee.setPassword(passwordEncoder.encode(request.getPassword()));
        }
        Employee saved = employeeRepo.save(employee);
        // Cambió algo de lo que depende la sesión (credenciales o baja): cerrar sus sesiones abiertas
        if (emailChanged || passwordChanged || statusChanged) {
            revokeSessions(saved);
        }
        return mapper.toResponse(saved);
    }

    @Override
    public EmployeeResponse updateStatus(Long restaurantId, Long id, EmployeeStatusRequest request) {
        Employee employee = findOrThrow(id);
        if (!employee.getRestaurantId().equals(restaurantId)) {
            throw new ResourceNotFoundException("Employee", id);
        }
        enforceCanModify(employee);
        employee.setStatus(request.getStatus());
        log.info("Empleado {} cambió status a {}", id, request.getStatus());
        Employee saved = employeeRepo.save(employee);
        if (!"ACTIVE".equals(saved.getStatus())) {
            revokeSessions(saved);
        }
        return mapper.toResponse(saved);
    }

    /** Fase 11 (plan SaaS): límite de empleados por plan — cuenta por tenant, no por restaurante. */
    private void enforceEmployeeLimit(com.nortcali.api.entity.Tenant tenant) {
        PlanLimits limits = PlanLimits.forTenant(tenant);
        long current = employeeRepo.countDistinctActiveByRestaurantsTenantId(tenant.getId());
        if (current >= limits.getMaxEmployees()) {
            throw new BusinessRuleException("Tu plan " + limits.getDisplayName() + " permite hasta "
                    + limits.getMaxEmployees() + " empleados — actualiza de plan para agregar más.");
        }
    }

    /** Nadie puede asignar un rol por encima del suyo (un MANAGER no crea ni promueve dueños). */
    private void enforceAssignableRole(String requestedRole) {
        if (rankOf(requestedRole) > callerRank()) {
            throw new ForbiddenException("No puedes asignar el rol " + requestedRole);
        }
    }

    /** Nadie puede editar, desactivar ni degradar a un empleado de rango superior al suyo. */
    private void enforceCanModify(Employee target) {
        if (rankOf(target.getRole()) > callerRank()) {
            throw new ForbiddenException("No puedes modificar a un empleado de mayor rango");
        }
    }

    /**
     * Email y contraseña de otro empleado: el dueño puede cambiárselos a cualquiera; los demás
     * solo a empleados de rango inferior (un MANAGER restablece a un cajero, pero no toma la
     * cuenta de otro MANAGER). Los propios siempre.
     */
    private boolean canChangeCredentialsOf(Employee target) {
        String callerEmail = SecurityContextHolder.getContext().getAuthentication().getName();
        if (target.getEmail().equalsIgnoreCase(callerEmail)) {
            return true;
        }
        int caller = callerRank();
        return caller == OWNER_RANK || rankOf(target.getRole()) < caller;
    }

    private int callerRank() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(a -> a.getAuthority().replaceFirst("^ROLE_", ""))
                .mapToInt(EmployeeServiceImpl::rankOf)
                .max().orElse(0);
    }

    /** Un rol desconocido cuenta como el más bajo para quien lo tiene, nunca como superior. */
    private static int rankOf(String role) {
        return role == null ? 0 : ROLE_RANK.getOrDefault(role, 1);
    }

    /** Auditoría 2026-12-15 (HIGH "empleado dado de baja conserva el acceso"): cierra sus sesiones abiertas. */
    private void revokeSessions(Employee employee) {
        var sessions = sessionRepo.findByEmployeeIdAndIsActiveTrue(employee.getId());
        sessions.forEach(s -> s.setActive(false));
        sessionRepo.saveAll(sessions);
        if (!sessions.isEmpty()) {
            log.info("Cerradas {} sesiones del empleado {}", sessions.size(), employee.getId());
        }
    }

    private Employee findOrThrow(Long id) {
        return employeeRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", id));
    }
}
