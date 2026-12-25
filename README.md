# MediLink — La santé en réseau.

**Plateforme multi-établissements de gestion de cliniques, de prise de rendez-vous atomique et de téléconsultation médicale sécurisée**

> Projet académique d'ingénierie logicielle — **École Nationale des Sciences Appliquées de Safi** (Université Cadi Ayyad)  
> Filière : **Génie Informatique et Intelligence Artificielle** — Module : **PROGRAMMATION JAVA AVANCÉE**

---

## 1. Présentation et objectifs

**MediLink** répond aux défis opérationnels et réglementaires d'un groupement de cliniques privées et de cabinets médicaux partenaires au Maroc : saturation des standards téléphoniques, taux élevé de rendez-vous non honorés, chevauchements d'agendas lorsqu'un spécialiste consulte dans plusieurs villes, dispersion des dossiers patients et absence de téléconsultation intégrée.

Objectifs d'ingénierie atteints et vérifiés expérimentalement :
- **Zéro double réservation sous haute concurrence** : verrou transactionnel PostgreSQL (`pg_advisory_xact_lock`) couplé à une contrainte d'exclusion spatio-temporelle GiST (`btree_gist`) empêchant tout chevauchement horaire pour un même médecin à travers tout le réseau de cliniques (**500 réservations simultanées sur 50 créneaux → exactement 50 rendez-vous créés et 0 doublon**).
- **Maintien temporaire et réattribution intelligente** : verrouillage de **5 minutes** pendant le règlement, rappels automatisés multilingues (FR, AR, EN) avec confirmation de présence en un clic, et proposition automatique pendant **10 minutes** au premier inscrit en liste d'attente lors d'une annulation.
- **Confidentialité médicale (Loi marocaine 09-08 & principes RGPD)** : chiffrement applicatif au repos **AES-256-GCM** à vecteur d'initialisation aléatoire (`ENCv1:`), cloisonnement strict interdisant tout accès médical au secrétariat et aux administrateurs (`HTTP 403`), partage inter-établissements sous consentement granulaire avec masquage de rubriques, procédure d'urgence motivée (« bris de glace » de 4 h) et journal d'audit chaîné par empreintes **SHA-256**.
- **Téléconsultation WebRTC résiliente** : pré-diagnostic matériel et réseau, salle d'attente virtuelle temps réel, signalisation WebSocket SDP/ICE avec relais STUN/TURN **Coturn**, messagerie chiffrée, invitation d'un tiers autorisé par jeton unique, bascule instantanée en mode **audio seul** et absence totale d'enregistrement vidéo.
- **Ordonnances numériques et facturation MAD** : détection temps réel des allergies connues du patient, ordonnances PDF signées immuables (`v1` → `v2`) vérifiables publiquement par **QR code**, et règlement simulé idempotent en dirhams marocains (**MAD**) émettant des factures PDF séquentielles sans rupture de numérotation (`FAC-{CODE}-{YEAR}-{SEQ}`).

---

## 2. Aperçu visuel de l'application (captures authentiques)

Direction artistique **« La houle de Safi »** (`#101E38` Bleu nuit, `#184EC1` Bleu cobalt, `#11398C` Bleu profond, `#EDF4FC` Bleu brume, `#FFFFFF` Blanc, `#405574` Ardoise — typographies *Rethink Sans*, *Onest* et *JetBrains Mono*).

