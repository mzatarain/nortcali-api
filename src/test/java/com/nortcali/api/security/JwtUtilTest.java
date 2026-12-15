package com.nortcali.api.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JwtUtilTest {

    private final JwtUtil jwtUtil = new JwtUtil("clave-de-prueba-de-al-menos-32-caracteres-xx", 3_600_000L);

    // Regresión: dos tokens del mismo usuario emitidos en el mismo segundo eran idénticos
    // (mismos claims, iat con resolución de segundos) y su hash chocaba con el índice único
    // de sessions.token → 500 en login/refresh (p. ej. dos pestañas renovando a la vez).
    @Test
    void tokensEmitidosEnElMismoSegundoSonDistintos() {
        String a = jwtUtil.generateToken("cajero@example.com", 1L);
        String b = jwtUtil.generateToken("cajero@example.com", 1L);
        assertThat(a).isNotEqualTo(b);
        assertThat(jwtUtil.getUsername(b)).isEqualTo("cajero@example.com");

        assertThat(jwtUtil.generateSuperadminToken("sa@example.com"))
                .isNotEqualTo(jwtUtil.generateSuperadminToken("sa@example.com"));
        assertThat(jwtUtil.generateImpersonationToken("e@example.com", 1L, "sa@example.com"))
                .isNotEqualTo(jwtUtil.generateImpersonationToken("e@example.com", 1L, "sa@example.com"));
    }
}
