# MediLink

Plateforme de télémédecine pour les patients, les praticiens et les cliniques. Prenez rendez-vous, consultez en vidéo et retrouvez vos ordonnances et votre dossier médical dans un même espace.

[![Voir la démo](https://img.shields.io/badge/Voir_la_d%C3%A9mo-184EC1?style=for-the-badge)](#demo) · [Documentation](#documentation)

![Accueil MediLink](docs/screenshots/01-accueil.png)

## Téléconsultation

![Consultation vidéo entre le médecin et le patient](docs/screenshots/03-teleconsultation-active.png)

| Agenda médical | Dossier médical partagé |
|---|---|
| ![Agenda hebdomadaire](docs/screenshots/02-agenda-hebdomadaire.png) | ![Dossier médical](docs/screenshots/04-dossier-medical.png) |

| Ordonnance signée avec QR code | Tableau de bord de la clinique |
|---|---|
| ![Ordonnance électronique](docs/screenshots/05-ordonnance-qr.png) | ![Statistiques de la clinique](docs/screenshots/06-dashboard-admin.png) |

## Demo

La démonstration fonctionne en local avec des données fictives. Installez Docker Compose, Java 21 et Node.js 20 ou plus récent.

Depuis la racine du projet, copiez `.env.example` sous le nom `.env`, puis lancez l’infrastructure.

```bash
docker compose up -d postgres redis mailpit coturn
```

Démarrez le serveur dans un terminal.

```bash
cd backend
./mvnw spring-boot:run
```

Sous Windows, utilisez `.\mvnw.cmd spring-boot:run` dans le dossier `backend`.

Dans un second terminal, depuis la racine du projet, lancez l’interface.

```bash
cd frontend
npm ci
npm run dev
```

[Ouvrir MediLink en local](http://localhost:5173) · [Courriels de démonstration](http://localhost:8026) · [API Swagger](http://localhost:8080/swagger-ui.html)

## Documentation

React · TypeScript · Spring Boot · PostgreSQL · Redis · WebRTC

[Architecture et UML](docs/ARCHITECTURE_ET_UML.md) · [API et exploitation](docs/OPERATIONS_AND_API.md) · [Sécurité](docs/SECURITY_AUDIT_OWASP.md) · [Exigences](REQUIREMENTS.md)

## Équipe

EL KIHEL Riyad, BENYAS Mohamed Ali, MOUMNI Walid, EL MESSAOUDI Othmane, DEBBAGH Khalid et AMIR ABDELLAH.

ENSA Safi · Génie Informatique et Intelligence Artificielle · Programmation Java avancée · Encadré par M. Mustapha OUJAOURA.
