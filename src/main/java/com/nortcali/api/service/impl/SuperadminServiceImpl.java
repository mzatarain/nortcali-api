package com.nortcali.api.service.impl;

import com.nortcali.api.dto.request.SuperadminLoginRequest;
import com.nortcali.api.dto.response.LoginResponse;
import com.nortcali.api.dto.response.PlatformMetricsResponse;
import com.nortcali.api.dto.response.SuperadminEmployeeResponse;
import com.nortcali.api.dto.response.SuperadminLoginResponse;
import com.nortcali.api.dto.response.TenantSummaryResponse;
import com.nortcali.api.entity.Employee;
import com.nortcali.api.entity.ImpersonationAudit;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.entity.Session;
import com.nortcali.api.entity.Superadmin;
import com.nortcali.api.entity.SuperadminSession;
import com.nortcali.api.entity.Tenant;
import com.nortcali.api.entity.enums.TenantStatus;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.repository.EmployeeRepository;
import com.nortcali.api.repository.ImpersonationAuditRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.SessionRepository;
import com.nortcali.api.repository.SuperadminRepository;
import com.nortcali.api.repository.SuperadminSessionRepository;
import com.nortcali.api.repository.TenantRepository;
import com.nortcali.api.security.JwtUtil;
import com.nortcali.api.security.TotpUtil;
import com.nortcali.api.service.SuperadminService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalLong;

@Service
@Transactional
@Slf4j
public class SuperadminServiceImpl implements SuperadminService {

    private final SuperadminRepository superadminRepo;
    private final TenantRepository tenantRepo;
    private final RestaurantRepository restaurantRepo;
    private final EmployeeRepository employeeRepo;
    private final SessionRepository sessionRepo;
    private final ImpersonationAuditRepository auditRepo;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final SuperadminSessionRepository superadminSessionRepo;

    /** Auditoría 2026-12-15: bloqueo por cuenta (no por IP) — frena un ataque repartido entre muchas IPs. */
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final int LOCK_MINUTES = 15;
    private static final String TOTP_ISSUER = "NortCali";

    /** Fase 9 (plan SaaS): precios de plan en MXN — mismos valores que la tabla de Fase 3, para MRR sin llamar a Stripe. */
    @Value("${billing.plan-amounts.basico}")
    private BigDecimal planAmountBasico;

    @Value("${billing.plan-amounts.pro}")
    private BigDecimal planAmountPro;

    @Value("${billing.plan-amounts.enterprise}")
    private BigDecimal planAmountEnterprise;

    @Value("${app.tenant-inactivity-threshold-days:14}")
    private int inactivityThresholdDays;

    public SuperadminServiceImpl(SuperadminRepository superadminRepo,
                                  TenantRepository tenantRepo,
                                  RestaurantRepository restaurantRepo,
                                  EmployeeRepository employeeRepo,
                                  SessionRepository sessionRepo,
                                  ImpersonationAuditRepository auditRepo,
                                  JwtUtil jwtUtil,
                                  PasswordEncoder passwordEncoder,
                                  SuperadminSessionRepository superadminSessionRepo) {
        this.superadminSessionRepo = superadminSessionRepo;
        this.superadminRepo = superadminRepo;
        this.tenantRepo = tenantRepo;
        this.restaurantRepo = restaurantRepo;
        this.employeeRepo = employeeRepo;
        this.sessionRepo = sessionRepo;
        this.auditRepo = auditRepo;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
    }

    /*
     * noRollbackFor: el contador de intentos fallidos y el bloqueo se guardan aunque el login
     * termine en BadCredentialsException — sin esto la excepción revertiría el incremento.
     */
    @Override
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public SuperadminLoginResponse login(SuperadminLoginRequest request, String ipAddress) {
        Superadmin superadmin = checkPassword(request);

        if (!superadmin.isTotpEnabled()) {
            // Primer login tras V37: todavía no hay segundo factor. Se entrega la clave para
            // registrarla en la app (la misma en cada intento hasta confirmarla) y no hay token.
            if (superadmin.getTotpSecret() == null) {
                superadmin.setTotpSecret(TotpUtil.generateSecret());
                superadminRepo.save(superadmin);
            }
            log.info("Superadmin '{}' debe activar el segundo factor", superadmin.getEmail());
            return SuperadminLoginResponse.enrollment(superadmin.getName(), superadmin.getEmail(),
                    superadmin.getTotpSecret(),
                    TotpUtil.otpauthUri(TOTP_ISSUER, superadmin.getEmail(), superadmin.getTotpSecret()));
        }

        requireValidCode(superadmin, request.getTotpCode());
        return openSession(superadmin, ipAddress);
    }

