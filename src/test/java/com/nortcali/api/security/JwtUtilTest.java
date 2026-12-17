package com.nortcali.api.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JwtUtilTest {

    private final JwtUtil jwtUtil = new JwtUtil("clave-de-prueba-de-al-menos-32-caracteres-xx", 28_800_000L, 3_600_000L);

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

    // Auditoría de frontend 2026-12-15 (MEDIUM): el token de superadmin dura 1 h, no las 8 h de
    // un empleado; la impersonación sigue con la duración normal de un empleado.
    @Test
    void tokenDeSuperadminExpiraAntesQueElDeEmpleado() {
        long ahora = System.currentTimeMillis();
        long superadmin = jwtUtil.getExpirationDate(jwtUtil.generateSuperadminToken("sa@example.com")).getTime() - ahora;
        long empleado = jwtUtil.getExpirationDate(jwtUtil.generateToken("cajero@example.com", 1L)).getTime() - ahora;

        assertThat(superadmin).isBetween(3_595_000L, 3_600_000L);
        assertThat(empleado).isBetween(28_795_000L, 28_800_000L);
        assertThat(jwtUtil.getSuperadminExpiration()).isEqualTo(3_600_000L);
    }
}
