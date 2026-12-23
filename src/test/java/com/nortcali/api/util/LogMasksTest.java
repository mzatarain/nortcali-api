package com.nortcali.api.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LogMasksTest {

    @Test
    void email_dejaSoloLaPrimeraLetraYElDominio() {
        assertThat(LogMasks.email("manuel@nortcali.com")).isEqualTo("m***@nortcali.com");
    }

    @Test
    void email_nuloOInvalido_seOcultaCompleto() {
        assertThat(LogMasks.email(null)).isEqualTo("***");
        assertThat(LogMasks.email("sin-arroba")).isEqualTo("***");
        assertThat(LogMasks.email("@dominio.com")).isEqualTo("***");
    }
}
