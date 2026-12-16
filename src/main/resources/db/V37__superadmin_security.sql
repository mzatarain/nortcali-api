-- Auditoría de seguridad 2026-12-15 (MEDIUM "cuenta de superadmin con controles débiles"):
-- segundo factor TOTP, bloqueo por cuenta tras intentos fallidos y sesiones revocables.

ALTER TABLE superadmins
    ADD COLUMN totp_secret           VARCHAR(64) NULL,
    ADD COLUMN totp_enabled          TINYINT(1)  NOT NULL DEFAULT 0,
    -- Último paso de 30 s aceptado: impide reusar el mismo código dentro de su ventana
    ADD COLUMN totp_last_step        BIGINT      NULL,
    ADD COLUMN failed_login_attempts INT         NOT NULL DEFAULT 0,
    ADD COLUMN locked_until          DATETIME    NULL;

-- Sesiones de superadmin: antes el token no tenía fila en BD y no se podía revocar. Borrar al
-- superadmin borra sus sesiones (ON DELETE CASCADE), así su token deja de valer al instante.
CREATE TABLE superadmin_sessions (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    superadmin_id  BIGINT      NOT NULL,
    token_hash     CHAR(64)    NOT NULL,
    ip_address     VARCHAR(45) NULL,
    is_active      TINYINT(1)  NOT NULL DEFAULT 1,
    created_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at     DATETIME    NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_superadmin_sessions_token (token_hash),
    KEY idx_superadmin_sessions_superadmin (superadmin_id),
    CONSTRAINT fk_superadmin_sessions_superadmin FOREIGN KEY (superadmin_id)
        REFERENCES superadmins (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
