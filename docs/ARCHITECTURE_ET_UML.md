# Architecture et modélisation de MediLink

Les diagrammes présentent les cinq rôles de l’application, les parcours de réservation et de téléconsultation et les principales relations entre les données.

## Partie I — Analyse fonctionnelle détaillée

### 1. Matrice des permissions par rôle (RBAC + Contexte d'établissement)

| Capacité métier | Patient | Médecin | Secrétaire | Admin Clinique | Super-Admin |
|---|:---:|:---:|:---:|:---:|:---:|
| Rechercher un praticien / créneau public | Oui | Oui | Oui | Oui | Oui |
| Réserver / annuler / payer pour soi ou un proche mineur | Oui | — | Création/Encaissement guichet (sa clinique) | — | — |
| Gérer ses plages horaires récurrentes & congés | — | Ses plages | Lecture (sa clinique) | Plages de sa clinique | Lecture globale |
| Rejoindre une salle de téléconsultation WebRTC | Ses RDV vidéo | Ses RDV vidéo | — | — | — |
| Lire / rédiger le dossier médical et les notes cliniques | Lecture de son dossier + proches | Patients en relation de soin ou consentement / bris de glace | **INTERDIT (RG2)** | **INTERDIT** | **INTERDIT** |
| Émettre, signer ou amender (version `v+1`) une ordonnance | Lecture & téléchargement PDF | Oui (ses consultations) | **INTERDIT** | **INTERDIT** | **INTERDIT** |
| Gérer les consentements inter-cliniques & rubriques masquées | Oui | Lecture périmètre autorisé | — | — | — |
| Consulter le journal d'audit chaîné | Accès concernant son dossier | — | — | Événements de sa clinique | Audit global & intégrité SHA-256 |
| Gérer le personnel, les actes, les tarifs et modèles FR/AR/EN | — | — | — | Sa clinique uniquement | Toutes les cliniques |
| Créer / activer un établissement du réseau | — | — | — | — | Oui |

### 2. Scénarios nominaux et alternatifs clés

1. **Réservation et paiement sous verrou temporaire (B3, E1, RG1, RG5)**
   - *Nominal* : Le patient sélectionne un créneau libre → le serveur pose un verrou transactionnel de 5 minutes (`LOCKED`, `lock_expires_at = now + 5 min`) en vérifiant l'absence de conflit du médecin sur toutes les cliniques du réseau → le patient valide le paiement simulé en MAD → le rendez-vous passe à `CONFIRMED`, une facture séquentielle `FAC-{CODE}-{ANNEE}-{SEQ}` est générée et une notification est émise.
   - *Alternatif A (Conflit concurrent)* : Deux patients demandent le même créneau à la même milliseconde → un seul obtient le verrou, le second reçoit `HTTP 409 Conflict` avec proposition immédiate des créneaux voisins ou de la liste d'attente.
   - *Alternatif B (Expiration 5 min / Échec paiement)* : Le paiement échoue ou le délai de 5 minutes expire → le planificateur bascule le rendez-vous en `EXPIRED`, libère immédiatement le créneau et déclenche la recherche en liste d'attente (`WaitlistOffer` valable 10 minutes).

2. **Accès au dossier médical inter-établissements (D1, D2, D6, D7, RG6)**
   - *Nominal* : Le médecin dispose d'un rendez-vous actif avec le patient dans la clinique A ou d'un consentement explicite de partage accordé par le patient → lecture autorisée (hors rubriques masquées par le patient) et journalisée dans `audit_logs`.
   - *Alternatif (Urgence vitale — « Bris de glace »)* : Patient inconscient pris en charge dans la clinique B sans consentement préalable → le médecin invoque l'accès d'urgence avec motif médical obligatoire → accès accordé pour une durée bornée (4 heures), écriture immédiate d'un maillon d'audit critique (`anomaly_alert = true`) et notification instantanée de l'administrateur de clinique et du patient.

