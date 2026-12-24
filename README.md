# MediLink — La santé en réseau.

**Plateforme multi-établissements de gestion de cliniques, de prise de rendez-vous atomique et de téléconsultation médicale sécurisée**

> Projet académique d'ingénierie logicielle — **École Nationale des Sciences Appliquées de Safi** (Université Cadi Ayyad)  
> Filière : **Génie Informatique et Intelligence Artificielle** — Module : **PROGRAMMATION JAVA AVANCÉE**

---

## 1. Présentation

MediLink permet à un patient de chercher un médecin, de réserver un créneau dans une clinique et de rejoindre une consultation vidéo. Un même praticien peut travailler dans plusieurs établissements. Son agenda tient compte des rendez-vous pris sur les autres sites.

Le projet utilise des profils fictifs pour illustrer trois parcours :

- **Réservation** — Un créneau reste bloqué pendant cinq minutes lors du paiement simulé. PostgreSQL contrôle les chevauchements de rendez-vous.
- **Consultation** — Le médecin accède au dossier selon ses droits et le consentement du patient. Les échanges vidéo utilisent WebRTC et la signalisation passe par WebSocket.
- **Suivi** — Le patient retrouve ses ordonnances et ses reçus. Le QR code renvoie à la page de vérification de l’ordonnance.

## 2. Aperçu de l’application

### Accueil

![Accueil MediLink](docs/screenshots/01-accueil-desktop.png)

### Agenda et téléconsultation
| Agenda interactif multi-cliniques | Téléconsultation vidéo |
|---|---|
| ![Agenda clinique](docs/screenshots/05-agenda-youcare.png) | ![Téléconsultation WebRTC](docs/screenshots/07-teleconsultation.png) |

### Dossier, ordonnances et paiements
| Dossier médical (AES-256-GCM) | Ordonnance immuable à QR code |
|---|---|
| ![Dossier médical](docs/screenshots/08-dossier-medical.png) | ![Ordonnances QR](docs/screenshots/09-ordonnances.png) |

| Règlement simulé en MAD (verrou 5 min) | Supervision Super-Admin & Chaîne SHA-256 |
|---|---|
| ![Paiement MAD](docs/screenshots/10-paiement-mad.png) | ![Super-Admin](docs/screenshots/13b-dashboard-super-admin.png) |

---

## 3. Espaces de travail

| Profil | Accès principal | Fonctions |
|---|---|---|
| Patient | `/patient` | Rendez-vous, proches, consentements, téléconsultation, ordonnances et paiements |
| Médecin | `/medecin` | Agenda, salle d’attente, notes cliniques et prescriptions |
| Secrétaire | `/secretaire` | Accueil, suivi des rendez-vous et encaissements |
| Administrateur de clinique | `/admin-clinique` | Personnel, tarifs, modèles de notification et indicateurs |
| Super-administrateur | `/super-admin` | Établissements, suivi du réseau et contrôle du journal d’audit |

## 4. Architecture et documentation

- **Interface** — React, TypeScript, Vite, Tailwind CSS, React Router et Zustand.
- **Serveur** — Java 21, Spring Boot, Spring Security, Spring Data JPA, WebSocket, Flyway, OpenPDF et ZXing.
- **Infrastructure locale** — PostgreSQL 15, Redis, Mailpit et Coturn via Docker Compose.
- **Tests** — JUnit, MockMvc, Vitest, Testing Library et Playwright.

| Document | Contenu |
|---|---|
| [Architecture et UML](docs/ARCHITECTURE_ET_UML.md) | Rôles, séquences et modèle relationnel des 26 tables applicatives |
| [Sécurité](docs/SECURITY_AUDIT_OWASP.md) | Contrôles applicatifs et limites de la démonstration |
| [Exploitation et API](docs/OPERATIONS_AND_API.md) | Routes REST, sauvegarde et restauration |
| [Exigences](REQUIREMENTS.md) | Critères d’acceptation et scénarios de test |
| [Interface](DESIGN.md) | Couleurs, typographie et composants |

## 5. Prérequis

- Docker Desktop ou Docker Engine avec Docker Compose v2.
- Pour lancer les applications hors des conteneurs, installer également un JDK 21 ou supérieur, Node.js 20 ou supérieur et npm 10 ou supérieur. Le projet inclut le wrapper Maven.

## 6. Installation, configuration et lancement

### Option A — Infrastructure Docker + lancement local développement/démo (recommandé)

1. **Cloner le dépôt et préparer les variables d'environnement** :
   ```bash
   cp .env.example .env
   ```
   *(Sous Windows PowerShell : `Copy-Item .env.example .env`)*  
   Les ports hôtes par défaut (`5433` PostgreSQL, `6380` Redis, `1026`/`8026` Mailpit, `3479` Coturn) doivent être disponibles. Le fichier `.env` à la racine configure Docker Compose. Pour les processus lancés séparément, définir les variables dans leur environnement.

2. **Démarrer l'infrastructure Docker** :
   ```bash
   docker compose up -d postgres redis mailpit coturn
   ```

3. **Démarrer le backend Spring Boot (port `8080`, profil `demo` actif par défaut)** :
   ```bash
   cd backend
   sh ./mvnw spring-boot:run
   ```
   *(Sous Windows PowerShell : `cd backend; .\mvnw.cmd spring-boot:run`)*  
   Flyway exécute automatiquement les migrations `V1` et `V2`, puis `DemoDataSeeder` initialise le réseau fictif de démonstration.

4. **Démarrer le frontend dans un autre terminal depuis la racine (port `5173`)** :
   ```bash
   cd frontend
   npm ci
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

### Réinitialisation de la démonstration

La commande `down -v` supprime les volumes de la pile, y compris les données PostgreSQL. Réserver cette opération aux données de démonstration.

```bash
docker compose down -v
docker compose up -d postgres redis mailpit coturn
```

---

## 8. Exécution des tests automatisés

### 1. Tests backend Java (Unitaires, Intégration API/SQL, RBAC, Chiffrement & Stress-test 500 réservations simultanées)
Les tests d’intégration vident les tables de leur base avant chaque scénario. Vérifier que `TEST_DATASOURCE_URL` désigne la base dédiée `medilink_test` ou laisser cette variable absente pour utiliser la valeur par défaut. Créer cette base si nécessaire.

```bash
docker exec medilink-db psql -U medilink -d medilink -c "CREATE DATABASE medilink_test;"
```
Depuis la racine, lancer Maven. Sous Windows, utiliser `.\mvnw.cmd test` dans `backend`.

```bash
cd backend
sh ./mvnw test
```

### 2. Tests unitaires frontend (Vitest)
```bash
cd frontend
npm test
```

### 3. Tests End-to-End, Responsive et Téléconsultation WebRTC à 2 sessions (Playwright)
Avec le backend (`:8080`) et le frontend (`:5173`) démarrés :
```bash
cd frontend
npx playwright install chromium
npx playwright test
```

---

## 9. Limites de la démonstration

- Utiliser des données fictives. Les comptes, mots de passe et clés d’exemple sont publics et destinés au développement local.
- Les paiements en dirhams et les SMS sont simulés. Mailpit reçoit les courriels de test.
- Le QR code permet de contrôler une ordonnance dans MediLink. La signature est une simulation pédagogique. Le dépôt de documents vérifie les formats sans analyse antivirus.
- Le client WebRTC utilise un serveur STUN. Pour la configuration Docker par défaut, définir `VITE_STUN_URL=stun:localhost:3479` dans `frontend/.env.local` avant de lancer Vite en local. Le client utilise le port 3478 par défaut. Aucun relais TURN n’est configuré dans le navigateur.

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