    @Override
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public SuperadminLoginResponse confirmTotpEnrollment(SuperadminLoginRequest request, String ipAddress) {
        Superadmin superadmin = checkPassword(request);
        if (superadmin.isTotpEnabled()) {
            throw new BusinessRuleException("El segundo factor ya está activado. Inicia sesión con tu código.");
        }
        if (superadmin.getTotpSecret() == null) {
            throw new BusinessRuleException("Inicia sesión primero para obtener la clave del segundo factor.");
        }
        requireValidCode(superadmin, request.getTotpCode());
        superadmin.setTotpEnabled(true);
        log.info("Segundo factor activado para el superadmin '{}'", superadmin.getEmail());
        return openSession(superadmin, ipAddress);
    }

    @Override
    public void logout(String token) {
        superadminSessionRepo.findByTokenHashAndIsActiveTrue(sha256Hex(token)).ifPresent(s -> {
            s.setActive(false);
            superadminSessionRepo.save(s);
            log.info("Sesión de superadmin cerrada");
        });
    }

    /** Valida bloqueo y contraseña; cada contraseña incorrecta cuenta para el bloqueo de la cuenta. */
    private Superadmin checkPassword(SuperadminLoginRequest request) {
        Superadmin superadmin = superadminRepo.findByEmail(request.getEmail())
                .orElseThrow(() -> new BadCredentialsException("Credenciales inválidas"));

        LocalDateTime now = LocalDateTime.now();
        if (superadmin.getLockedUntil() != null && superadmin.getLockedUntil().isAfter(now)) {
            long minutes = Math.max(1, ChronoUnit.MINUTES.between(now, superadmin.getLockedUntil()) + 1);
            throw new BusinessRuleException("Cuenta bloqueada por intentos fallidos. Intenta de nuevo en "
                    + minutes + " min.");
        }
        if (!passwordEncoder.matches(request.getPassword(), superadmin.getPassword())) {
            registerFailure(superadmin);
            throw new BadCredentialsException("Credenciales inválidas");
        }
        return superadmin;
    }

    /** Código TOTP válido y no reutilizado; un código incorrecto también cuenta para el bloqueo. */
    private void requireValidCode(Superadmin superadmin, String code) {
        OptionalLong step = TotpUtil.verify(superadmin.getTotpSecret(), code,
                System.currentTimeMillis() / 1000);
        Long lastStep = superadmin.getTotpLastStep();
        if (step.isEmpty() || (lastStep != null && step.getAsLong() <= lastStep)) {
            registerFailure(superadmin);
            throw new BadCredentialsException("Código de verificación inválido");
        }
        superadmin.setTotpLastStep(step.getAsLong());
    }