3. **Cycle de vie d'une ordonnance électronique (D3, D4, RG4)**
   - *Nominal* : Pendant ou après la consultation, le médecin ajoute des lignes de prescription → le moteur vérifie les allergies du patient et les interactions connues → le médecin signe électroniquement → calcul de l'empreinte SHA-256, génération du code de vérification publique et figeage (`SIGNED`, immuable).
   - *Alternatif (Correction post-signature)* : Toute modification directe est rejetée (`HTTP 409`) ; l'action « Amender » crée une nouvelle version `version = n + 1` référençant l'ordonnance parente, marque la précédente comme `SUPERSEDED` et journalise l'opération.

---

## Partie II — Conception logicielle et Diagrammes UML

### 1. Diagramme de cas d'utilisation

```mermaid
flowchart LR
  P["Patient"]
  M["Médecin"]
  S["Secrétaire"]
  AC["Admin Clinique"]
  SA["Super-Admin"]

  subgraph Portail["MediLink — Cas d'utilisation principaux"]
    UC1["S'inscrire (OTP), gérer 2FA & proches mineurs"]
    UC2["Rechercher créneau & réserver (verrou 5 min)"]
    UC3["Payer en MAD & télécharger facture PDF"]
    UC4["Gérer plages horaires & agenda"]
    UC5["Conduire une téléconsultation WebRTC + Chat"]
    UC6["Consulter / rédiger dossier médical & consentements"]
    UC7["Prescrire, vérifier allergies & signer ordonnance QR"]
    UC8["Accueillir patients, gérer RDV & liste d'attente"]
    UC9["Paramétrer tarifs, personnel, modèles FR/AR/EN & KPIs"]
    UC10["Administrer le réseau multi-cliniques & auditer la chaîne SHA-256"]
  end

  P --> UC1
  P --> UC2
  P --> UC3
  P --> UC5
  P --> UC6
  P --> UC7

  M --> UC1
  M --> UC4
  M --> UC5
  M --> UC6
  M --> UC7

  S --> UC2
  S --> UC3
  S --> UC8

  AC --> UC1
  AC --> UC9
  AC --> UC10

  SA --> UC1
  SA --> UC10
```

### 2. Diagramme de classes du domaine

```mermaid
classDiagram
  class Clinic {
    +UUID id
    +String code
    +String name
    +String city
    +String timezone
    +int cancellationCutoffHours
    +BigDecimal lateCancellationFeeMad
  }

  class UserAccount {
    +UUID id
    +String email
    +String phone
    +String passwordHash
    +SystemRole primaryRole
    +boolean twoFactorEnabled
    +String totpSecretEncrypted
    +boolean active
  }

  class ClinicMembership {
    +UUID id
    +ClinicRole role
    +boolean active
  }

  class DependentProfile {
    +UUID id
    +String firstName
    +String lastName
    +LocalDate birthDate
    +String relationship
    +boolean delegationActive
  }

  class DoctorProfile {
    +UUID id
    +String licenseNumber
    +String specialtyCode
    +String specialtyName
    +BigDecimal defaultFeeMad
    +boolean teleconsultationEnabled
  }

  class WorkingSchedule {
    +UUID id
    +DayOfWeek dayOfWeek
    +LocalTime startTime
    +LocalTime endTime
    +int slotDurationMinutes
    +AppointmentMode allowedMode
  }

  class Appointment {
    +UUID id
    +LocalDateTime startTime
    +LocalDateTime endTime
    +AppointmentMode mode
    +AppointmentStatus status
    +Instant lockExpiresAt
    +BigDecimal feeMad
    +String reason
  }

  class TeleconsultationSession {
    +UUID id
    +String roomCode
    +TeleconsultationStatus status
    +Instant patientJoinedWaitingAt
    +Instant callStartedAt
    +Instant callEndedAt
    +Long durationSeconds
  }

  class MedicalRecord {
    +UUID id
    +String bloodGroup
    +String allergiesEncrypted
    +String chronicConditionsEncrypted
    +String ongoingTreatmentsEncrypted
    +String vaccinesEncrypted
  }

  class ConsultationNote {
    +UUID id
    +String chiefComplaintEncrypted
    +String clinicalObservationsEncrypted
    +String diagnosisEncrypted
    +String vitalSignsJson
    +Instant createdAt
  }

  class Prescription {
    +UUID id
    +int versionNumber
    +PrescriptionStatus status
    +String signatureHash
    +String verificationCode
    +Instant signedAt
  }

  class PaymentTransaction {
    +UUID id
    +BigDecimal amountMad
    +String currency
    +PaymentStatus status
    +String idempotencyKey
    +String invoiceNumber
  }

  class AuditLog {
    +Long id
    +UUID actorId
    +String action
    +String resourceType
    +String resourceId
    +String previousHash
    +String entryHash
    +boolean anomalyAlert
    +Instant occurredAt
  }

  Clinic "1" -- "*" ClinicMembership
  UserAccount "1" -- "*" ClinicMembership
  UserAccount "1" -- "*" DependentProfile : représentant légal
  UserAccount "1" -- "0..1" DoctorProfile
  DoctorProfile "1" -- "*" WorkingSchedule
  Clinic "1" -- "*" WorkingSchedule
  DoctorProfile "1" -- "*" Appointment
  Clinic "1" -- "*" Appointment
  UserAccount "1" -- "*" Appointment : patient
  Appointment "1" -- "0..1" TeleconsultationSession
  UserAccount "1" -- "0..1" MedicalRecord
  MedicalRecord "1" -- "*" ConsultationNote
  Appointment "1" -- "0..1" ConsultationNote
  ConsultationNote "1" -- "*" Prescription
  Prescription "0..1" -- "0..1" Prescription : previousVersion
  Appointment "1" -- "*" PaymentTransaction
```

