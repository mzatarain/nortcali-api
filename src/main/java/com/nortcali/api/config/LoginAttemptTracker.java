package com.nortcali.api.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bloqueo por cuenta en el login de empleados (auditoría 2026-12-15, LOW "sin bloqueo por
 * cuenta"): {@link LoginRateLimiter} limita por IP, pero un atacante con muchas IPs podía
 * probar contraseñas contra una misma cuenta sin límite.
 *
 * Cuenta los fallos por email (exista o no la cuenta, para no revelar cuáles existen) y,
 * al llegar a {@code maxFailures}, bloquea ese email {@code lockMinutes} minutos. Un login
 * exitoso reinicia el contador. Vive en memoria (Caffeine, como el limitador por IP): hay una
 * sola instancia del backend y un reinicio solo libera bloqueos antes de tiempo.
 */
@Component
public class LoginAttemptTracker {

    @Value("${auth.login-lockout.max-failures:10}")
    private int maxFailures;

    @Value("${auth.login-lockout.minutes:15}")
    private long lockMinutes;

    private record Attempts(int failures, Instant lockedUntil) {}

    // Los contadores sin bloqueo se olvidan 30 min después del último fallo
    private final Cache<String, Attempts> attempts = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(30))
            .maximumSize(100_000)
            .build();

    public boolean isLocked(String email) {
        Attempts a = attempts.getIfPresent(key(email));
        return a != null && a.lockedUntil() != null && Instant.now().isBefore(a.lockedUntil());
    }

    /**
     * Registra un fallo. Devuelve {@code true} solo en el fallo que dispara el bloqueo, para
     * que el llamador avise al dueño de la cuenta una sola vez.
     */
    public boolean recordFailure(String email) {
        AtomicBoolean justLocked = new AtomicBoolean(false);
        attempts.asMap().compute(key(email), (k, a) -> {
            int failures = (a == null || a.lockedUntil() != null) ? 1 : a.failures() + 1;
            if (failures >= maxFailures) {
                justLocked.set(true);
                return new Attempts(0, Instant.now().plus(Duration.ofMinutes(lockMinutes)));
            }
            return new Attempts(failures, null);
        });
        return justLocked.get();
    }

    public void reset(String email) {
        attempts.invalidate(key(email));
    }

    public long getLockMinutes() {
        return lockMinutes;
    }

    private static String key(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
