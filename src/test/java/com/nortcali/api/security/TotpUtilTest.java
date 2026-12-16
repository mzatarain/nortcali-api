package com.nortcali.api.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class TotpUtilTest {

    // Secreto SHA1 de los vectores de prueba del RFC 6238 (apéndice B)
    private static final byte[] RFC_KEY = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final String RFC_SECRET = TotpUtil.base32Encode(RFC_KEY);

    @Test
    void codigos_coincidenConLosVectoresDelRfc6238() {
        // El RFC da 8 dígitos; con 6 dígitos son los últimos 6
        assertThat(TotpUtil.codeFor(RFC_SECRET, 59L)).isEqualTo("287082");
        assertThat(TotpUtil.codeFor(RFC_SECRET, 1111111109L)).isEqualTo("081804");
        assertThat(TotpUtil.codeFor(RFC_SECRET, 1111111111L)).isEqualTo("050471");
        assertThat(TotpUtil.codeFor(RFC_SECRET, 1234567890L)).isEqualTo("005924");
        assertThat(TotpUtil.codeFor(RFC_SECRET, 2000000000L)).isEqualTo("279037");
    }

    @Test
    void base32_idaYVuelta() {
        assertThat(TotpUtil.base32Decode(RFC_SECRET)).isEqualTo(RFC_KEY);
        assertThat(RFC_SECRET).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
    }

    @Test
    void verify_aceptaElPasoActualYLosVecinos_yRechazaLosDemas() {
        long now = 1_700_000_000L;
        String secret = TotpUtil.generateSecret();

        assertThat(TotpUtil.verify(secret, TotpUtil.codeFor(secret, now), now)).hasValue(now / 30);
        assertThat(TotpUtil.verify(secret, TotpUtil.codeFor(secret, now - 30), now)).isPresent();
        assertThat(TotpUtil.verify(secret, TotpUtil.codeFor(secret, now + 30), now)).isPresent();
        assertThat(TotpUtil.verify(secret, TotpUtil.codeFor(secret, now - 90), now)).isEmpty();
    }

    @Test
    void verify_rechazaFormatosInvalidos() {
        String secret = TotpUtil.generateSecret();
        assertThat(TotpUtil.verify(secret, null, 0)).isEmpty();
        assertThat(TotpUtil.verify(secret, "12345", 0)).isEmpty();
        assertThat(TotpUtil.verify(secret, "abcdef", 0)).isEmpty();
        assertThat(TotpUtil.verify(null, "123456", 0)).isEmpty();
    }

    @Test
    void generateSecret_esDe160BitsEnBase32() {
        String secret = TotpUtil.generateSecret();
        assertThat(secret).matches("[A-Z2-7]{32}");
        assertThat(TotpUtil.base32Decode(secret)).hasSize(20);
    }

    @Test
    void otpauthUri_tieneElFormatoQueEsperanLasApps() {
        assertThat(TotpUtil.otpauthUri("NortCali", "ops@nortcali.com", "ABC"))
                .isEqualTo("otpauth://totp/NortCali:ops%40nortcali.com?secret=ABC&issuer=NortCali"
                        + "&algorithm=SHA1&digits=6&period=30");
    }
}
