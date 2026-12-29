package com.nortcali.api.service.impl;

import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static org.assertj.core.api.Assertions.assertThat;

/** Renderiza las plantillas de correo con Thymeleaf real (en los demás tests EmailService va mockeado). */
class EmailTemplatesTest {

    private final SpringTemplateEngine engine = engine();

    private static SpringTemplateEngine engine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    @Test
    void accountLocked_muestraNombreMinutosYEnlaceDeRecuperacion() {
        Context ctx = new Context();
        ctx.setVariable("frontendUrl", "https://app.nortcali.com");
        ctx.setVariable("employeeName", "Carlos");
        ctx.setVariable("lockMinutes", 15L);

        String html = engine.process("email/account-locked", ctx);

        assertThat(html)
                .contains("Carlos")
                .contains("<strong>15</strong> minutos")
                .contains("href=\"https://app.nortcali.com/forgot-password\"");
    }

    @Test
    void trialEnding_suscripcionVigente_anunciaElPrimerCobro() {
        String html = engine.process("email/trial-ending", trialEndingContext(false));

        assertThat(html)
                .contains("Bar de prueba")
                .contains("29 de diciembre de 2026")
                .contains("se realizará el")
                .contains("cancelar antes del cobro")
                .doesNotContain("no se te cobrará")
                .doesNotContain("solo lectura");
    }

    @Test
    void trialEnding_suscripcionCancelada_avisaQueNoHayCobroYQuedaEnSoloLectura() {
        // Bug 2026-12-26: el tenant 10 canceló durante la prueba y el correo le anunciaba el cobro.
        String html = engine.process("email/trial-ending", trialEndingContext(true));

        assertThat(html)
                .contains("Bar de prueba")
                .contains("29 de diciembre de 2026")
                .contains("no se te cobrará nada")
                .contains("solo lectura")
                .contains("Reactiva tu suscripción")
                .doesNotContain("se realizará el")
                .doesNotContain("cancelar antes del cobro");
    }

    private static Context trialEndingContext(boolean cancelAtPeriodEnd) {
        Context ctx = new Context();
        ctx.setVariable("frontendUrl", "https://app.nortcali.com");
        ctx.setVariable("tenantName", "Bar de prueba");
        ctx.setVariable("trialEndsAt", "29 de diciembre de 2026");
        ctx.setVariable("cancelAtPeriodEnd", cancelAtPeriodEnd);
        return ctx;
    }
}
