package com.nortcali.api.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public class SuperadminLoginRequest {

    @NotBlank(message = "El email es obligatorio")
    @Email(message = "El email no tiene un formato válido")
    private String email;

    @NotBlank(message = "La contraseña es obligatoria")
    private String password;

    /** Código TOTP de 6 dígitos; ausente solo en el primer login, antes de activar el segundo factor. */
    @jakarta.validation.constraints.Pattern(regexp = "^$|^\\d{6}$", message = "El código debe tener 6 dígitos")
    private String totpCode;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getTotpCode() { return totpCode; }
    public void setTotpCode(String totpCode) { this.totpCode = totpCode; }
}
