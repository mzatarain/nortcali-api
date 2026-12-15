package com.nortcali.api.service.impl;

import com.nortcali.api.dto.request.CheckoutSessionRequest;
import com.nortcali.api.dto.response.CheckoutSessionResponse;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.entity.Tenant;
import com.nortcali.api.entity.enums.TenantStatus;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.TenantRepository;
import com.nortcali.api.service.EmailService;
import com.stripe.model.Subscription;
import com.stripe.model.checkout.Session;
import com.stripe.param.SubscriptionUpdateParams;
import com.stripe.param.checkout.SessionCreateParams;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cambio de plan de un tenant en prueba que ya tiene suscripción: debe modificar la misma
 * suscripción en Stripe, nunca abrir un Checkout nuevo (eso crearía una segunda suscripción
 * sin trial, cobrada de inmediato, además de la original). Bug encontrado 2026-12-15.
 */
@ExtendWith(MockitoExtension.class)
class BillingServiceImplPlanChangeTest {

    @Mock TenantRepository tenantRepo;
    @Mock RestaurantRepository restaurantRepo;
    @Mock EmployeeRepository employeeRepo;
    @Mock EmailService emailService;

    @InjectMocks
    BillingServiceImpl service;

    private Tenant tenant;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "priceBasico", "price_basico");
        ReflectionTestUtils.setField(service, "pricePro", "price_pro");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin@example.com", null, List.of()));
        tenant = new Tenant();
        tenant.setId(10L);
        tenant.setName("Tenant de prueba");
        tenant.setPlan("basico");
        tenant.setStatus(TenantStatus.TRIAL);
        tenant.setTrialEndsAt(LocalDateTime.now().plusDays(14));
        tenant.setStripeCustomerId("cus_TEST");
        tenant.setStripeSubscriptionId("sub_TEST");
        Restaurant restaurant = new Restaurant();
        restaurant.setTenant(tenant);
        Employee employee = new Employee();
        employee.setRestaurant(Set.of(restaurant));
        when(employeeRepo.findByEmailWithRestaurants("admin@example.com")).thenReturn(Optional.of(employee));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void cambioDePlan_tenantEnTrialConSuscripcion_modificaLaMismaSuscripcion() throws Exception {
        Subscription subscription = mock(Subscription.class, Answers.RETURNS_DEEP_STUBS);
        when(subscription.getItems().getData().get(0).getId()).thenReturn("si_TEST");
        CheckoutSessionRequest request = new CheckoutSessionRequest();
        request.setPlan("pro");

        try (MockedStatic<Subscription> subs = mockStatic(Subscription.class);
             MockedStatic<Session> sessions = mockStatic(Session.class)) {
            subs.when(() -> Subscription.retrieve("sub_TEST")).thenReturn(subscription);

            CheckoutSessionResponse response = service.createCheckoutSession(request);

            assertThat(response.immediate()).isTrue();
            assertThat(response.url()).isNull();
            verify(subscription).update(any(SubscriptionUpdateParams.class));
            sessions.verifyNoInteractions();
        }
        assertThat(tenant.getPlan()).isEqualTo("pro");
        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.TRIAL);
        verify(tenantRepo).save(tenant);
    }

    @Test
    void checkoutDeOnboarding_tenantEnTrialSinSuscripcion_abreCheckout() throws Exception {
        tenant.setStripeSubscriptionId(null);
        Session session = mock(Session.class);
        when(session.getUrl()).thenReturn("https://checkout.stripe.com/test");
        CheckoutSessionRequest request = new CheckoutSessionRequest();
        request.setPlan("basico");

        try (MockedStatic<Session> sessions = mockStatic(Session.class)) {
            sessions.when(() -> Session.create(any(SessionCreateParams.class))).thenReturn(session);

            CheckoutSessionResponse response = service.createCheckoutSession(request);

            assertThat(response.immediate()).isFalse();
            assertThat(response.url()).isEqualTo("https://checkout.stripe.com/test");
        }
    }
}
