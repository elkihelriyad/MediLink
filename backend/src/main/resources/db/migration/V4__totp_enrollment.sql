-- =============================================================================
-- MediLink — V4 : Suivi de l'enrôlement 2FA TOTP à la première connexion
-- =============================================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS totp_enrolled BOOLEAN NOT NULL DEFAULT FALSE;