### 3. Diagramme de séquence — Réservation atomique, verrou 5 min et paiement MAD

```mermaid
sequenceDiagram
  actor Patient
  participant SPA as Frontend React
  participant API as BookingController / Service
  participant DB as PostgreSQL 15
  participant Pay as BillingService (Simulé MAD)

  Patient->>SPA: Sélectionne créneau 10:30 (Vidéo)
  SPA->>API: POST /api/v1/appointments/lock
  API->>DB: BEGIN TRANSACTION (verrouillage médecin sur plage [10:30, 11:00))
  DB-->>API: Vérifie 0 chevauchement toutes cliniques confondues (RG1)
  API->>DB: INSERT appointment (status=LOCKED, lock_expires_at=+5min)
  DB-->>API: COMMIT OK
  API-->>SPA: 201 Created (appointmentId, lockExpiresAt, feeMad=300.00)

  Patient->>SPA: Valide paiement démo MAD (clé d'idempotence)
  SPA->>Pay: POST /api/v1/payments/checkout
  Pay->>DB: Vérifie status==LOCKED et now < lock_expires_at
  Pay->>DB: Incrémente séquence facture clinique + UPDATE appointment status=CONFIRMED
  Pay->>DB: INSERT payment_transaction (PAID) + audit_log chaîné
  DB-->>Pay: COMMIT OK
  Pay-->>SPA: 200 OK (invoiceNumber=FAC-SAF-2026-0001, receiptUrl)
```

### 4. Diagramme de séquence — Téléconsultation WebRTC & Signalisation WebSocket

```mermaid
sequenceDiagram
  actor Patient
  actor Medecin
  participant WS as Spring WebSocket (/ws/teleconsultation)
  participant STUN as Serveur STUN
  Patient->>WS: Connexion à la salle
  WS-->>Patient: ROOM_READY
  Medecin->>WS: Connexion à la salle
  WS-->>Patient: PEER_JOINED
  Patient->>WS: SDP_OFFER
  WS-->>Medecin: SDP_OFFER
  Medecin->>WS: SDP_ANSWER
  WS-->>Patient: SDP_ANSWER
  Patient->>STUN: Recherche de candidats ICE
  Medecin->>STUN: Recherche de candidats ICE
  Patient->>WS: ICE_CANDIDATE
  WS-->>Medecin: ICE_CANDIDATE
  Medecin->>WS: ICE_CANDIDATE
  WS-->>Patient: ICE_CANDIDATE
  Patient->>Medecin: Flux audio et vidéo WebRTC
  Medecin->>Patient: Flux audio et vidéo WebRTC
```

