# Exploitation et API de MediLink

## 1. Documentation interactive OpenAPI 3
Lorsque le backend est démarré, la spécification complète **OpenAPI 3** est générée dynamiquement et accessible aux adresses suivantes :
- **JSON OpenAPI 3** : `http://localhost:8080/v3/api-docs`
- **Interface Swagger UI** : `http://localhost:8080/swagger-ui.html`
- **Sonde de santé Actuator** : `http://localhost:8080/actuator/health`

## 2. Principaux groupes d'endpoints REST (`/api/v1`)
- **Annuaire public & Vérification QR** :
  - `GET /api/v1/public/clinics`
  - `GET /api/v1/public/doctors?specialty=&clinicId=&city=&videoOnly=`
  - `GET /api/v1/public/doctors/{doctorId}/slots?date=YYYY-MM-DD&clinicId=&mode=`
  - `GET /api/v1/public/prescriptions/verify/{verificationCode}`
  - `POST /api/v1/public/appointments/confirm-attendance/{token}`
- **Authentification, 2FA TOTP, PKCE & Sessions** :
  - `POST /api/v1/auth/register` | `POST /api/v1/auth/verify-otp`
  - `POST /api/v1/auth/login` | `POST /api/v1/auth/verify-2fa` | `POST /api/v1/auth/refresh` | `POST /api/v1/auth/logout`
  - `POST /api/v1/auth/pkce/authorize` | `POST /api/v1/auth/pkce/token`
  - `POST /api/v1/auth/2fa/setup` | `GET /api/v1/auth/sessions` | `DELETE /api/v1/auth/sessions/{id}`
  - `POST /api/v1/auth/password-recovery/request` | `POST /api/v1/auth/password-recovery/confirm`
- **Espace Patient, Proches Mineurs & Droits RGPD / Loi 09-08** :
  - `GET|POST /api/v1/patients/me/dependents` | `PATCH /api/v1/patients/me/dependents/{id}/delegation`
  - `POST /api/v1/patients/me/dependents/{id}/emancipate`
  - `GET|POST /api/v1/patients/me/consents` | `PUT /api/v1/patients/me/preferences`
  - `GET /api/v1/patients/me/audit-trail` | `GET /api/v1/patients/me/export` | `POST /api/v1/patients/me/erasure`
- **Agendas, Réservation atomique & Liste d'attente** :
  - `GET|POST /api/v1/appointments`
  - `PATCH /api/v1/appointments/{id}/reschedule` | `POST /api/v1/appointments/{id}/cancel` | `PATCH /api/v1/appointments/{id}/status`
  - `GET|POST /api/v1/doctors/{doctorId}/schedules` | `POST /api/v1/doctors/{doctorId}/exceptions`
  - `GET|POST /api/v1/waitlist` | `POST /api/v1/waitlist/{id}/accept`
- **Téléconsultation WebRTC & Signalisation WebSocket** :
  - `WS /ws/teleconsultation?appointmentId={uuid}&token={jwt}`
  - `GET /api/v1/teleconsultations/network-probe` | `GET /api/v1/teleconsultations/waiting-queue`
  - `GET /api/v1/teleconsultations/{appointmentId}` | `POST .../start` | `POST .../end`
  - `GET|POST /api/v1/teleconsultations/{appointmentId}/messages`
  - `POST .../guest-consent` | `POST .../guest-invite` | `POST .../incident`
- **Dossier Médical Chiffré, Documents & Ordonnances PDF/QR** :
  - `GET|PUT /api/v1/ehr/patients/{patientId}` | `POST .../notes` | `POST .../break-glass`
  - `POST /api/v1/documents/upload` | `GET /api/v1/documents/{id}/download`
  - `GET /api/v1/medications` | `POST /api/v1/prescriptions/check-safety`
  - `GET|POST /api/v1/prescriptions` | `POST /api/v1/prescriptions/{id}/sign` | `POST /api/v1/prescriptions/{id}/amend` | `GET /api/v1/prescriptions/{id}/pdf`
- **Paiement Simulé MAD, Notifications & Administration** :
  - `GET /api/v1/payments` | `POST /api/v1/payments/checkout` | `POST /api/v1/payments/{id}/refund` | `GET /api/v1/payments/{id}/receipt-pdf`
  - `GET /api/v1/notifications` | `PATCH /api/v1/notifications/{id}/read` | `GET|POST /api/v1/notification-templates`
  - `GET /api/v1/admin/analytics` | `POST /api/v1/admin/clinics` | `GET|POST /api/v1/admin/staff` | `POST /api/v1/admin/acts`
  - `GET /api/v1/admin/audit-logs` | `GET /api/v1/admin/audit/verify-chain`

## 3. Téléconsultation en local

Compose publie le port 3478 de Coturn sur le port 3479 de l’hôte. Le client utilise la variable `VITE_STUN_URL` ou, par défaut, `stun:localhost:3478`. Pour le développement avec Vite, placer `VITE_STUN_URL=stun:localhost:3479` dans `frontend/.env.local` et relancer le serveur. Les variables du fichier `.env` à la racine du projet servent à Compose.

Le navigateur configure uniquement STUN. Les variables `VITE_TURN_URL`, `VITE_TURN_USER`, `VITE_TURN_CREDENTIAL` et `VITE_API_BASE_URL` du modèle ne sont pas lues par le client actuel. Les requêtes passent par les chemins relatifs `/api` et `/ws`. Le proxy de développement cible le port 8080 et Nginx cible le service `backend`.

## 4. Sauvegarde et restauration des données de démonstration

Les commandes ci-dessous utilisent les noms par défaut de Compose. Le fichier produit par `pg_dump -Fc` est une archive PostgreSQL sans chiffrement intégré. Les documents déposés dans le volume de stockage sont à sauvegarder séparément.

### Export depuis le conteneur

```powershell
docker exec medilink-db pg_dump -U medilink -Fc -f /tmp/medilink.dump medilink
docker cp medilink-db:/tmp/medilink.dump ./medilink.dump
```

### Vérification dans une base distincte

Choisir un nom de base disponible. Après la restauration, comparer les données attendues avec celles de la base source.

```powershell
docker cp ./medilink.dump medilink-db:/tmp/medilink.dump
docker exec medilink-db createdb -U medilink medilink_restore
docker exec medilink-db pg_restore -U medilink --exit-on-error -d medilink_restore /tmp/medilink.dump
```

### Réinitialisation complète

La commande suivante supprime les volumes de la pile et leurs données. Arrêter les applications locales et conserver les sauvegardes utiles avant de réinitialiser une démonstration.

```powershell
docker compose down -v
docker compose up -d postgres redis mailpit coturn
```

Au redémarrage du serveur, Flyway crée les 26 tables applicatives avec `V1` et charge les données de référence avec `V2`. Le profil `demo` active ensuite `DemoDataSeeder`.
