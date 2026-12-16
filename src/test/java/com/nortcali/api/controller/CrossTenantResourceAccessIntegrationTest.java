package com.nortcali.api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nortcali.api.dto.request.LoginRequest;
import com.nortcali.api.entity.Customer;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.Expense;
import com.nortcali.api.entity.ExpenseCategory;
import com.nortcali.api.entity.Modifier;
import com.nortcali.api.entity.ModifierGroup;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.entity.Session;
import com.nortcali.api.entity.Tenant;
import com.nortcali.api.repository.CustomerRepository;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.ExpenseRepository;
import com.nortcali.api.repository.ExpenseCategoryRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.ModifierGroupRepository;
import com.nortcali.api.repository.ModifierRepository;
import com.nortcali.api.repository.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Auditoría de seguridad 2026-12-15 (CRITICAL): el interceptor valida el {restaurantId} de la
 * ruta, pero los services buscaban el recurso solo por su id — un empleado del restaurante 1
 * podía leer/editar/borrar registros del restaurante 2 (otro tenant) con
 * /restaurants/1/customers/{idAjeno}. Ahora cada service exige que el recurso pertenezca al
 * restaurante de la ruta y responde 404 (no revela que el registro existe).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CrossTenantResourceAccessIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean EmployeeRepository employeeRepo;
    @MockitoBean SessionRepository sessionRepo;
    @MockitoBean CustomerRepository customerRepo;
    @MockitoBean ExpenseRepository expenseRepo;
    @MockitoBean ModifierGroupRepository groupRepo;
    @MockitoBean ModifierRepository modifierRepo;
    @MockitoBean RestaurantRepository restaurantRepo;
    @MockitoBean ExpenseCategoryRepository expenseCategoryRepo;

    private Employee employee;
    private Session activeSession;

    private static final String EMAIL = "duena@negocio1.com";
    private static final String PASSWORD = "Secure#2026";

    private static final Long OWN_RESTAURANT_ID = 1L;
    private static final Long OWN_CUSTOMER_ID = 10L;
    private static final Long FOREIGN_CUSTOMER_ID = 999L;
    private static final Long FOREIGN_EXPENSE_ID = 888L;
    private static final Long OWN_GROUP_ID = 7L;
    private static final Long OTHER_OWN_GROUP_ID = 8L;
    private static final Long FOREIGN_GROUP_ID = 77L;
    private static final Long OWN_MODIFIER_ID = 70L;
    private static final Long FOREIGN_MODIFIER_ID = 770L;
    private static final Long LOGGED_IN_EMPLOYEE_ID = 5L;
    private static final Long OWN_EXPENSE_CATEGORY_ID = 50L;
    private static final Long FOREIGN_EXPENSE_CATEGORY_ID = 550L;

    private static final String BASE = "/api/v1/restaurants/" + OWN_RESTAURANT_ID;

    @BeforeEach
    void setUp() {
        Tenant ownTenant = new Tenant();
        ownTenant.setId(1L);
        Restaurant ownRestaurant = new Restaurant();
        ownRestaurant.setId(OWN_RESTAURANT_ID);
        ownRestaurant.setTenant(ownTenant);

        Tenant foreignTenant = new Tenant();
        foreignTenant.setId(2L);
        Restaurant foreignRestaurant = new Restaurant();
        foreignRestaurant.setId(2L);
        foreignRestaurant.setTenant(foreignTenant);

        // TENANT_ADMIN: el rol más alto de un negocio — pasa todos los @PreAuthorize, así la
        // única barrera que se prueba es la pertenencia del recurso al restaurante.
        employee = new Employee();
        org.springframework.test.util.ReflectionTestUtils.setField(employee, "id", LOGGED_IN_EMPLOYEE_ID);
        employee.setUsername("duena1");
        employee.setEmail(EMAIL);
        employee.setPassword(passwordEncoder.encode(PASSWORD));
        employee.setFirstName("Ana");
        employee.setLastName("Gómez");
        employee.setRole("TENANT_ADMIN");
        employee.setStatus("ACTIVE");
        employee.setLocked(false);
        employee.setHireDate(LocalDate.of(2024, 1, 15));
        employee.setRestaurant(Set.of(ownRestaurant));

        when(employeeRepo.findByEmail(EMAIL)).thenReturn(Optional.of(employee));
        when(employeeRepo.findByEmailWithRestaurants(EMAIL)).thenReturn(Optional.of(employee));
        when(employeeRepo.findByRestaurantsId(anyLong())).thenReturn(java.util.List.of());
        when(sessionRepo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        activeSession = new Session();
        activeSession.setActive(true);
        activeSession.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(24));
        activeSession.setEmployee(employee);
        when(sessionRepo.findByTokenAndIsActiveTrue(any())).thenReturn(Optional.of(activeSession));

        when(customerRepo.findById(OWN_CUSTOMER_ID)).thenReturn(Optional.of(customer(OWN_CUSTOMER_ID, ownRestaurant)));
        when(customerRepo.findById(FOREIGN_CUSTOMER_ID)).thenReturn(Optional.of(customer(FOREIGN_CUSTOMER_ID, foreignRestaurant)));

        Expense foreignExpense = new Expense();
        foreignExpense.setRestaurant(foreignRestaurant);
        when(expenseRepo.findById(FOREIGN_EXPENSE_ID)).thenReturn(Optional.of(foreignExpense));

        ModifierGroup ownGroup = group(OWN_GROUP_ID, ownRestaurant);
        when(groupRepo.findById(OWN_GROUP_ID)).thenReturn(Optional.of(ownGroup));
        when(groupRepo.findById(OTHER_OWN_GROUP_ID)).thenReturn(Optional.of(group(OTHER_OWN_GROUP_ID, ownRestaurant)));
        ModifierGroup foreignGroup = group(FOREIGN_GROUP_ID, foreignRestaurant);
        when(groupRepo.findById(FOREIGN_GROUP_ID)).thenReturn(Optional.of(foreignGroup));
        when(modifierRepo.findById(OWN_MODIFIER_ID)).thenReturn(Optional.of(modifier(OWN_MODIFIER_ID, ownGroup)));
        when(modifierRepo.findById(FOREIGN_MODIFIER_ID)).thenReturn(Optional.of(modifier(FOREIGN_MODIFIER_ID, foreignGroup)));

        when(restaurantRepo.findById(OWN_RESTAURANT_ID)).thenReturn(Optional.of(ownRestaurant));
        when(restaurantRepo.getReferenceById(OWN_RESTAURANT_ID)).thenReturn(ownRestaurant);
        when(expenseCategoryRepo.findById(OWN_EXPENSE_CATEGORY_ID))
                .thenReturn(Optional.of(expenseCategory(OWN_EXPENSE_CATEGORY_ID, ownRestaurant)));
        when(expenseCategoryRepo.findById(FOREIGN_EXPENSE_CATEGORY_ID))
                .thenReturn(Optional.of(expenseCategory(FOREIGN_EXPENSE_CATEGORY_ID, foreignRestaurant)));
        when(expenseRepo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // ── HIGH (auditoría 2026-12-15): IDs ajenos en el cuerpo y employeeId suplantable ──

    @Test
    void gastoConCategoriaDeOtroNegocio_devuelve404YNoSeGuarda() throws Exception {
        String token = login();

        mockMvc.perform(post(BASE + "/expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseJson(FOREIGN_EXPENSE_CATEGORY_ID, 12345L)))
                .andExpect(status().isNotFound());

        verify(expenseRepo, never()).save(any());
    }

    @Test
    void gasto_seRegistraANombreDelEmpleadoDelToken_noDelEmployeeIdDelCuerpo() throws Exception {
        String token = login();

        mockMvc.perform(post(BASE + "/expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseJson(OWN_EXPENSE_CATEGORY_ID, 12345L)))
                .andExpect(status().isCreated());

        ArgumentCaptor<Expense> captor = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepo).save(captor.capture());
        assertThat(captor.getValue().getEmployee().getId()).isEqualTo(LOGGED_IN_EMPLOYEE_ID);
        verify(employeeRepo, never()).findById(12345L);
    }

    // ── HIGH (auditoría 2026-12-15): empleado dado de baja conserva el acceso ──

    @Test
    void empleadoDesactivado_pierdeLaSesionYNoPuedeRenovarla() throws Exception {
        String token = login();
        employee.setStatus("INACTIVE");

        mockMvc.perform(get(BASE + "/customers/" + OWN_CUSTOMER_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        assertThat(activeSession.isActive()).isFalse();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void empleadoBloqueado_pierdeLaSesion() throws Exception {
        String token = login();
        employee.setLocked(true);

        mockMvc.perform(get(BASE + "/customers/" + OWN_CUSTOMER_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    private static String expenseJson(Long categoryId, Long employeeId) {
        return "{\"concept\":\"Gas\",\"amount\":100.00,\"expenseDate\":\"2026-12-01\","
                + "\"categoryId\":" + categoryId + ",\"employeeId\":" + employeeId + "}";
    }

    private static ExpenseCategory expenseCategory(Long id, Restaurant restaurant) {
        ExpenseCategory c = new ExpenseCategory();
        c.setId(id);
        c.setName("Categoría " + id);
        c.setRestaurant(restaurant);
        return c;
    }

    @Test
    void clienteDeOtroNegocio_getDevuelve404SinDatos() throws Exception {
        String token = login();

        mockMvc.perform(get(BASE + "/customers/" + FOREIGN_CUSTOMER_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.firstName").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist());
    }

    @Test
    void clienteDeOtroNegocio_noSePuedeEditarNiDesactivar() throws Exception {
        String token = login();

        mockMvc.perform(put(BASE + "/customers/" + FOREIGN_CUSTOMER_ID)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Hackeado\",\"phone\":\"6860000000\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(BASE + "/customers/" + FOREIGN_CUSTOMER_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        verify(customerRepo, never()).save(any());
    }

    @Test
    void clientePropio_sigueFuncionando() throws Exception {
        String token = login();

        mockMvc.perform(get(BASE + "/customers/" + OWN_CUSTOMER_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Cliente " + OWN_CUSTOMER_ID));
    }

    @Test
    void gastoDeOtroNegocio_devuelve404() throws Exception {
        String token = login();

        mockMvc.perform(get(BASE + "/expenses/" + FOREIGN_EXPENSE_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(BASE + "/expenses/" + FOREIGN_EXPENSE_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        verify(expenseRepo, never()).save(any());
    }

    @Test
    void grupoDeModificadoresDeOtroNegocio_devuelve404() throws Exception {
        String token = login();

        mockMvc.perform(get(BASE + "/modifier-groups/" + FOREIGN_GROUP_ID + "/modifiers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(BASE + "/modifier-groups/" + FOREIGN_GROUP_ID + "/modifiers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Extra queso\"}"))
                .andExpect(status().isNotFound());

        verify(modifierRepo, never()).save(any());
    }

    @Test
    void modificadorDeOtroNegocio_bajoGrupoPropio_devuelve404() throws Exception {
        String token = login();

        // Grupo propio en la ruta, pero el modificador es de otro negocio
        mockMvc.perform(put(BASE + "/modifier-groups/" + OWN_GROUP_ID + "/modifiers/" + FOREIGN_MODIFIER_ID)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hackeado\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(BASE + "/modifier-groups/" + OWN_GROUP_ID + "/modifiers/" + FOREIGN_MODIFIER_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        verify(modifierRepo, never()).save(any());
    }

    @Test
    void modificadorPropio_bajoOtroGrupo_devuelve404() throws Exception {
        String token = login();

        // Mismo restaurante, pero la ruta no corresponde al grupo real del modificador
        mockMvc.perform(delete(BASE + "/modifier-groups/" + OTHER_OWN_GROUP_ID + "/modifiers/" + OWN_MODIFIER_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        verify(modifierRepo, never()).save(any());
    }

    private static Customer customer(Long id, Restaurant restaurant) {
        Customer c = new Customer();
        c.setId(id);
        c.setFirstName("Cliente " + id);
        c.setPhone("686000" + String.format("%04d", id));
        c.setActive(true);
        c.setRestaurant(restaurant);
        return c;
    }

    private static ModifierGroup group(Long id, Restaurant restaurant) {
        ModifierGroup g = new ModifierGroup();
        g.setId(id);
        g.setName("Grupo " + id);
        g.setRestaurant(restaurant);
        return g;
    }

    private static Modifier modifier(Long id, ModifierGroup group) {
        Modifier m = new Modifier();
        m.setId(id);
        m.setName("Modificador " + id);
        m.setGroup(group);
        return m;
    }

    private String login() throws Exception {
        LoginRequest body = new LoginRequest();
        body.setEmail(EMAIL);
        body.setPassword(PASSWORD);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
