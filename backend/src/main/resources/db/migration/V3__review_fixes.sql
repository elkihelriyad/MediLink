-- =============================================================================
-- MediLink — V3 : Corrections issues de la revue CDC (P0/P1/P2)
-- =============================================================================

-- 1. P0 Identite : separation stricte des defis OTP/2FA/Recuperation (usage, cible, essais)
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS otp_purpose VARCHAR(40),
    ADD COLUMN IF NOT EXISTS otp_target VARCHAR(180),
    ADD COLUMN IF NOT EXISTS otp_attempts INT NOT NULL DEFAULT 0;

-- 2. P1 Rappels & Agenda : versionnement des creneaux pour recalculer J-2 / J-1 / H-2 apres report
ALTER TABLE appointments
    ADD COLUMN IF NOT EXISTS schedule_version INT NOT NULL DEFAULT 1;

-- 3. P1 Notifications : cle d'idempotence unique par (rdv, version, echeance, canal) + trace d'envoi
ALTER TABLE notifications
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(180),
    ADD COLUMN IF NOT EXISTS reminder_milestone VARCHAR(16),
    ADD COLUMN IF NOT EXISTS schedule_version INT,
    ADD COLUMN IF NOT EXISTS sent_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS last_error TEXT;

CREATE UNIQUE INDEX IF NOT EXISTS uq_notifications_idempotency_key
    ON notifications (idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- 4. P1 Paiement : devis net serveur explicite, reference prestataire et suivi des paiements tardifs
ALTER TABLE payment_transactions
    ADD COLUMN IF NOT EXISTS gross_amount_mad NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS discount_amount_mad NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS provider_session_ref VARCHAR(120),
    ADD COLUMN IF NOT EXISTS late_payment_refund_required BOOLEAN NOT NULL DEFAULT FALSE;
