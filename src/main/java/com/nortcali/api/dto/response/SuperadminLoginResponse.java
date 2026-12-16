package com.nortcali.api.dto.response;

/**
 * Respuesta del login de superadmin. Si el segundo factor todavía no está activado,
 * {@code token} es null y {@code totpEnrollmentRequired} es true: el panel muestra
 * {@code totpSecret}/{@code otpauthUri} para registrarlo en una app de autenticación y confirma
 * con el primer código en {@code POST /superadmin/auth/totp/enroll}.
 */
public record SuperadminLoginResponse(String token, String name, String email,
                                      boolean totpEnrollmentRequired, String totpSecret, String otpauthUri) {

    public static SuperadminLoginResponse authenticated(String token, String name, String email) {
        return new SuperadminLoginResponse(token, name, email, false, null, null);
    }

    public static SuperadminLoginResponse enrollment(String name, String email, String secret, String otpauthUri) {
        return new SuperadminLoginResponse(null, name, email, true, secret, otpauthUri);
    }
}
