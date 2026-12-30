package com.nortcali.api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.EmployeeRole;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.entity.Session;
import com.nortcali.api.entity.Tenant;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.EmployeeRoleRepository;
import com.nortcali.api.repository.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Los roles no se crean, modifican ni borran, ni siquiera con rol ADMIN. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EmployeeRoleReadOnlyIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired EmployeeRoleRepository repo;

    @Autowired PasswordEncoder passwordEncoder;

    @MockitoBean EmployeeRepository employeeRepo;
    @MockitoBean SessionRepository sessionRepo;

    private static final String EMAIL = "admin@nortcali.com";
    private static final String PASSWORD = "Secure#2026";

    private Long roleId;
    private String bearer;

    @BeforeEach
    void setUp() throws Exception {
        Tenant tenant = new Tenant();
        tenant.setId(1L);
        Restaurant restaurant = new Restaurant();
        restaurant.setId(1L);
        restaurant.setTenant(tenant);

        Employee admin = new Employee();
        admin.setUsername("admin");
        admin.setEmail(EMAIL);
        admin.setPassword(passwordEncoder.encode(PASSWORD));
        admin.setFirstName("Ana");
        admin.setLastName("Gómez");
        admin.setRole("ADMIN");
        admin.setStatus("ACTIVE");
        admin.setLocked(false);
        admin.setHireDate(LocalDate.of(2024, 1, 15));
        admin.setRestaurant(Set.of(restaurant));

        Session session = new Session();
        session.setActive(true);
        session.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(24));
        session.setEmployee(admin);

        when(employeeRepo.findByEmail(EMAIL)).thenReturn(Optional.of(admin));
        when(employeeRepo.findByEmailWithRestaurants(EMAIL)).thenReturn(Optional.of(admin));
        when(sessionRepo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(sessionRepo.findByTokenAndIsActiveTrue(any())).thenReturn(Optional.of(session));

        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        bearer = "Bearer " + new ObjectMapper().readTree(body).get("token").asText();

        EmployeeRole role = new EmployeeRole();
        role.setName("ROL_PRUEBA");
        roleId = repo.saveAndFlush(role).getId();
    }

    @Test
    void admin_puedeConsultar() throws Exception {
        mockMvc.perform(get("/api/v1/employee-roles/" + roleId).header("Authorization", bearer))
                .andExpect(status().isOk());
    }

    @Test
    void admin_noPuedeCrear() throws Exception {
        mockMvc.perform(post("/api/v1/employee-roles").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"SUPERVISOR\"}"))
                .andExpect(status().isMethodNotAllowed());

        assertThat(repo.findByNameIgnoreCase("SUPERVISOR")).isEmpty();
    }

    @Test
    void admin_noPuedeModificar() throws Exception {
        mockMvc.perform(put("/api/v1/employee-roles/" + roleId).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"OTRO\"}"))
                .andExpect(status().isMethodNotAllowed());

        assertThat(repo.findById(roleId).orElseThrow().getName()).isEqualTo("ROL_PRUEBA");
    }

    @Test
    void admin_noPuedeBorrar() throws Exception {
        mockMvc.perform(delete("/api/v1/employee-roles/" + roleId).header("Authorization", bearer))
                .andExpect(status().isMethodNotAllowed());

        assertThat(repo.findById(roleId).orElseThrow().isActive()).isTrue();
    }
}
