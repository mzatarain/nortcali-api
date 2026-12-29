package com.nortcali.api.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Fase 5 (plan SaaS): email transaccional. Cada método envía un template HTML (Thymeleaf) por
 * SMTP. Nunca lanza excepción hacia el llamador — un email fallido no debe tumbar el flujo de
 * negocio que lo dispara (registro, webhook de Stripe), igual que el patrón ya usado para la
 * venta auto-creada al entregar una orden.
 */
public interface EmailService {

    void sendWelcomeEmail(String toEmail, String employeeName, String tenantName);

    void sendPaymentSucceeded(String toEmail, String tenantName, String plan, BigDecimal amount, String hostedInvoiceUrl);

    void sendPaymentFailed(String toEmail, String tenantName);

    /**
     * Fase 7 (plan SaaS): disparado por el webhook {@code customer.subscription.trial_will_end} de Stripe.
     * Con {@code cancelAtPeriodEnd} el texto avisa que no habrá cobro y la cuenta queda en solo lectura,
     * en vez de anunciar el primer cobro.
     */
    void sendTrialEndingSoon(String toEmail, String tenantName, LocalDateTime trialEndsAt, boolean cancelAtPeriodEnd);

    /** Fase 9 (plan SaaS): disparado por {@code TenantInactivityScheduler} — destinatario es un superadmin, no el tenant. */
    void sendInactivityAlert(String toEmail, String tenantName, long daysInactive);

    /** Recuperación de contraseña: enlace de un solo uso, expira en 1 hora (ver {@code PasswordResetServiceImpl}). */
    void sendPasswordReset(String toEmail, String employeeName, String resetLink);

    /** Auditoría 2026-12-15: aviso al dueño de la cuenta cuando el login se bloquea por intentos fallidos. */
    void sendAccountLocked(String toEmail, String employeeName, long lockMinutes);
}
