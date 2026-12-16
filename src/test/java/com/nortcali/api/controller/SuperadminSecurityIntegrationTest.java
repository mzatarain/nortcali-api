package com.nortcali.api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nortcali.api.config.LoginRateLimiter;
import com.nortcali.api.entity.Superadmin;
import com.nortcali.api.repository.SuperadminRepository;
import com.nortcali.api.repository.SuperadminSessionRepository;
import com.nortcali.api.security.JwtUtil;
import com.nortcali.api.security.TotpUtil;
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
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Auditoría de seguridad 2026-12-15 (MEDIUM "cuenta de superadmin con controles débiles"):
 * segundo factor TOTP, bloqueo por cuenta y sesiones revocables, de punta a punta contra H2.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SuperadminSecurityIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired SuperadminRepository superadminRepo;
    @Autowired SuperadminSessionRepository superadminSessionRepo;
    @Autowired JwtUtil jwtUtil;

    // El límite por IP (5/min) se probaría aparte; aquí todas las llamadas salen de 127.0.0.1
    @MockitoBean LoginRateLimiter loginRateLimiter;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final String EMAIL = "ops@nortcali.com";
    private static final String PASSWORD = "Ops#Secure2026";

    @BeforeEach
    void setUp() {
        when(loginRateLimiter.tryConsume(any())).thenReturn(true);
        superadminSessionRepo.deleteAll();
        superadminRepo.deleteAll();
        Superadmin superadmin = new Superadmin();
        superadmin.setEmail(EMAIL);
        superadmin.setPassword(passwordEncoder.encode(PASSWORD));
        superadmin.setName("Operaciones");
        superadminRepo.save(superadmin);
    }

    @Test
    void primerLogin_pideActivarElSegundoFactor_yNoEntregaToken() throws Exception {
        login(PASSWORD, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.totpEnrollmentRequired").value(true))
                .andExpect(jsonPath("$.totpSecret").isNotEmpty())
                .andExpect(jsonPath("$.otpauthUri").value(org.hamcrest.Matchers.startsWith("otpauth://totp/")));

        // La clave es estable entre intentos hasta confirmarla
        String first = secretFrom(login(PASSWORD, null));
        String second = secretFrom(login(PASSWORD, null));
        assertThat(first).isEqualTo(second);
    }

    @Test
    void flujoCompleto_activar_usar_yCerrarSesion() throws Exception {
        String secret = secretFrom(login(PASSWORD, null));
        long now = System.currentTimeMillis() / 1000;

        String token = tokenFrom(enroll(PASSWORD, TotpUtil.codeFor(secret, now)).andExpect(status().isOk()));
        mockMvc.perform(get("/api/v1/superadmin/tenants").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Ya activado: sin código no entra; el código ya usado tampoco (anti-reuso)
        login(PASSWORD, null).andExpect(status().isUnauthorized());
        login(PASSWORD, TotpUtil.codeFor(secret, now)).andExpect(status().isUnauthorized());
        // El código del siguiente paso sí
        String second = tokenFrom(login(PASSWORD, TotpUtil.codeFor(secret, now + 30)).andExpect(status().isOk()));
        assertThat(second).isNotBlank();

        // Logout real: el token deja de valer aunque el JWT no haya expirado
        mockMvc.perform(post("/api/v1/superadmin/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/superadmin/tenants").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenFirmadoPeroSinSesion_esRechazado() throws Exception {
        String forged = jwtUtil.generateSuperadminToken(EMAIL);

        mockMvc.perform(get("/api/v1/superadmin/tenants").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cincoContrasenasIncorrectas_bloqueanLaCuenta_aunqueLaSiguienteSeaCorrecta() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("Incorrecta#123", null).andExpect(status().isUnauthorized());
        }

        login(PASSWORD, null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("bloqueada")));
        assertThat(superadminRepo.findByEmail(EMAIL).orElseThrow().getLockedUntil()).isNotNull();
    }

    @Test
    void codigosIncorrectos_tambienCuentanParaElBloqueo() throws Exception {
        String secret = secretFrom(login(PASSWORD, null));
        long now = System.currentTimeMillis() / 1000;
        enroll(PASSWORD, TotpUtil.codeFor(secret, now)).andExpect(status().isOk());

        for (int i = 0; i < 5; i++) {
            login(PASSWORD, "000000").andExpect(status().isUnauthorized());
        }

        login(PASSWORD, TotpUtil.codeFor(secret, now + 30)).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void enrolar_conCodigoIncorrecto_noActivaElSegundoFactor() throws Exception {
        login(PASSWORD, null);

        enroll(PASSWORD, "000000").andExpect(status().isUnauthorized());

        assertThat(superadminRepo.findByEmail(EMAIL).orElseThrow().isTotpEnabled()).isFalse();
    }

    private ResultActions login(String password, String code) throws Exception {
        return mockMvc.perform(post("/api/v1/superadmin/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(password, code)));
    }

    private ResultActions enroll(String password, String code) throws Exception {
        return mockMvc.perform(post("/api/v1/superadmin/auth/totp/enroll")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(password, code)));
    }

    private String body(String password, String code) throws Exception {
        var node = objectMapper.createObjectNode().put("email", EMAIL).put("password", password);
        if (code != null) {
            node.put("totpCode", code);
        }
        return objectMapper.writeValueAsString(node);
    }

    private String secretFrom(ResultActions result) throws Exception {
        return json(result).get("totpSecret").asText();
    }

    private String tokenFrom(ResultActions result) throws Exception {
        return json(result).get("token").asText();
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
