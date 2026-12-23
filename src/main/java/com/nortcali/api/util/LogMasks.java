package com.nortcali.api.util;

/**
 * Enmascara datos personales antes de escribirlos en logs (auditoría 2026-12-15: los logs
 * tienen menos control de acceso y retención que la base). Donde hay un id de entidad,
 * preferir loggear el id; esto es para los casos donde solo se tiene el email.
 */
public final class LogMasks {

    private LogMasks() {
    }

    /** {@code manuel@dominio.com} → {@code m***@dominio.com}; null o sin "@" → {@code ***}. */
    public static String email(String email) {
        if (email == null) {
            return "***";
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