    private void registerFailure(Superadmin superadmin) {
        int attempts = superadmin.getFailedLoginAttempts() + 1;
        if (attempts >= MAX_FAILED_ATTEMPTS) {
            superadmin.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_MINUTES));
            superadmin.setFailedLoginAttempts(0);
            log.warn("Superadmin '{}' bloqueado {} min tras {} intentos fallidos",
                    superadmin.getEmail(), LOCK_MINUTES, MAX_FAILED_ATTEMPTS);
        } else {
            superadmin.setFailedLoginAttempts(attempts);
        }
        superadminRepo.save(superadmin);
    }

    private SuperadminLoginResponse openSession(Superadmin superadmin, String ipAddress) {
        superadmin.setFailedLoginAttempts(0);
        superadmin.setLockedUntil(null);
        superadminRepo.save(superadmin);

        String token = jwtUtil.generateSuperadminToken(superadmin.getEmail());
        SuperadminSession session = new SuperadminSession();
        session.setSuperadmin(superadmin);
        session.setTokenHash(sha256Hex(token));
        session.setIpAddress(ipAddress);
        session.setActive(true);
        session.setExpiresAt(LocalDateTime.now().plusSeconds(jwtUtil.getSuperadminExpiration() / 1000));
        superadminSessionRepo.save(session);

        log.info("Login de superadmin exitoso para '{}'", superadmin.getEmail());
        return SuperadminLoginResponse.authenticated(token, superadmin.getName(), superadmin.getEmail());
    }

    @Override
    @Transactional(readOnly = true)
    public List<TenantSummaryResponse> listTenants() {
        return tenantRepo.findAll().stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PlatformMetricsResponse getMetrics() {
        List<Tenant> all = tenantRepo.findAll();

        long trial = 0, active = 0, pastDue = 0, suspended = 0, cancelled = 0, inactive = 0, exempt = 0;
        BigDecimal mrr = BigDecimal.ZERO;

        for (Tenant tenant : all) {
            if (tenant.isBillingExempt()) {
                exempt++;
            }
            switch (tenant.getStatus()) {
                case TRIAL -> trial++;
                case ACTIVE -> {
                    active++;
                    // Fase 13 (go-live): un tenant exento (NortCali) no es ingreso recurrente
                    if (!tenant.isBillingExempt()) {
                        mrr = mrr.add(planAmount(tenant.getPlan()));
                    }
                    if (isInactive(tenant)) {
                        inactive++;
                    }
                }
                case PAST_DUE -> pastDue++;
                case SUSPENDED -> suspended++;
                case CANCELLED -> cancelled++;
            }
        }

        long everPaidOrChurned = active + pastDue + cancelled;
        BigDecimal churnRate = everPaidOrChurned == 0
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(cancelled)
                        .divide(BigDecimal.valueOf(everPaidOrChurned), 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100))
                        .setScale(2, RoundingMode.HALF_UP);

        return new PlatformMetricsResponse(
                all.size(), trial, active, pastDue, suspended, cancelled, mrr, churnRate, inactive, exempt);
    }

    private BigDecimal planAmount(String plan) {
        if (plan == null) {
            return BigDecimal.ZERO;
        }
        return switch (plan) {
            case "basico" -> planAmountBasico;
            case "pro" -> planAmountPro;
            case "enterprise" -> planAmountEnterprise;
            default -> BigDecimal.ZERO;
        };
    }

    /** Fase 9: mismo criterio que {@code TenantInactivityScheduler} — última conexión de cualquier empleado del tenant, o su alta si nunca se conectó nadie. */
    private boolean isInactive(Tenant tenant) {
        LocalDateTime lastLogin = employeeRepo.findMaxLastLoginByRestaurantsTenantId(tenant.getId());
        LocalDateTime baseline = lastLogin != null ? lastLogin : tenant.getCreatedAt();
        return baseline != null && ChronoUnit.DAYS.between(baseline, LocalDateTime.now()) >= inactivityThresholdDays;
    }

    @Override
    public void suspendTenant(Long tenantId) {
        Tenant tenant = findTenant(tenantId);
        tenant.setStatus(TenantStatus.SUSPENDED);
        tenantRepo.save(tenant);
        log.info("Tenant {} suspendido desde el panel de superadmin", tenantId);
    }

    @Override
    public void activateTenant(Long tenantId) {
        Tenant tenant = findTenant(tenantId);
        tenant.setStatus(TenantStatus.ACTIVE);
        tenantRepo.save(tenant);
        log.info("Tenant {} activado desde el panel de superadmin", tenantId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SuperadminEmployeeResponse> listTenantEmployees(Long tenantId) {
        findTenant(tenantId);
        return employeeRepo.findByRestaurantsTenantId(tenantId).stream()
                .map(e -> new SuperadminEmployeeResponse(
                        e.getId(),
                        e.getFirstName(),
                        e.getLastName(),
                        e.getEmail(),
                        e.getRole(),
                        e.getStatus(),
                        e.getRestaurant().stream().map(Restaurant::getName).toList()))
                .toList();
    }

    @Override
    public LoginResponse impersonate(Long employeeId, String superadminEmail, String ipAddress) {
        Employee employee = employeeRepo.findByIdWithRestaurants(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee " + employeeId));

        Long tenantId = employee.getRestaurant().stream()
                .findFirst()
                .map(r -> r.getTenant().getId())
                .orElseThrow(() -> new BusinessRuleException("Este empleado no tiene ningún restaurante asignado"));

        Superadmin superadmin = superadminRepo.findByEmail(superadminEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Superadmin " + superadminEmail));

        String token = jwtUtil.generateImpersonationToken(employee.getEmail(), tenantId, superadminEmail);

        Session session = new Session();
        session.setToken(sha256Hex(token));
        session.setEmployee(employee);
        session.setIpAddress(ipAddress);
        session.setActive(true);
        session.setExpiresAt(LocalDateTime.now().plusSeconds(jwtUtil.getExpiration() / 1000));
        sessionRepo.save(session);

        ImpersonationAudit audit = new ImpersonationAudit();
        audit.setSuperadminId(superadmin.getId());
        audit.setEmployeeId(employee.getId());
        audit.setTenantId(tenantId);
        audit.setIpAddress(ipAddress);
        auditRepo.save(audit);

        log.info("Superadmin '{}' impersonó al empleado '{}' (tenant {})", superadminEmail, employee.getEmail(), tenantId);
        return new LoginResponse(token, employee.getUsername(), employee.getRole());
    }

    private Tenant findTenant(Long tenantId) {
        return tenantRepo.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant " + tenantId));
    }

    private TenantSummaryResponse toSummary(Tenant tenant) {
        int restaurantCount = restaurantRepo.findByTenantId(tenant.getId()).size();
        long employeeCount = employeeRepo.countDistinctByRestaurantsTenantId(tenant.getId());
        LocalDateTime lastConnection = employeeRepo.findMaxLastLoginByRestaurantsTenantId(tenant.getId());
        return new TenantSummaryResponse(
                tenant.getId(),
                tenant.getName(),
                tenant.getStatus(),
                tenant.getPlan(),
                tenant.getCreatedAt(),
                tenant.getTrialEndsAt(),
                restaurantCount,
                employeeCount,
                lastConnection,
                tenant.isBillingExempt());
    }

    private static String sha256Hex(String input) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
