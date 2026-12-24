# Sécurité de MediLink

Cette revue décrit les contrôles du projet pédagogique et les points à examiner dans le code. Les thèmes reprennent notamment les risques de l’OWASP Top 10. Les résultats des tests s’appliquent aux scénarios exécutés. Toute évaluation réglementaire ou certification demande une démarche distincte.

## Contrôles applicatifs

| Domaine | Mécanisme ou point de contrôle | Référence |
|---|---|---|
| **1. Authentification** | Hachage `BCryptPasswordEncoder(11)`, activation patient par OTP à 6 chiffres expirant en 10 min, détection de nouvelle adresse IP avec alerte de sécurité. | AuthService |
| **2. Authentification multifacteur (2FA)** | 2FA obligatoire côté serveur (`SystemRole.requiresMandatory2fa()`) pour `DOCTOR`, `CLINIC_ADMIN` et `SUPER_ADMIN` via TOTP RFC 6238 (`HmacSHA1`, fenêtre ±30 s). Le jeton `2FA_CHALLENGE` ne donne accès à aucune ressource métier tant que le second facteur n'est pas validé. | TotpService, JwtAuthenticationFilter |
| **3. Autorisations (RBAC & ABAC)** | Double verrouillage `@EnableMethodSecurity` + `ClinicalAccessEvaluator` vérifiant systématiquement côté serveur le rôle, l'établissement autorisé, la relation de soin, le consentement actif ou l'accès d'urgence. Aucune sécurité ne repose sur le masquage frontend. | ClinicalAccessEvaluator |
| **4. Gestion des sessions** | Sessions persistées dans `user_sessions` (empreinte SHA-256 du refresh token, appareil, IP, date d'activité). Révocation immédiate par session (`DELETE /api/v1/auth/sessions/{id}`) vérifiée à chaque requête dans `JwtAuthenticationFilter`, et révocation globale lors d'une réinitialisation de mot de passe. | JwtAuthenticationFilter, AuthService |
| **5. Jetons JWT & OAuth2 PKCE** | Jetons d'accès courts (30 min) signés HMAC-SHA256, rotation du jeton de rafraîchissement à chaque usage (`/api/v1/auth/refresh`), et support de l'échange OAuth2 PKCE `S256` (`/api/v1/auth/pkce/authorize` & `/token`). | JwtService, AuthService |
| **6. Gestion des secrets** | Aucune clé privée ou mot de passe de production en dur : configuration externalisée par variables d'environnement (`MEDILINK_JWT_SECRET`, `MEDILINK_EHR_ENCRYPTION_KEY`, `POSTGRES_PASSWORD`), `.env` exclu par `.gitignore`, `.env.example` fourni avec valeurs factices explicites. | application.yml, .env.example |
| **7. Isolation inter-établissements** | Filtrage systématique par `authorizedClinicIds` sur les agendas, listes de personnel, transactions et journaux d'audit ; refus `HTTP 403` + trace d'anomalie sur toute lecture inter-cliniques sans consentement patient (`REC2`). | MediLinkFullIntegrationAndConcurrencyTest |
| **8. Contrôle d'accès aux ressources médicales (IDOR)** | Protection contre les accès directs par UUID (`RG2`) : une secrétaire ou un administrateur appelant `/api/v1/ehr/patients/{uuid}` ou `/api/v1/prescriptions` reçoit `403 FORBIDDEN` et déclenche une alerte d'audit (`anomaly_alert = true`). | ClinicalAccessEvaluator |
| **9. Injections SQL** | Requêtes paramétrées via Spring Data JPA / JPQL (`:param`) et `JdbcTemplate` à paramètres liés (`?`). | Spring Data JPA, JdbcTemplate |
| **10. Cross-Site Scripting (XSS)** | Échappement natif React JSX (aucun `dangerouslySetInnerHTML`), en-têtes HTTP de sécurité `X-Content-Type-Options: nosniff` et `X-Frame-Options: DENY`. | React, SecurityConfig |
| **11. CSRF & CORS** | Architecture API stateless par en-tête `Authorization: Bearer` et politique CORS restreinte aux origines déclarées (`medilink.security.allowed-origins`). | SecurityConfig |
| **12. Validation des entrées** | Validation déclarative Jakarta Bean Validation (`@Valid`, `@NotBlank`, `@Email`, `@Size`, `@Min`) + gestionnaire global homogène `GlobalExceptionHandler` sans fuite de pile d'exécution (`stacktrace`). | GlobalExceptionHandler |
| **13. Téléversement sécurisé de fichiers** | Taille bornée à 10 Mo, vérification stricte des signatures binaires (*magic bytes* `%PDF`, `\x89PNG`, `\xFF\xD8\xFF`), renommage par UUID hors racine web publique, protection contre la traversée de répertoire (`normalize().startsWith(storageRoot)`), empreinte SHA-256 et téléchargement authentifié. Résultat enregistré `SIGNATURE_MIME_VERIFIEE_SANS_MOTEUR_AV`. | EhrAndPrescriptionService |
| **14. Limitation de débit (Rate Limiting)** | Filtre `RateLimitFilter` protégeant les endpoints sensibles d'authentification et de vérification OTP/2FA (`HTTP 429 Too Many Requests`). | RateLimitFilter |
| **15. Protection des données médicales au repos** | Chiffrement applicatif symétrique **AES-256-GCM** avec vecteur d'initialisation aléatoire de 12 octets par écriture (`CryptoService` + `EncryptedStringConverter`) sur allergies, antécédents, traitements, notes cliniques, messages de chat et secrets TOTP. Le test d’intégration examine la valeur des allergies en base (`ENCv1:...`). | CryptoService, EncryptedStringConverter |
| **16. Protection bancaire** | Aucune donnée bancaire réelle collectée ; rejet actif côté serveur (`REAL_CARD_DATA_FORBIDDEN`) si un champ contient une suite de ≥ 12 chiffres assimilable à un PAN ; idempotence garantie par `idempotency_key` unique. | BillingAndNotificationService |
| **17. Journalisation & chaîne d’audit** | Chaînage cryptographique SHA-256 séquentiel (`previous_hash` → `entry_hash`) vérifiable à la demande via `/api/v1/admin/audit/verify-chain` et consultable par le patient (`/api/v1/patients/me/audit-trail`). | AuditService |
| **18. Consentements & Droits Loi 09-08 / RGPD** | Consentement explicite versionné à l'inscription, partage inter-cliniques révocable avec masquage granulaire de rubriques, export JSON structuré (`/export`) et droit à l'effacement par anonymisation (`/erasure`). | IdentityAndPrivacyService |
| **19. Accès d'urgence (« Bris de glace »)** | Réservé au rôle `DOCTOR`, justification obligatoire ≥ 15 caractères, expiration automatique après 4 heures, alerte d'audit critique et notification immédiate de l'administrateur de clinique et du patient. | EmergencyAccessGrant |
| **20. Intégrité transactionnelle & Concurrence** | Verrou consultatif PostgreSQL `pg_advisory_xact_lock` combiné à la contrainte d'exclusion GiST `excl_doctor_overlapping_appointments` pour le contrôle des chevauchements. Le test de concurrence attend 50 réservations et 450 conflits sur 500 demandes. | MediLinkFullIntegrationAndConcurrencyTest |

---

## Périmètre de la démonstration

Les identifiants et clés d’exemple sont publics. Les tests utilisent des données fictives. La signature des ordonnances, les paiements et les SMS relèvent de la démonstration. Le contrôle de format des pièces jointes ne comprend pas d’analyse antivirus.

Pour étudier un déploiement réel, prévoir une revue indépendante des droits d’accès et des obligations de protection des données, une gestion dédiée des clés, le chiffrement des connexions, la gestion des certificats et des tests de restauration. Le client WebRTC utilise actuellement STUN seul. La configuration du relais TURN reste à intégrer et à tester sur des réseaux distincts.
