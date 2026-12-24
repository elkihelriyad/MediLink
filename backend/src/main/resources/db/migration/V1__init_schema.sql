-- =============================================================================
-- MediLink — V1 : Schema relationnel initial multi-etablissements (PostgreSQL 15)
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE clinics (
    id UUID PRIMARY KEY,
    code VARCHAR(20) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    city VARCHAR(80) NOT NULL,
    address VARCHAR(255) NOT NULL,
    phone VARCHAR(40) NOT NULL,
    email VARCHAR(180) NOT NULL,
    timezone VARCHAR(60) NOT NULL DEFAULT 'Africa/Casablanca',
    cancellation_cutoff_hours INT NOT NULL DEFAULT 24,
    late_cancellation_fee_mad NUMERIC(10, 2) NOT NULL DEFAULT 100.00,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(180) NOT NULL UNIQUE,
    phone VARCHAR(40),
    password_hash VARCHAR(255) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    cin_or_identifier VARCHAR(40),
    birth_date DATE,
    primary_role VARCHAR(40) NOT NULL,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    otp_code_hash VARCHAR(255),
    otp_expires_at TIMESTAMPTZ,
    two_factor_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    totp_secret_enc TEXT,
    notify_email BOOLEAN NOT NULL DEFAULT TRUE,
    notify_sms BOOLEAN NOT NULL DEFAULT TRUE,
    notify_web BOOLEAN NOT NULL DEFAULT TRUE,
    preferred_language VARCHAR(10) NOT NULL DEFAULT 'fr',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    erased_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE clinic_memberships (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    role_in_clinic VARCHAR(40) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_clinic_role UNIQUE (user_id, clinic_id, role_in_clinic)
);

CREATE TABLE user_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    refresh_token_hash VARCHAR(255) NOT NULL UNIQUE,
    ip_address VARCHAR(64),
    user_agent VARCHAR(300),
    device_label VARCHAR(120),
    unusual_login BOOLEAN NOT NULL DEFAULT FALSE,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMPTZ NOT NULL,
    last_active_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE dependent_profiles (
    id UUID PRIMARY KEY,
    guardian_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    birth_date DATE NOT NULL,
    gender VARCHAR(20),
    relationship VARCHAR(40) NOT NULL,
    delegated_to_email VARCHAR(180),
    delegation_active BOOLEAN NOT NULL DEFAULT TRUE,
    emancipated_user_id UUID REFERENCES users(id),
    allergies_enc TEXT,
    notes_enc TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE patient_consents (
    id UUID PRIMARY KEY,
    patient_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    consent_type VARCHAR(50) NOT NULL,
    policy_version VARCHAR(20) NOT NULL,
    granted BOOLEAN NOT NULL,
    target_clinic_id UUID REFERENCES clinics(id),
    masked_sections VARCHAR(255),
    ip_address VARCHAR(64),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE doctors (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    license_number VARCHAR(60) NOT NULL UNIQUE,
    specialty_code VARCHAR(40) NOT NULL,
    specialty_name VARCHAR(120) NOT NULL,
    biography TEXT,
    consultation_fee_mad NUMERIC(10, 2) NOT NULL,
    teleconsultation_fee_mad NUMERIC(10, 2) NOT NULL,
    teleconsultation_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    accepting_new_patients BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE medical_acts (
    id UUID PRIMARY KEY,
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    doctor_id UUID REFERENCES doctors(id) ON DELETE CASCADE,
    code VARCHAR(40) NOT NULL,
    label VARCHAR(160) NOT NULL,
    duration_minutes INT NOT NULL,
    price_mad NUMERIC(10, 2) NOT NULL,
    teleconsultation_compatible BOOLEAN NOT NULL DEFAULT TRUE,
    insurance_convention_rate NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE working_schedules (
    id UUID PRIMARY KEY,
    doctor_id UUID NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    day_of_week INT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    slot_duration_minutes INT NOT NULL DEFAULT 30,
    allowed_mode VARCHAR(20) NOT NULL DEFAULT 'BOTH',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK (end_time > start_time)
);

CREATE TABLE schedule_exceptions (
    id UUID PRIMARY KEY,
    doctor_id UUID NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    clinic_id UUID REFERENCES clinics(id) ON DELETE CASCADE,
    start_datetime TIMESTAMP NOT NULL,
    end_datetime TIMESTAMP NOT NULL,
    reason VARCHAR(200) NOT NULL,
    exception_type VARCHAR(30) NOT NULL DEFAULT 'LEAVE',
    CHECK (end_datetime > start_datetime)
);

CREATE TABLE appointments (
    id UUID PRIMARY KEY,
    doctor_id UUID NOT NULL REFERENCES doctors(id),
    clinic_id UUID NOT NULL REFERENCES clinics(id),
    patient_user_id UUID NOT NULL REFERENCES users(id),
    dependent_id UUID REFERENCES dependent_profiles(id),
    medical_act_id UUID REFERENCES medical_acts(id),
    additional_act_label VARCHAR(160),
    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP NOT NULL,
    timezone_id VARCHAR(60) NOT NULL DEFAULT 'Africa/Casablanca',
    mode VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    lock_expires_at TIMESTAMPTZ,
    fee_mad NUMERIC(10, 2) NOT NULL,
    cancellation_fee_mad NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    insurance_declared VARCHAR(80),
    patient_confirmed_attendance BOOLEAN NOT NULL DEFAULT FALSE,
    attendance_confirm_token VARCHAR(80),
    recurring_series_id UUID,
    reason VARCHAR(300),
    cancellation_reason VARCHAR(300),
    created_by_user_id UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (end_time > start_time),
    CONSTRAINT excl_doctor_overlapping_appointments
        EXCLUDE USING gist (
            doctor_id WITH =,
            tsrange(start_time, end_time, '[)') WITH &&
        )
        WHERE (status IN ('LOCKED', 'CONFIRMED', 'IN_PROGRESS'))
);

CREATE INDEX idx_appointments_clinic_start ON appointments (clinic_id, start_time);
CREATE INDEX idx_appointments_doctor_start ON appointments (doctor_id, start_time);
CREATE INDEX idx_appointments_patient_start ON appointments (patient_user_id, start_time);
CREATE INDEX idx_appointments_status_lock ON appointments (status, lock_expires_at);

CREATE TABLE waitlist_entries (
    id UUID PRIMARY KEY,
    patient_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    doctor_id UUID NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    preferred_date DATE NOT NULL,
    mode VARCHAR(20) NOT NULL DEFAULT 'VIDEO',
    priority_score INT NOT NULL DEFAULT 100,
    status VARCHAR(30) NOT NULL DEFAULT 'WAITING',
    offered_start_time TIMESTAMP,
    offered_end_time TIMESTAMP,
    offer_expires_at TIMESTAMPTZ,
    notes VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE teleconsultation_sessions (
    id UUID PRIMARY KEY,
    appointment_id UUID NOT NULL UNIQUE REFERENCES appointments(id) ON DELETE CASCADE,
    room_code VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(30) NOT NULL DEFAULT 'READY',
    patient_waiting_since TIMESTAMPTZ,
    doctor_joined_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    duration_seconds BIGINT NOT NULL DEFAULT 0,
    audio_only_fallback_used BOOLEAN NOT NULL DEFAULT FALSE,
    guest_token_hash VARCHAR(255),
    guest_label VARCHAR(100),
    guest_consented_by_patient BOOLEAN NOT NULL DEFAULT FALSE,
    guest_token_used BOOLEAN NOT NULL DEFAULT FALSE,
    incident_notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE consultation_messages (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES teleconsultation_sessions(id) ON DELETE CASCADE,
    sender_user_id UUID REFERENCES users(id),
    sender_label VARCHAR(120) NOT NULL,
    sender_role VARCHAR(40) NOT NULL,
    message_type VARCHAR(20) NOT NULL DEFAULT 'TEXT',
    content_enc TEXT NOT NULL,
    attached_document_id UUID,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE medical_records (
    id UUID PRIMARY KEY,
    patient_user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    origin_clinic_id UUID REFERENCES clinics(id),
    blood_group VARCHAR(10),
    allergies_enc TEXT,
    chronic_conditions_enc TEXT,
    surgical_history_enc TEXT,
    family_history_enc TEXT,
    ongoing_treatments_enc TEXT,
    vaccines_enc TEXT,
    last_vitals_json TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE consultation_notes (
    id UUID PRIMARY KEY,
    medical_record_id UUID NOT NULL REFERENCES medical_records(id) ON DELETE CASCADE,
    appointment_id UUID REFERENCES appointments(id),
    doctor_id UUID NOT NULL REFERENCES doctors(id),
    clinic_id UUID NOT NULL REFERENCES clinics(id),
    chief_complaint_enc TEXT NOT NULL,
    clinical_observations_enc TEXT NOT NULL,
    diagnosis_enc TEXT,
    treatment_plan_enc TEXT,
    vitals_json TEXT,
    signed_by_doctor BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE emergency_access_grants (
    id UUID PRIMARY KEY,
    patient_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    doctor_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    clinic_id UUID NOT NULL REFERENCES clinics(id),
    justification TEXT NOT NULL,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    reviewed_by_admin BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE medical_documents (
    id UUID PRIMARY KEY,
    patient_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    appointment_id UUID REFERENCES appointments(id),
    uploaded_by_user_id UUID NOT NULL REFERENCES users(id),
    clinic_id UUID REFERENCES clinics(id),
    category VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    sha256_checksum VARCHAR(64) NOT NULL,
    security_scan_status VARCHAR(40) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE medication_catalog (
    id UUID PRIMARY KEY,
    cis_code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(180) NOT NULL,
    active_substance VARCHAR(120) NOT NULL,
    allergen_family VARCHAR(80),
    form_and_dosage VARCHAR(120) NOT NULL,
    default_posology VARCHAR(200),
    interaction_substances VARCHAR(255)
);

CREATE TABLE prescriptions (
    id UUID PRIMARY KEY,
    patient_user_id UUID NOT NULL REFERENCES users(id),
    dependent_id UUID REFERENCES dependent_profiles(id),
    doctor_id UUID NOT NULL REFERENCES doctors(id),
    clinic_id UUID NOT NULL REFERENCES clinics(id),
    appointment_id UUID REFERENCES appointments(id),
    consultation_note_id UUID REFERENCES consultation_notes(id),
    version_number INT NOT NULL DEFAULT 1,
    previous_version_id UUID REFERENCES prescriptions(id),
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    general_instructions_enc TEXT,
    allergy_override_reason VARCHAR(300),
    signature_hash VARCHAR(128),
    verification_code VARCHAR(40) UNIQUE,
    signed_at TIMESTAMPTZ,
    valid_until DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE prescription_lines (
    id UUID PRIMARY KEY,
    prescription_id UUID NOT NULL REFERENCES prescriptions(id) ON DELETE CASCADE,
    line_order INT NOT NULL,
    medication_name VARCHAR(180) NOT NULL,
    active_substance VARCHAR(120),
    dosage VARCHAR(120) NOT NULL,
    posology VARCHAR(220) NOT NULL,
    administration_route VARCHAR(60) NOT NULL DEFAULT 'Voie orale',
    duration_days INT NOT NULL,
    specific_instructions VARCHAR(255)
);

CREATE TABLE invoice_sequences (
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    fiscal_year INT NOT NULL,
    last_number BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (clinic_id, fiscal_year)
);

CREATE TABLE payment_transactions (
    id UUID PRIMARY KEY,
    appointment_id UUID NOT NULL REFERENCES appointments(id),
    patient_user_id UUID NOT NULL REFERENCES users(id),
    clinic_id UUID NOT NULL REFERENCES clinics(id),
    amount_mad NUMERIC(10, 2) NOT NULL,
    refunded_amount_mad NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    currency VARCHAR(10) NOT NULL DEFAULT 'MAD',
    payment_method VARCHAR(40) NOT NULL DEFAULT 'SIMULATED_CARD',
    simulation_scenario VARCHAR(40),
    card_last4_masked VARCHAR(4),
    status VARCHAR(30) NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    invoice_number VARCHAR(50) UNIQUE,
    failure_reason VARCHAR(255),
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE notification_templates (
    id UUID PRIMARY KEY,
    clinic_id UUID REFERENCES clinics(id) ON DELETE CASCADE,
    template_code VARCHAR(60) NOT NULL,
    channel VARCHAR(20) NOT NULL,
    language VARCHAR(10) NOT NULL,
    subject_template VARCHAR(200),
    body_template TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_clinic_tpl_lang UNIQUE (clinic_id, template_code, channel, language)
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    clinic_id UUID REFERENCES clinics(id),
    appointment_id UUID REFERENCES appointments(id),
    channel VARCHAR(20) NOT NULL,
    category VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    content TEXT NOT NULL,
    action_url VARCHAR(255),
    delivery_status VARCHAR(30) NOT NULL DEFAULT 'SIMULATED_SENT',
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE audit_logs (
    id BIGSERIAL PRIMARY KEY,
    actor_user_id UUID,
    actor_email VARCHAR(180),
    actor_role VARCHAR(40),
    clinic_id UUID,
    patient_subject_id UUID,
    action VARCHAR(80) NOT NULL,
    resource_type VARCHAR(60) NOT NULL,
    resource_id VARCHAR(100),
    ip_address VARCHAR(64),
    details TEXT,
    anomaly_alert BOOLEAN NOT NULL DEFAULT FALSE,
    previous_hash VARCHAR(64) NOT NULL,
    entry_hash VARCHAR(64) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_clinic ON audit_logs (clinic_id, occurred_at DESC);
CREATE INDEX idx_audit_logs_patient ON audit_logs (patient_subject_id, occurred_at DESC);