### 5. Diagrammes d'états (Rendez-vous & Ordonnance)

```mermaid
stateDiagram-v2
  [*] --> LOCKED : Réservation (verrou 5 min)
  LOCKED --> CONFIRMED : Paiement validé / Confirmation guichet
  LOCKED --> EXPIRED : Délai 5 min dépassé ou abandon (libère créneau -> Liste d'attente)
  CONFIRMED --> IN_PROGRESS : Entrée en consultation / Téléconsultation ouverte
  CONFIRMED --> CANCELLED : Annulation patient/clinique (frais si < 24h)
  CONFIRMED --> NO_SHOW : Absence constatée
  IN_PROGRESS --> COMPLETED : Clôture consultation
  EXPIRED --> [*]
  CANCELLED --> [*]
  COMPLETED --> [*]
```

```mermaid
stateDiagram-v2
  [*] --> DRAFT : Création par le médecin (vérification allergies/interactions)
  DRAFT --> SIGNED : Signature électronique + empreinte SHA-256 + QR public
  SIGNED --> SUPERSEDED : Amendement (crée une nouvelle instance DRAFT/SIGNED v+1 liée)
  SIGNED --> [*]
```

### 6. Diagramme d'activité — Libération des verrous et Liste d'attente intelligente

```mermaid
flowchart TD
  A["Tâche planifiée / Annulation d'un RDV"] --> B{"Créneau libéré ?"}
  B -- Non --> Z["Fin du cycle"]
  B -- Oui --> C["Rechercher demandes actives en liste d'attente (même médecin/spécialité/jour)"]
  C --> D{"Candidat en attente ?"}
  D -- Non --> E["Créneau immédiatement disponible à la recherche publique"]
  D -- Oui --> F["Poser offre prioritaire 10 min (OFFERED) + Notifier le patient"]
  F --> G{"Acceptée dans les 10 min ?"}
  G -- Oui --> H["Créer RDV (LOCKED 5 min pour paiement ou CONFIRMED)"]
  G -- Non --> I["Marquer offre expirée et proposer au candidat suivant"]
```

### 7. Diagrammes de composants et de déploiement

```mermaid
flowchart TB
  subgraph Client["Navigateur / PWA (Desktop, Tablette, Mobile)"]
    UI["SPA React 18 + TypeScript + Tailwind (La houle de Safi)"]
    RTC["Moteur WebRTC (RTCPeerConnection + Pré-test média)"]
  end

  subgraph Backend["Monolithe Modulaire Spring Boot 3.4 (Java 25)"]
    SEC["Security & RBAC Filter (JWT, 2FA TOTP, Isolation Clinique)"]
    MOD_ID["Module Identity & Dependents"]
    MOD_SCH["Module Scheduling, Booking & Waitlist"]
    MOD_TELE["Module Teleconsultation & WebSocket Hub"]
    MOD_EHR["Module EHR (AES-256-GCM) & Prescriptions (PDF/QR)"]
    MOD_BILL["Module Billing (MAD, Factures séquentielles) & Notifications"]
    MOD_AUD["Module Chaîne d'Audit SHA-256"]
  end

  subgraph Infra["Infrastructure Docker Compose"]
    PG[("PostgreSQL 15 + Flyway")]
    RD[("Redis 7 (Cache & Verrous)")]
    FS[("Stockage Fichiers Isolé / S3-compatible")]
    COTURN["Coturn 4.6 (STUN)"]
    MAIL["Mailpit (Capture SMTP Démo)"]
  end

  UI <-->|"REST JSON /api/v1 + WebSocket"| SEC
  RTC <-->|"STUN"| COTURN
  SEC --> MOD_ID & MOD_SCH & MOD_TELE & MOD_EHR & MOD_BILL
  MOD_ID & MOD_SCH & MOD_TELE & MOD_EHR & MOD_BILL --> MOD_AUD
  Backend --> PG & RD & FS & MAIL
```