### Accueil public éditorial
![Page d'accueil MediLink](docs/screenshots/01-accueil.png)

### Téléconsultation vidéo active (WebRTC, 2 participants)
![Téléconsultation vidéo active entre deux participants](docs/screenshots/03-teleconsultation-active.png)

### Agenda hebdomadaire & Dossier médical partagé
| Agenda médical hebdomadaire | Dossier médical partagé (AES-256-GCM) |
|---|---|
| ![Agenda médical hebdomadaire rempli](docs/screenshots/02-agenda-hebdomadaire.png) | ![Dossier médical partagé](docs/screenshots/04-dossier-medical.png) |

### Ordonnance électronique QR & Tableau de bord administrateur
| Ordonnance électronique signée avec QR code | Tableau de bord administrateur (statistiques & audit) |
|---|---|
| ![Ordonnance électronique signée avec QR code](docs/screenshots/05-ordonnance-qr.png) | ![Tableau de bord administrateur avec statistiques](docs/screenshots/06-dashboard-admin.png) |

---

## 3. Fonctionnalités réelles par rôle

1. **Patient (`/patient`)** : inscription avec OTP et consentement versionné loi 09-08, gestion des proches mineurs avec délégation révocable, recherche multicritère (`< 400 ms`), réservation atomique (individuelle, multi-actes ou récurrente), inscription en liste d'attente, paiement simulé en MAD, téléconsultation vidéo/audio, consultation du dossier médical, téléchargement des ordonnances et reçus PDF, contrôle des consentements inter-cliniques, consultation de la traçabilité d'accès, export JSON structuré et anonymisation du compte.
2. **Médecin (`/medecin` — 2FA TOTP obligatoire)** : feuille de route multi-établissements, configuration des plages récurrentes et congés, agenda proportionnel jour/semaine/mois avec glisser-déposer contrôlé côté serveur, admission depuis la salle d'attente virtuelle WebRTC, consultation et saisie d'observations cliniques chiffrées, accès d'urgence « bris de glace » motivé (4 h), rédaction et amendement (`v+1`) d'ordonnances PDF/QR avec blocage automatique des allergies documentées.
3. **Secrétaire (`/secretaire`)** : registre administratif des arrivées et absences de sa clinique, réservation et encaissement au guichet, suivi de la liste d'attente — **zéro accès aux motifs médicaux, dossiers ou prescriptions (règle RG2)**.
4. **Administrateur d'établissement (`/admin-clinique` — 2FA TOTP obligatoire)** : indicateurs opérationnels calculés en direct (consultations, taux d'absences, part vidéo, recettes nettes MAD, alertes bris de glace), affectation du personnel, barème des actes médicaux et conventions, édition des modèles de notifications multilingues (FR, AR RTL, EN), remboursements partiels/totaux et journal d'audit de la clinique.
5. **Super-administrateur (`/super-admin` — 2FA TOTP obligatoire)** : raccordement de nouveaux établissements et politiques d'annulation, supervision consolidée du réseau et vérification cryptographique intégrale de la chaîne d'audit SHA-256.

---

## 4. Stack technique et architecture

| Couche | Technologies utilisées |
|---|---|
| **Frontend** | React 18.3, TypeScript 5.7, Vite 6.4, Tailwind CSS 3.4 (tokens CSS `:root`), React Router 6, Zustand 5, Lucide React, `qrcode.react`, WebRTC natif (`RTCPeerConnection`), PWA (`manifest.webmanifest`) |
| **Backend** | Java 21 LTS (compatible JDK 21 à 25), Spring Boot 3.5.6, Spring Security 6 (JWT + Refresh révocable, TOTP RFC 6238, OAuth2 PKCE S256), Spring Data JPA / Hibernate 6.6, Bean Validation, Spring WebSocket, Flyway, OpenPDF 2.0.3, ZXing 3.5.3, Springdoc OpenAPI 3 |
| **Données & Infra** | PostgreSQL 15 (`btree_gist`), Redis 7, Coturn 4.6 (STUN/TURN), Mailpit (capture SMTP locale), Docker & Docker Compose |
| **Qualité & Tests** | JUnit 5, Spring MockMvc, Vitest 3.2, Testing Library, Playwright 1.51 (Chromium multi-sessions WebRTC & 3 résolutions) |

