package com.nortcali.api.service.impl;

import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.entity.Tenant;
import com.nortcali.api.entity.enums.TenantStatus;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.TenantRepository;
import com.nortcali.api.service.EmailService;
import com.stripe.net.Webhook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Webhook {@code invoice.payment_succeeded}: la factura de $0 que Stripe emite al crear una
 * suscripción con trial no debe activar al tenant ni mandar el correo de "Pago recibido"
 * (bug visto en producción 2026-12-14). Un cobro real sí lo activa.
 */
@ExtendWith(MockitoExtension.class)
class BillingServiceImplWebhookTest {

    private static final String SECRET = "whsec_test_secret";
    private static final String CUSTOMER = "cus_TEST123";

    @Mock TenantRepository tenantRepo;
    @Mock RestaurantRepository restaurantRepo;
    @Mock EmployeeRepository employeeRepo;
    @Mock EmailService emailService;

    @InjectMocks
    BillingServiceImpl service;

    private Tenant tenant;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "webhookSecret", SECRET);
        tenant = new Tenant();
        tenant.setId(10L);
        tenant.setName("Tenant de prueba");
        tenant.setPlan("basico");
        tenant.setStatus(TenantStatus.TRIAL);
        tenant.setStripeCustomerId(CUSTOMER);
    }

    @Test
    void paymentSucceeded_facturaCeroDeInicioDeTrial_noActivaNiEnviaCorreo() throws Exception {
        // El tenant sí existe: la prueba falla si el código llega a procesar la factura.
        lenient().when(tenantRepo.findByStripeCustomerId(CUSTOMER)).thenReturn(Optional.of(tenant));
        sendInvoiceEvent("subscription_create", 0);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.TRIAL);
        verify(tenantRepo, never()).save(any());
        verify(emailService, never()).sendPaymentSucceeded(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void paymentSucceeded_facturaCeroPorCambioDePlanEnTrial_noActivaNiEnviaCorreo() throws Exception {
        // El tenant sí existe: la prueba falla si el código llega a procesar la factura.
        lenient().when(tenantRepo.findByStripeCustomerId(CUSTOMER)).thenReturn(Optional.of(tenant));
        sendInvoiceEvent("subscription_update", 0);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.TRIAL);
        verify(tenantRepo, never()).save(any());
        verify(emailService, never()).sendPaymentSucceeded(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void subscriptionUpdated_trialTerminaYSuscripcionActiva_pasaAActive() throws Exception {
        tenant.setStripeSubscriptionId("sub_TEST");
        when(tenantRepo.findByStripeCustomerId(CUSTOMER)).thenReturn(Optional.of(tenant));

        sendSubscriptionUpdatedEvent("active", false);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.ACTIVE);
        assertThat(tenant.getTrialEndsAt()).isNull();
        verify(tenantRepo).save(tenant);
    }

    @Test
    void subscriptionUpdated_sigueEnTrialConCancelacion_soloMarcaCancelAtPeriodEnd() throws Exception {
        tenant.setStripeSubscriptionId("sub_TEST");
        when(tenantRepo.findByStripeCustomerId(CUSTOMER)).thenReturn(Optional.of(tenant));

        sendSubscriptionUpdatedEvent("trialing", true);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.TRIAL);
        assertThat(tenant.isCancelAtPeriodEnd()).isTrue();
        verify(tenantRepo).save(tenant);
    }

    @Test
    void subscriptionUpdated_activeViejoConTenantPastDue_noLoReactiva() throws Exception {
        tenant.setStripeSubscriptionId("sub_TEST");
        tenant.setStatus(TenantStatus.PAST_DUE);
        when(tenantRepo.findByStripeCustomerId(CUSTOMER)).thenReturn(Optional.of(tenant));

        sendSubscriptionUpdatedEvent("active", false);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.PAST_DUE);
        verify(tenantRepo, never()).save(any());
    }

    @Test
    void paymentSucceeded_cobroRealAlTerminarTrial_activaYEnviaCorreo() throws Exception {
        when(tenantRepo.findByStripeCustomerId(CUSTOMER)).thenReturn(Optional.of(tenant));

        sendInvoiceEvent("subscription_cycle", 54900);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.ACTIVE);
        verify(tenantRepo).save(tenant);
        verify(emailService).sendPaymentSucceeded(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void paymentSucceeded_inicioSinTrialConCobro_activa() throws Exception {
        when(tenantRepo.findByStripeCustomerId(CUSTOMER)).thenReturn(Optional.of(tenant));

        sendInvoiceEvent("subscription_create", 54900);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.ACTIVE);
        verify(tenantRepo).save(tenant);
    }

    private void sendInvoiceEvent(String billingReason, long amountPaid) throws Exception {
        sendSigned("""
                {"id":"evt_test","object":"event","api_version":"2025-03-31.basil",
                 "type":"invoice.payment_succeeded","created":1797320220,"livemode":false,
                 "data":{"object":{"id":"in_test","object":"invoice","customer":"%s",
                   "customer_email":"admin@example.com","billing_reason":"%s",
                   "amount_paid":%d,"hosted_invoice_url":"https://invoice.stripe.com/i/test"}}}
                """.formatted(CUSTOMER, billingReason, amountPaid));
    }

    @Test
    void trialWillEnd_suscripcionVigente_enviaCorreoConCobro() throws Exception {
        givenTenantWithAdmin();

        sendTrialWillEndEvent(false);

        verify(emailService).sendTrialEndingSoon(eq("admin@example.com"), eq("Tenant de prueba"), any(), eq(false));
    }

    @Test
    void trialWillEnd_suscripcionCanceladaEnLaPrueba_enviaCorreoSinCobro() throws Exception {
        // Bug 2026-12-26: el tenant 10 canceló durante la prueba y el correo le anunciaba el cobro.
        givenTenantWithAdmin();

        sendTrialWillEndEvent(true);

        verify(emailService).sendTrialEndingSoon(eq("admin@example.com"), eq("Tenant de prueba"), any(), eq(true));
    }

    private void givenTenantWithAdmin() {
        Restaurant restaurant = new Restaurant();
        restaurant.setId(100L);
        Employee admin = new Employee();
        admin.setRole("TENANT_ADMIN");
        admin.setEmail("admin@example.com");
        when(tenantRepo.findByStripeCustomerId(CUSTOMER)).thenReturn(Optional.of(tenant));
        when(restaurantRepo.findByTenantId(10L)).thenReturn(List.of(restaurant));
        when(employeeRepo.findByRestaurantsId(100L)).thenReturn(List.of(admin));
    }

    private void sendTrialWillEndEvent(boolean cancelAtPeriodEnd) throws Exception {
        sendSigned("""
                {"id":"evt_test_twe","object":"event","api_version":"2025-03-31.basil",
                 "type":"customer.subscription.trial_will_end","created":1797320220,"livemode":false,
                 "data":{"object":{"id":"sub_TEST","object":"subscription","customer":"%s",
                   "status":"trialing","cancel_at_period_end":%s}}}
                """.formatted(CUSTOMER, cancelAtPeriodEnd));
    }

    private void sendSubscriptionUpdatedEvent(String status, boolean cancelAtPeriodEnd) throws Exception {
        sendSigned("""
                {"id":"evt_test_sub","object":"event","api_version":"2025-03-31.basil",
                 "type":"customer.subscription.updated","created":1797320220,"livemode":false,
                 "data":{"object":{"id":"sub_TEST","object":"subscription","customer":"%s",
                   "status":"%s","cancel_at_period_end":%s}}}
                """.formatted(CUSTOMER, status, cancelAtPeriodEnd));
    }

    private void sendSigned(String payload) throws Exception {
        long timestamp = Webhook.Util.getTimeNow();
        String signature = Webhook.Util.computeHmacSha256(SECRET, timestamp + "." + payload);
        service.handleWebhookEvent(payload, "t=" + timestamp + ",v1=" + signature);
    }
}
