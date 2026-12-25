# SECURITY_AUDIT_OWASP.md — Audit de Cybersécurité & Conformité (MediLink)

Ce document consigne l'audit technique des contrôles de sécurité réellement implémentés dans **MediLink** au regard du référentiel **OWASP Top 10**, de la **loi marocaine 09-08** relative à la protection des personnes physiques à l'égard du traitement des données à caractère personnel et des bonnes pratiques **RGPD**, ainsi que les conditions requises avant toute exploitation clinique réelle.

---

## 1. Synthèse des 20 points de contrôle OWASP vérifiés

| Domaine audité | Mécanisme implémenté dans le code | Statut & Preuve |
|---|---|---|
| **1. Authentification** | Hachage `BCryptPasswordEncoder(11)`, activation patient par OTP à 6 chiffres expirant en 10 min, détection de nouvelle adresse IP avec alerte de sécurité. | Opérationnel (`AuthService`, tests JUnit) |
| **2. Authentification multifacteur (2FA)** | 2FA obligatoire côté serveur (`SystemRole.requiresMandatory2fa()`) pour `DOCTOR`, `CLINIC_ADMIN` et `SUPER_ADMIN` via TOTP RFC 6238 (`HmacSHA1`, fenêtre ±30 s). Le jeton `2FA_CHALLENGE` ne donne accès à aucune ressource métier tant que le second facteur n'est pas validé. | Opérationnel (`TotpService`, `JwtAuthenticationFilter`) |
| **3. Autorisations (RBAC & ABAC)** | Double verrouillage `@EnableMethodSecurity` + `ClinicalAccessEvaluator` vérifiant systématiquement côté serveur le rôle, l'établissement autorisé, la relation de soin, le consentement actif ou l'accès d'urgence. Aucune sécurité ne repose sur le masquage frontend. | Opérationnel (tests 403 Secrétaire/Admin/Médecin externe) |
| **4. Gestion des sessions** | Sessions persistées dans `user_sessions` (empreinte SHA-256 du refresh token, appareil, IP, date d'activité). Révocation immédiate par session (`DELETE /api/v1/auth/sessions/{id}`) vérifiée à chaque requête dans `JwtAuthenticationFilter`, et révocation globale lors d'une réinitialisation de mot de passe. | Opérationnel |
| **5. Jetons JWT & OAuth2 PKCE** | Jetons d'accès courts (30 min) signés HMAC-SHA256, rotation du jeton de rafraîchissement à chaque usage (`/api/v1/auth/refresh`), et support de l'échange OAuth2 PKCE `S256` (`/api/v1/auth/pkce/authorize` & `/token`). | Opérationnel (`UnitSecurityAndDomainTest`, E2E API) |
| **6. Gestion des secrets** | Aucune clé privée ou mot de passe de production en dur : configuration externalisée par variables d'environnement (`MEDILINK_JWT_SECRET`, `MEDILINK_EHR_ENCRYPTION_KEY`, `POSTGRES_PASSWORD`), `.env` exclu par `.gitignore`, `.env.example` fourni avec valeurs factices explicites. | Opérationnel |
| **7. Isolation inter-établissements** | Filtrage systématique par `authorizedClinicIds` sur les agendas, listes de personnel, transactions et journaux d'audit ; refus `HTTP 403` + trace d'anomalie sur toute lecture inter-cliniques sans consentement patient (`REC2`). | Opérationnel (`MediLinkFullIntegrationAndConcurrencyTest`) |
| **8. Contrôle d'accès aux ressources médicales (IDOR)** | Protection contre les accès directs par UUID (`RG2`) : une secrétaire ou un administrateur appelant `/api/v1/ehr/patients/{uuid}` ou `/api/v1/prescriptions` reçoit `403 FORBIDDEN` et déclenche une alerte d'audit (`anomaly_alert = true`). | Opérationnel |
| **9. Injections SQL** | Requêtes paramétrées exclusivement via Spring Data JPA / JPQL (`:param`) et `JdbcTemplate` à paramètres liés (`?`). Zéro concaténation SQL dynamique. | Opérationnel |
| **10. Cross-Site Scripting (XSS)** | Échappement natif React JSX (aucun `dangerouslySetInnerHTML`), en-têtes HTTP de sécurité `X-Content-Type-Options: nosniff` et `X-Frame-Options: DENY`. | Opérationnel |
| **11. CSRF & CORS** | Architecture API stateless par en-tête `Authorization: Bearer` (non vulnérable au CSRF par cookie automatique) et politique CORS restreinte aux origines déclarées (`medilink.security.allowed-origins`). | Opérationnel (`SecurityConfig`) |
| **12. Validation des entrées** | Validation déclarative Jakarta Bean Validation (`@Valid`, `@NotBlank`, `@Email`, `@Size`, `@Min`) + gestionnaire global homogène `GlobalExceptionHandler` sans fuite de pile d'exécution (`stacktrace`). | Opérationnel |
| **13. Téléversement sécurisé de fichiers** | Taille bornée à 10 Mo, vérification stricte des signatures binaires (*magic bytes* `%PDF`, `\x89PNG`, `\xFF\xD8\xFF`), renommage par UUID hors racine web publique, protection contre la traversée de répertoire (`normalize().startsWith(storageRoot)`), empreinte SHA-256 et téléchargement authentifié. Statut honnête `SIGNATURE_MIME_VERIFIEE_SANS_MOTEUR_AV`. | Opérationnel (`EhrAndPrescriptionService`) |
| **14. Limitation de débit (Rate Limiting)** | Filtre `RateLimitFilter` protégeant les endpoints sensibles d'authentification et de vérification OTP/2FA (`HTTP 429 Too Many Requests`). | Opérationnel |
| **15. Protection des données médicales au repos** | Chiffrement applicatif symétrique **AES-256-GCM** avec vecteur d'initialisation aléatoire de 12 octets par écriture (`CryptoService` + `EncryptedStringConverter`) sur allergies, antécédents, traitements, notes cliniques, messages de chat et secrets TOTP. Vérifié directement en SQL brut (`ENCv1:...`). | Opérationnel |
| **16. Protection bancaire** | Aucune donnée bancaire réelle collectée ; rejet actif côté serveur (`REAL_CARD_DATA_FORBIDDEN`) si un champ contient une suite de ≥ 12 chiffres assimilable à un PAN ; idempotence garantie par `idempotency_key` unique. | Opérationnel |
| **17. Journalisation & Chaîne d'audit infalsifiable** | Chaînage cryptographique SHA-256 séquentiel (`previous_hash` → `entry_hash`) vérifiable à la demande via `/api/v1/admin/audit/verify-chain` et consultable par le patient (`/api/v1/patients/me/audit-trail`). | Opérationnel (`AuditService`) |
| **18. Consentements & Droits Loi 09-08 / RGPD** | Consentement explicite versionné à l'inscription, partage inter-cliniques révocable avec masquage granulaire de rubriques, export JSON structuré (`/export`) et droit à l'effacement par anonymisation (`/erasure`). | Opérationnel |
| **19. Accès d'urgence (« Bris de glace »)** | Réservé au rôle `DOCTOR`, justification obligatoire ≥ 15 caractères, expiration automatique après 4 heures, alerte d'audit critique et notification immédiate de l'administrateur de clinique et du patient. | Opérationnel |
| **20. Intégrité transactionnelle & Concurrence** | Verrou consultatif PostgreSQL `pg_advisory_xact_lock` combiné à la contrainte d'exclusion GiST `excl_doctor_overlapping_appointments` garantissant zéro double réservation sous 500 requêtes simultanées. | Opérationnel (`REC1`) |

---

## 2. Limites connues et prérequis avant mise en production réelle

Conformément aux règles d'honnêteté d'ingénierie, **MediLink est un livrable académique et n'est ni certifié dispositif médical, ni autorisé en l'état à héberger de véritables dossiers patients** sans les compléments d'infrastructure suivants :

1. **Déclaration CNDP (Loi 09-08)** : Toute exploitation réelle au Maroc requiert une autorisation préalable auprès de la Commission Nationale de contrôle de la protection des Données à caractère Personnel (CNDP) et un hébergement HDS / souverain agréé.
2. **Gestion matérielle des clés (KMS / HSM)** : Remplacer la clé `MEDILINK_EHR_ENCRYPTION_KEY` passée par variable d'environnement par un coffre-fort matériel (HashiCorp Vault / AWS KMS / HSM) avec rotation périodique des clés d'enveloppe (DEK/KEK).
3. **Signature électronique qualifiée** : La signature SHA-256 des ordonnances implémentée dans MediLink est une signature cryptographique applicative de démonstration ; en production, elle doit s'appuyer sur un certificat qualifié individuel de professionnel de santé (ex. Barid eSign / PKI nationale).
4. **Analyse antivirus temps réel** : Connecter le téléversement de documents médicaux à un démon ClamAV conteneurisé (`clamd` ICAP/TCP) avant mise à disposition du fichier.
5. **Terminaison TLS 1.3 & TURN TLS (`turns:`)** : Placer un reverse-proxy TLS 1.3 (Nginx / Traefik avec certificats valides) devant l'API, le WebSocket (`wss:`) et le relais Coturn (`turns:` sur port `5349` avec identifiants éphémères HMAC `use-auth-secret`).
6. **Prestataire de paiement certifié PCI-DSS** : Remplacer le module de paiement simulé par une redirection hébergée ou iframe certifiée PCI-DSS (CMI Maroc / Stripe Elements) afin qu'aucun flux monétique ne transite par le backend clinique.