Documentation complémentaire dans [`docs/`](docs/) :
- [`docs/ARCHITECTURE_ET_UML.md`](docs/ARCHITECTURE_ET_UML.md) — Diagrammes UML (cas d'utilisation, classes, séquences, états, composants, déploiement) et modèle relationnel des 27 tables.
- [`docs/SECURITY_AUDIT_OWASP.md`](docs/SECURITY_AUDIT_OWASP.md) — Audit de cybersécurité OWASP Top 10 et conformité loi 09-08.
- [`docs/OPERATIONS_AND_API.md`](docs/OPERATIONS_AND_API.md) — Référence des endpoints REST `/api/v1`, WebSocket, sauvegarde `pg_dump` et restauration.
- [`REQUIREMENTS.md`](REQUIREMENTS.md) — Matrice complète de traçabilité des 62 exigences officielles.
- [`DESIGN.md`](DESIGN.md) — Système de design *La houle de Safi* et direction artistique par écran.
- [`rapport/rapport_medilink.pdf`](rapport/rapport_medilink.pdf) — Rapport académique complet en français (sources LaTeX dans [`rapport/rapport_medilink.tex`](rapport/rapport_medilink.tex)).

---

## 5. Prérequis

- **Docker Desktop** (ou Docker Engine + Docker Compose v2)
- **JDK 21+** (testé avec OpenJDK 21 et 25 ; Maven Wrapper `./mvnw` / `.\mvnw.cmd` est inclus dans `backend/`)
- **Node.js 20+** et **npm 10+**
- *(Optionnel, pour recompiler le rapport)* : distribution LaTeX (`pdflatex` — MiKTeX ou TeX Live)

---

## 6. Installation, configuration et lancement

### Option A — Infrastructure Docker + lancement local développement/démo (recommandé)

1. **Cloner le dépôt et préparer les variables d'environnement** :
   ```bash
   cp .env.example .env
   ```
   *(Sous Windows PowerShell : `Copy-Item .env.example .env`)*  
   Les ports hôtes par défaut (`5433` PostgreSQL, `6380` Redis, `1026`/`8026` Mailpit, `3479` Coturn) évitent tout conflit avec des services locaux existants.

2. **Démarrer l'infrastructure Docker** :
   ```bash
   docker compose up -d postgres redis mailpit coturn
   ```

3. **Démarrer le backend Spring Boot (port `8080`, profil `demo` actif par défaut)** :
   ```bash
   cd backend
   ./mvnw spring-boot:run
   ```
   *(Sous Windows PowerShell : `cd backend; .\mvnw.cmd spring-boot:run`)*  
   Flyway exécute automatiquement les migrations `V1` et `V2`, puis `DemoDataSeeder` initialise le réseau fictif de démonstration.

4. **Démarrer le frontend React Vite (port `5173`)** :
   ```bash
   cd frontend
   npm install
   npm run dev
   ```

5. **Accéder aux interfaces** :
   - Application MediLink : `http://localhost:5173`
   - Documentation interactive Swagger / OpenAPI 3 : `http://localhost:8080/swagger-ui.html`
   - Boîte de capture d'e-mails Mailpit (OTP & rappels) : `http://localhost:8026`
   - Sonde de santé backend : `http://localhost:8080/actuator/health`

### Option B — Déploiement intégral conteneurisé (100 % Docker)
```bash
docker compose --profile full up -d --build
```
Le portail complet est alors servi sur `http://localhost:5173` (Nginx + proxy API/WebSocket vers `backend:8080`).

---

## 7. Comptes fictifs de démonstration et scénarios

Mot de passe commun à tous les comptes fictifs du profil `demo` : **`MediLink2026!`**  
*(En profil `demo`, la page de connexion propose des boutons de remplissage rapide et affiche le code TOTP courant pour faciliter la soutenance ; secret TOTP Base32 des comptes 2FA : `JBSWY3DPEHPK3PXP`.)*

| Rôle | Identifiant (e-mail fictif) | Périmètre & données de démonstration |
|---|---|---|
| **Patient** | `nadia.bennani@demo.medilink.ma` | Clinique Atlantique Safi, enfant mineur rattaché (*Youssef Bennani*), allergie aux *Pénicillines*, ordonnance QR signée, reçus MAD et téléconsultation prête |
| **Patient (2)** | `karim.tazi@demo.medilink.ma` | Pôle Médical Tensift Marrakech (test de cloisonnement inter-cliniques et procédure « bris de glace ») |
| **Médecin (2FA)** | `dr.salma.idrissi@demo.medilink.ma` | Cardiologie, affiliée à **Safi** et **Essaouira** (agenda multi-cliniques, salle WebRTC, prescriptions) |
| **Médecin (2FA)** | `dr.omar.cherkaoui@demo.medilink.ma` | Pédiatrie & Médecine générale, affilié à **Safi** et **Marrakech** |
| **Secrétaire** | `accueil.safi@demo.medilink.ma` | Accueil administratif Clinique Atlantique Safi (vérification du secret médical RG2) |
| **Admin clinique (2FA)** | `admin.safi@demo.medilink.ma` | Pilotage Clinique Atlantique Safi, barème MAD, personnel et modèles FR/AR/EN |
| **Super-admin (2FA)** | `superadmin@demo.medilink.ma` | Gouvernance des 3 cliniques et vérification cryptographique de la chaîne SHA-256 |

### Réinitialisation propre de la démonstration
```bash
docker compose down -v
docker compose up -d postgres redis mailpit coturn
```

---

## 8. Exécution des tests automatisés

### 1. Tests backend Java (Unitaires, Intégration API/SQL, RBAC, Chiffrement & Stress-test 500 réservations simultanées)
Créer une première fois la base dédiée aux tests si elle n'existe pas encore :
```bash
docker exec medilink-db psql -U medilink -d medilink -c "CREATE DATABASE medilink_test;"
```
Puis exécuter Maven :
```bash
cd backend
./mvnw test
```

### 2. Tests unitaires frontend (Vitest)
```bash
cd frontend
npm test -- --run
```

### 3. Tests End-to-End, Responsive et Téléconsultation WebRTC à 2 sessions (Playwright)
Avec le backend (`:8080`) et le frontend (`:5173`) démarrés :
```bash
cd frontend
npx playwright test
```

---

## 9. Limitations connues et mentions importantes

- **Cadre académique et réglementaire** : MediLink est un livrable universitaire d'ingénierie logicielle. Il ne constitue pas un dispositif médical certifié ou homologué et ne doit pas héberger de véritables données médicales de patients sans déclaration préalable auprès de la **CNDP** (loi 09-08), hébergement de santé agréé, gestionnaire matériel de clés (HSM/KMS) et audit de sécurité indépendant.
- **Services simulés** :
  - *Paiement en ligne MAD* : prestataire monétique simulé avec gestion d'idempotence, scénarios d'approbation/refus/coupure et génération réelle de reçus PDF séquentiels ; aucun numéro de carte bancaire réel (PAN/CVC) n'est accepté ni stocké.
  - *Notifications* : e-mails capturés localement dans Mailpit (`:8026`), SMS simulés et journalisés en base, notifications Web délivrées en direct dans le portail.
  - *Signature d'ordonnance et contrôle de fichiers* : signature cryptographique applicative SHA-256 vérifiable par QR code public (distincte d'une signature électronique qualifiée par certificat matériel d'État) ; contrôle strict des signatures binaires (*magic bytes* PDF/PNG/JPEG) sans moteur antivirus ClamAV externe.

---

## 10. Crédits académiques

- **Établissement** : École Nationale des Sciences Appliquées de Safi — Université Cadi Ayyad
- **Filière** : Génie Informatique et Intelligence Artificielle
- **Module** : **PROGRAMMATION JAVA AVANCÉE** (Encadrant : **M. Mustapha OUJAOURA**)
- **Équipe de réalisation** :
  - **EL KIHEL Riyad**
  - **BENYAS Mohamed Ali**
  - **MOUMNI Walid**
  - **EL MESSAOUDI Othmane**
  - **DEBBAGH Khalid**
  - **AMIR ABDELLAH**