---

## Partie III — Modèle relationnel PostgreSQL et Contrats API

### 1. Tables principales et garanties d'intégrité (Migrations Flyway `V1` et `V2`)
La [migration V1](../backend/src/main/resources/db/migration/V1__init_schema.sql) définit 26 tables applicatives. La [migration V2](../backend/src/main/resources/db/migration/V2__reference_medications_and_templates.sql) ajoute le catalogue de médicaments et les modèles de notification.

| Domaine | Tables |
|---|---|
| Établissements et comptes | `clinics`, `users`, `clinic_memberships`, `user_sessions` |
| Proches et consentements | `dependent_profiles`, `patient_consents` |
| Praticiens et disponibilités | `doctors`, `medical_acts`, `working_schedules`, `schedule_exceptions` |
| Réservations | `appointments`, `waitlist_entries` |
| Téléconsultation | `teleconsultation_sessions`, `consultation_messages` |
| Dossier médical | `medical_records`, `consultation_notes`, `emergency_access_grants`, `medical_documents` |
| Ordonnances | `medication_catalog`, `prescriptions`, `prescription_lines` |
| Facturation | `invoice_sequences`, `payment_transactions` |
| Notifications | `notification_templates`, `notifications` |
| Traçabilité | `audit_logs` |

La contrainte `excl_doctor_overlapping_appointments` compare le praticien et l’intervalle du rendez-vous. Elle s’applique aux statuts définis dans la migration, toutes cliniques confondues. Les bornes `[)` permettent à un rendez-vous de commencer à l’heure exacte où le précédent se termine.

### 2. Contrats d'API REST (`/api/v1`) et Temps Réel
- `/api/v1/public/**` : liste des cliniques, spécialités, recherche de praticiens et créneaux disponibles, vérification publique d'ordonnance par QR code (`/api/v1/public/prescriptions/verify/{code}`).
- `/api/v1/auth/**` : `register`, `verify-otp`, `login`, `verify-2fa`, `refresh`, `logout`, `sessions`, `sessions/{id}` (révocation), `password-recovery`.
- `/api/v1/patients/me/**` : profil, proches mineurs (`/dependents`), consentements (`/consents`), export RGPD (`/export`), droit à l'effacement (`/erasure`).
- `/api/v1/doctors/{doctorId}/schedules` & `/api/v1/appointments/**` : plages médecins, calendrier, verrouillage/réservation (`POST /appointments`), reprogrammation (`PATCH /appointments/{id}/reschedule`), annulation avec calcul de frais (`POST /appointments/{id}/cancel`), confirmation de présence en un clic, liste d'attente (`/api/v1/waitlist/**`).
- `/api/v1/teleconsultations/**` & WebSocket `/ws/teleconsultation` : salle d'attente, admission, échange SDP/ICE, chat temps réel, bascule audio seul, invitation tiers, clôture.
- `/api/v1/ehr/**` & `/api/v1/prescriptions/**` & `/api/v1/documents/**` : lecture/mise à jour du dossier chiffré, notes de consultation, accès d'urgence « bris de glace », création/vérification/signature/amendement d'ordonnance et téléchargement PDF protégé.
- `/api/v1/payments/**` & `/api/v1/notifications/**` : checkout simulé idempotent en MAD, remboursement, téléchargement facture/reçu PDF, centre de notifications et modèles multilingues.
- `/api/v1/admin/**` : statistiques réelles par clinique, gestion personnel/actes/tarifs, création d'établissements (Super-Admin), consultation et vérification cryptographique du journal d'audit (`/api/v1/admin/audit/verify-chain`).
