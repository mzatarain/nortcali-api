package com.nortcali.api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nortcali.api.config.LoginAttemptTracker;
import com.nortcali.api.dto.request.LoginRequest;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.Session;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.SessionRepository;
import com.nortcali.api.service.EmailService;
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
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Test de integración para el flujo de autenticación:
 *   POST /api/v1/auth/login → JWT → GET /api/v1/auth/me
 *
 * Usa H2 en memoria (perfil "test") para arrancar el contexto sin MySQL.
 * Solo los repositorios de Auth son mockeados; el resto del stack es real:
 * SecurityConfig, JwtAuthFilter, JwtUtil, BCryptPasswordEncoder.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired PasswordEncoder passwordEncoder;

    // Instanciado directamente: Jackson no siempre está auto-configurado como bean en este perfil
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean EmployeeRepository employeeRepo;
    @MockitoBean SessionRepository sessionRepo;
    @MockitoBean EmailService emailService;
    @Autowired LoginAttemptTracker loginAttemptTracker;

    // USERNAME: campo interno del empleado, ya no usado para login (Fase 2) — se conserva
    // para poblar Employee.username. EMAIL es el identificador de login.
    private static final String USERNAME = "admin";
    private static final String EMAIL = "admin@nortcali.com";
    private static final String PASSWORD = "Secure#2026";
    private static final String DISABLED_EMAIL = "baja@nortcali.com";

    @BeforeEach
    void setUp() {
        // El contexto de Spring (y el tracker en memoria) se comparte entre tests
        loginAttemptTracker.reset(EMAIL);
        loginAttemptTracker.reset(DISABLED_EMAIL);
        loginAttemptTracker.reset("noexiste@nortcali.com");

        Employee disabled = new Employee();
        disabled.setUsername("baja");
        disabled.setEmail(DISABLED_EMAIL);
        disabled.setPassword(passwordEncoder.encode(PASSWORD));
        disabled.setFirstName("Ana");
        disabled.setLastName("Baja");
        disabled.setRole("CASHIER");
        disabled.setStatus("INACTIVE");
        disabled.setLocked(false);
        disabled.setHireDate(LocalDate.of(2024, 1, 15));
        when(employeeRepo.findByEmail(DISABLED_EMAIL)).thenReturn(Optional.of(disabled));

        Employee employee = new Employee();
        employee.setUsername(USERNAME);
        employee.setEmail(EMAIL);
        employee.setPassword(passwordEncoder.encode(PASSWORD));
        employee.setFirstName("Carlos");
        employee.setLastName("Reyes");
        employee.setRole("ADMIN");
        employee.setStatus("ACTIVE");
        employee.setLocked(false);
        employee.setHireDate(LocalDate.of(2024, 1, 15));

        when(employeeRepo.findByEmail(EMAIL)).thenReturn(Optional.of(employee));
        when(sessionRepo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // El filtro ahora valida la sesión en DB para cada request autenticado
        Session activeSession = new Session();
        activeSession.setActive(true);
        activeSession.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(24));
        activeSession.setEmployee(employee);
        when(sessionRepo.findByTokenAndIsActiveTrue(any())).thenReturn(Optional.of(activeSession));
    }

    // ── Login con credenciales correctas ──────────────────────────────────────

    @Test
    void login_credencialesCorrectas_devuelve200ConToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.username").value(USERNAME))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    // ── Flujo completo: login → JWT → /me ─────────────────────────────────────

    @Test
    void flujoCompleto_login_luego_me_devuelveEmpleadoAutenticado() throws Exception {
        // Paso 1: obtener el JWT
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();

        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("token").asText();
        assertThat(token).isNotBlank();

        // Paso 2: usar el JWT para llamar a /me
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(USERNAME))
                .andExpect(jsonPath("$.firstName").value("Carlos"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    // ── /me sin token → 401 ───────────────────────────────────────────────────

    @Test
    void me_sinToken_devuelve401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    // ── /me con token inválido → 401 ──────────────────────────────────────────

    @Test
    void me_tokenInvalido_devuelve401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer este.token.esinvalido"))
                .andExpect(status().isUnauthorized());
    }

    // ── Login con contraseña incorrecta → 401 ─────────────────────────────────

    @Test
    void login_contraseñaIncorrecta_devuelve401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, "wrongpassword"))))
                .andExpect(status().isUnauthorized());
    }

    // ── Login con email inexistente → 401 ──────────────────────────────────────

    @Test
    void login_usuarioNoExiste_devuelve401() throws Exception {
        when(employeeRepo.findByEmail("noexiste@nortcali.com")).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody("noexiste@nortcali.com", PASSWORD))))
                .andExpect(status().isUnauthorized());
    }

    // ── Login con cuerpo vacío → 400 ──────────────────────────────────────────

    @Test
    void login_camposVacíos_devuelve400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody("", ""))))
                .andExpect(status().isBadRequest());
    }

    // ── Logout invalida la sesión ──────────────────────────────────────────────

    @Test
    void logout_conToken_devuelve204() throws Exception {
        // Primero hacer login para obtener un token válido
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();

        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("token").asText();

        // Configurar mock para el logout (busca sesión activa)
        when(sessionRepo.findByTokenAndIsActiveTrue(token)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    // ── Renovación de token ────────────────────────────────────────────────────

    @Test
    void refresh_conTokenValido_devuelveNuevoToken() throws Exception {
        // Obtener token inicial
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();

        String oldToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("token").asText();

        // Llamar al endpoint de renovación
        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.username").value(USERNAME))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn();

        String newToken = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
                .get("token").asText();
        assertThat(newToken).isNotBlank();
    }

    @Test
    void refresh_nuevoTokenPermiteAccederAMe() throws Exception {
        // Login → refresh → usar el nuevo token en /me
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();

        String oldToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("token").asText();

        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isOk())
                .andReturn();

        String newToken = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
                .get("token").asText();

        // El nuevo token debe dar acceso a /me
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(USERNAME));
    }

    @Test
    void refresh_sinToken_devuelve401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized());
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    // ── Auditoría 2026-12-15: sin enumeración y con bloqueo por cuenta ────────

    @Test
    void login_cuentaDesactivada_respondeIgualQueContraseñaIncorrecta() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(DISABLED_EMAIL, "cualquiera#2026"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Credenciales inválidas"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, "wrongpassword"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Credenciales inválidas"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody("noexiste@nortcali.com", PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Credenciales inválidas"));
    }

    @Test
    void login_diezFallos_bloqueaLaCuentaAunConContraseñaCorrectaYAvisaPorCorreo() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(loginBody(EMAIL, "wrongpassword"))))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, PASSWORD))))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Demasiados intentos")));

        org.mockito.Mockito.verify(emailService, org.mockito.Mockito.times(1))
                .sendAccountLocked(org.mockito.ArgumentMatchers.eq(EMAIL), org.mockito.ArgumentMatchers.eq("Carlos"),
                        org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void login_emailInexistenteBloqueado_respondeIgualSinMandarCorreo() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(toJson(loginBody("noexiste@nortcali.com", PASSWORD))))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody("noexiste@nortcali.com", PASSWORD))))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Demasiados intentos")));

        org.mockito.Mockito.verifyNoInteractions(emailService);
    }

    @Test
    void login_exitoso_reiniciaElContador() throws Exception {
        for (int i = 0; i < 9; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(toJson(loginBody(EMAIL, "wrongpassword"))));
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, PASSWORD))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, "wrongpassword"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(loginBody(EMAIL, PASSWORD))))
                .andExpect(status().isOk());
    }

    private LoginRequest loginBody(String email, String password) {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        return req;
    }

    private String toJson(Object obj) throws Exception {
        return objectMapper.writeValueAsString(obj);
    }
}
