import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Building2,
  CalendarCheck2,
  FileCheck2,
  Lock,
  QrCode,
  Search,
  ShieldCheck,
  Video,
} from 'lucide-react';
import { PublicLayout } from '../components/layout/PublicLayout';
import { apiRequest, formatMad } from '../lib/api';
import type { ClinicDto, DoctorSummaryDto } from '../types/api';

const STAKEHOLDER_TABS = [
  {
    id: 'patients',
    label: 'Pour les patients',
    heading: 'Un accès continu à vos rendez-vous et à vos documents médicaux',
    points: [
      'Réservation confirmée en ligne avec maintien temporaire du créneau pendant cinq minutes.',
      'Gestion centralisée des proches mineurs avec délégation révocable à tout moment.',
      'Contrôle explicite du partage de votre dossier entre établissements et visibilité du journal d’accès.',
    ],
  },
  {
    id: 'praticiens',
    label: 'Pour les praticiens',
    heading: 'Un poste clinique unifié d’un établissement à l’autre',
    points: [
      'Agenda synchronisé empêchant tout chevauchement horaire entre deux cliniques du réseau.',
      'Salle de téléconsultation WebRTC couplée au dossier patient et à la rédaction d’ordonnance.',
      'Contrôle automatique des allergies connues et des interactions médicamenteuses avant signature.',
    ],
  },
  {
    id: 'cliniques',
    label: 'Pour les cliniques',
    heading: 'Une gouvernance opérationnelle conforme à la loi 09-08',
    points: [
      'Cloisonnement strict entre secrétariat administratif et données médicales chiffrées au repos.',
      'Facturation séquentielle en dirhams sans rupture de numérotation par établissement.',
      'Journal d’audit chaîné par empreinte SHA-256 permettant de vérifier l’intégrité des traces.',
    ],
  },
] as const;

const CLINICAL_PILLARS = [
  {
    id: 'booking',
    title: 'Réservation atomique multi-cliniques',
    summary:
      'Chaque plage horaire est protégée par verrou transactionnel et contrainte d’exclusion PostgreSQL pour empêcher toute double attribution.',
    capabilities: [
      'Verrouillage temporaire de 5 minutes durant la validation du règlement',
      'Liste d’attente intelligente proposant tout créneau libéré pendant 10 minutes',
      'Rappels automatisés avec confirmation de présence en un clic',
    ],
    icon: CalendarCheck2,
  },
  {
    id: 'teleconsultation',
    title: 'Téléconsultation vidéo temps réel',
    summary:
      'Communication pair-à-pair chiffrée via WebRTC et serveur relais STUN/TURN, précédée d’un pré-test matériel et réseau.',
    capabilities: [
      'Salle d’attente virtuelle affichant le temps d’attente réel côté médecin',
      'Bascule instantanée en mode audio seul sur liaison mobile dégradée',
      'Messagerie sécurisée rattachée à la consultation, sans aucun enregistrement vidéo',
    ],
    icon: Video,
  },
  {
    id: 'ehr',
    title: 'Dossier médical partagé sous consentement',
    summary:
      'Les antécédents, allergies, constantes et notes cliniques sont chiffrés en AES-256-GCM et partagés selon les autorisations du patient.',
    capabilities: [
      'Masquage granulaire des rubriques sensibles lors du partage inter-établissements',
      'Procédure d’urgence « bris de glace » motivée, limitée dans le temps et notifiée',
      'Export structuré des données personnelles sur simple demande du titulaire',
    ],
    icon: Lock,
  },
  {
    id: 'prescription',
    title: 'Ordonnance numérique vérifiable',
    summary:
      'Toute ordonnance signée devient immuable et embarque un code QR permettant de contrôler publiquement son intégrité.',
    capabilities: [
      'Détection immédiate des incompatibilités allergiques et interactions simples',
      'Amendement traçable générant une nouvelle version liée à l’originale',
      'Téléchargement PDF instantané pour le patient et vérification par code public',
    ],
    icon: FileCheck2,
  },
];

export function HomePage() {
  const navigate = useNavigate();
  const [clinics, setClinics] = useState<ClinicDto[]>([]);
  const [doctors, setDoctors] = useState<DoctorSummaryDto[]>([]);
  const [selectedCity, setSelectedCity] = useState('');
  const [selectedSpecialty, setSelectedSpecialty] = useState('');
  const [videoOnly, setVideoOnly] = useState(false);
  const [activeStakeholder, setActiveStakeholder] = useState<'patients' | 'praticiens' | 'cliniques'>('patients');
  const [activePillar, setActivePillar] = useState(CLINICAL_PILLARS[0].id);

  useEffect(() => {
    apiRequest<ClinicDto[]>('/api/v1/public/clinics')
      .then(setClinics)
      .catch(() => {});
    apiRequest<DoctorSummaryDto[]>('/api/v1/public/doctors')
      .then(setDoctors)
      .catch(() => {});
  }, []);

  const cities = Array.from(new Set(clinics.map((c) => c.city)));
  const specialties = Array.from(new Set(doctors.map((d) => d.specialtyName)));
  const currentTab = STAKEHOLDER_TABS.find((t) => t.id === activeStakeholder) || STAKEHOLDER_TABS[0];

  function handleQuickSearch(e: React.FormEvent) {
    e.preventDefault();
    const params = new URLSearchParams();
    if (selectedCity) params.set('city', selectedCity);
    if (selectedSpecialty) params.set('specialty', selectedSpecialty);
    if (videoOnly) params.set('video', '1');
    navigate(`/recherche?${params.toString()}`);
  }

  return (
    <PublicLayout>
      <section className="px-4 pt-4 pb-10 sm:px-8">
        <div className="relative mx-auto max-w-[1240px] overflow-hidden rounded-[20px] bg-night">
          <img
            src="/assets/safi-wave-hero.jpg"
            alt="Composition sculpturale évoquant la houle atlantique de Safi"
            width={1600}
            height={900}
            className="h-[540px] sm:h-[580px] w-full object-cover object-center"
          />
          <div
            aria-hidden="true"
            className="absolute inset-0"
            style={{
              background:
                'linear-gradient(102deg, rgba(16, 30, 56, 0.9) 0%, rgba(16, 30, 56, 0.68) 46%, rgba(16, 30, 56, 0.18) 100%)',
            }}
          />

          <div className="absolute inset-0 flex flex-col justify-end p-7 sm:p-14">
            <div className="max-w-xl">
              <h1 className="font-display text-4xl sm:text-6xl font-bold text-paper leading-[1.04]">
                La santé en réseau.
              </h1>
              <p className="mt-4 text-base sm:text-lg text-[var(--color-night-muted)] max-w-[46ch]">
                Réservez en ligne, consultez en vidéo et partagez votre dossier médical.
              </p>
              <div className="mt-7 flex flex-wrap items-center gap-3.5">
                <Link
                  to="/recherche"
                  className="inline-flex h-12 items-center rounded-full bg-paper px-6 text-sm font-semibold text-ink transition-colors duration-150 hover:bg-mist"
                >
                  Prendre rendez-vous
                </Link>
                <Link
                  to="/connexion"
                  className="inline-flex h-12 items-center rounded-full border border-[var(--color-night-muted)] px-6 text-sm font-medium text-paper transition-colors duration-150 hover:bg-[var(--color-night-surface)]"
                >
                  Accéder à mon espace
                </Link>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* BARRE DE RECHERCHE REELLE CONNECTEE AUX CLINIQUES & PRATICIENS */}
      <section aria-label="Recherche rapide de disponibilité" className="px-4 pb-16 sm:px-8">
        <div className="mx-auto max-w-[1240px] border-y border-rule py-8">
          <form onSubmit={handleQuickSearch} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4 lg:items-end">
            <div>
              <label htmlFor="home-city" className="block text-sm font-medium text-ink mb-1.5">
                Ville ou bassin
              </label>
              <select
                id="home-city"
                value={selectedCity}
                onChange={(e) => setSelectedCity(e.target.value)}
                className="h-11 w-full rounded-control border border-rule bg-paper px-3 text-sm text-ink"
              >
                <option value="">Toutes les villes du réseau</option>
                {cities.map((city) => (
                  <option key={city} value={city}>
                    {city}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label htmlFor="home-specialty" className="block text-sm font-medium text-ink mb-1.5">
                Spécialité médicale
              </label>
              <select
                id="home-specialty"
                value={selectedSpecialty}
                onChange={(e) => setSelectedSpecialty(e.target.value)}
                className="h-11 w-full rounded-control border border-rule bg-paper px-3 text-sm text-ink"
              >
                <option value="">Toutes les spécialités</option>
                {specialties.map((spec) => (
                  <option key={spec} value={spec}>
                    {spec}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex items-center h-11">
              <label className="inline-flex items-center gap-2.5 text-sm text-ink cursor-pointer">
                <input
                  type="checkbox"
                  checked={videoOnly}
                  onChange={(e) => setVideoOnly(e.target.checked)}
                  className="h-4 w-4 rounded border-rule text-cobalt"
                />
                <span>Téléconsultation vidéo disponible</span>
              </label>
            </div>

            <button
              type="submit"
              className="inline-flex h-11 items-center justify-center gap-2 whitespace-nowrap rounded-control bg-cobalt px-5 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
            >
              <Search className="h-4 w-4" strokeWidth={1.75} />
              <span>Voir les créneaux</span>
            </button>
          </form>

          {doctors.length > 0 && (
            <div className="mt-6 pt-6 border-t border-rule grid gap-4 md:grid-cols-3">
              {doctors.slice(0, 3).map((doc) => (
                <div
                  key={doc.id}
                  className="rounded-card border border-rule bg-paper p-5 flex flex-col justify-between"
                >
                  <div>
                    <div className="flex items-start justify-between gap-2">
                      <h2 className="font-display text-base font-bold text-ink">{doc.fullName}</h2>
                      <span className="rounded-full bg-mist px-2.5 py-0.5 text-xs font-medium text-cobalt tabular-nums">
                        {formatMad(doc.consultationFeeMad)}
                      </span>
                    </div>
                    <p className="mt-1 text-sm text-muted">{doc.specialtyName}</p>
                    <p className="mt-2 text-xs text-muted">
                      {doc.clinics.map((c) => c.name).join(', ')}
                    </p>
                  </div>
                  <div className="mt-4 pt-3 border-t border-rule flex items-center justify-between">
                    <span className="text-xs text-muted">
                      {doc.teleconsultationEnabled ? 'Présentiel et vidéo' : 'Présentiel'}
                    </span>
                    <Link
                      to={`/reservation/${doc.id}`}
                      className="text-sm font-medium text-cobalt hover:text-deep transition-colors duration-150"
                    >
                      Choisir un créneau
                    </Link>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>

      <section className="px-4 py-12 sm:px-8">
        <div className="mx-auto max-w-[1240px] rounded-[20px] bg-night p-7 sm:p-14 text-paper">
          <div className="max-w-2xl">
            <h2 className="font-display text-3xl sm:text-4xl font-bold text-paper">
              Une infrastructure clinique pensée pour chaque acteur du soin
            </h2>
            <p className="mt-3 text-base text-[var(--color-night-muted)]">
              MediLink relie l’accueil en clinique, la consultation à distance et la traçabilité réglementaire sans disperser l’information médicale.
            </p>
          </div>

          <div className="mt-10 grid gap-8 lg:grid-cols-12 lg:items-stretch">
            <div className="lg:col-span-5 overflow-hidden rounded-card bg-[var(--color-night-surface)]">
              <img
                src="/assets/safi-wave-night.jpg"
                alt="Onde minérale bleu nuit MediLink"
                width={1024}
                height={768}
                className="h-64 lg:h-full w-full object-cover"
              />
            </div>

            <div className="lg:col-span-7 rounded-card bg-mist p-6 sm:p-9 text-ink flex flex-col justify-between">
              <div>
                <div className="flex flex-wrap gap-2" role="tablist" aria-label="Acteurs du réseau">
                  {STAKEHOLDER_TABS.map((tab) => {
                    const selected = tab.id === activeStakeholder;
                    return (
                      <button
                        key={tab.id}
                        type="button"
                        role="tab"
                        aria-selected={selected}
                        onClick={() => setActiveStakeholder(tab.id)}
                        className={`rounded-full px-4 py-2 text-sm font-medium transition-colors duration-150 ${
                          selected
                            ? 'bg-night text-paper'
                            : 'bg-paper text-muted hover:text-ink'
                        }`}
                      >
                        {tab.label}
                      </button>
                    );
                  })}
                </div>

                <h3 className="mt-6 font-display text-xl sm:text-2xl font-bold text-ink">
                  {currentTab.heading}
                </h3>

                <ul className="mt-5 space-y-3">
                  {currentTab.points.map((pt, i) => (
                    <li key={i} className="flex items-start gap-3 text-sm sm:text-base text-ink">
                      <ShieldCheck className="mt-1 h-4 w-4 shrink-0 text-cobalt" strokeWidth={1.75} />
                      <span>{pt}</span>
                    </li>
                  ))}
                </ul>
              </div>

              <div className="mt-8 pt-5 border-t border-rule flex flex-wrap items-center justify-between gap-3">
                <span className="text-xs text-muted">
                  Conformité loi marocaine 09-08 et chiffrement applicatif des données sensibles.
                </span>
                <Link
                  to="/inscription"
                  className="inline-flex h-10 items-center rounded-full bg-cobalt px-5 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
                >
                  Créer un compte patient
                </Link>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section className="px-4 py-16 sm:px-8">
        <div className="mx-auto max-w-[1240px]">
          <div className="max-w-2xl">
            <h2 className="font-display text-3xl sm:text-4xl font-bold text-ink">
              Quatre fondations techniques au service de la continuité des soins
            </h2>
            <p className="mt-3 text-base text-muted">
              Du verrouillage transactionnel d’un créneau jusqu’à la vérification cryptographique d’une ordonnance.
            </p>
          </div>

          <div className="mt-10 grid gap-8 lg:grid-cols-12">
            <div className="lg:col-span-4">
              <div className="lg:sticky lg:top-24 space-y-1.5">
                {CLINICAL_PILLARS.map((pillar) => {
                  const isCurrent = activePillar === pillar.id;
                  return (
                    <a
                      key={pillar.id}
                      href={`#pilier-${pillar.id}`}
                      onClick={() => setActivePillar(pillar.id)}
                      className={`block rounded-control px-4 py-3 text-sm font-medium transition-colors duration-150 ${
                        isCurrent
                          ? 'bg-mist text-cobalt'
                          : 'text-muted hover:bg-mist hover:text-ink'
                      }`}
                    >
                      {pillar.title}
                    </a>
                  );
                })}

                <div className="mt-6 rounded-card bg-mist p-5">
                  <QrCode className="h-5 w-5 text-cobalt" strokeWidth={1.75} />
                  <p className="mt-2 text-sm font-semibold text-ink">
                    Contrôle public d’ordonnance
                  </p>
                  <p className="mt-1 text-xs text-muted">
                    Pharmaciens et patients peuvent vérifier l’empreinte SHA-256 d’une ordonnance signée.
                  </p>
                  <Link
                    to="/verifier-ordonnance"
                    className="mt-3 inline-block text-sm font-medium text-cobalt hover:text-deep"
                  >
                    Ouvrir le vérificateur public
                  </Link>
                </div>
              </div>
            </div>

            <div className="lg:col-span-8 space-y-5">
              {CLINICAL_PILLARS.map((pillar) => {
                const Icon = pillar.icon;
                return (
                  <article
                    key={pillar.id}
                    id={`pilier-${pillar.id}`}
                    onMouseEnter={() => setActivePillar(pillar.id)}
                    className="rounded-card bg-mist p-6 sm:p-8"
                  >
                    <div className="flex items-start justify-between gap-4">
                      <div>
                        <h3 className="font-display text-xl font-bold text-ink">{pillar.title}</h3>
                        <p className="mt-2 text-sm sm:text-base text-muted max-w-[60ch]">
                          {pillar.summary}
                        </p>
                      </div>
                      <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-control bg-paper text-cobalt">
                        <Icon className="h-5 w-5" strokeWidth={1.75} />
                      </div>
                    </div>

                    <ul className="mt-5 space-y-2 border-t border-rule pt-4 text-sm text-ink">
                      {pillar.capabilities.map((cap, idx) => (
                        <li key={idx} className="flex items-center gap-2.5">
                          <span className="h-1.5 w-1.5 rounded-full bg-cobalt shrink-0" />
                          <span>{cap}</span>
                        </li>
                      ))}
                    </ul>
                  </article>
                );
              })}
            </div>
          </div>
        </div>
      </section>

      {/* ETABLISSEMENTS DU RESEAU REELLEMENT ACTIFS EN BASE */}
      {clinics.length > 0 && (
        <section className="px-4 pb-20 sm:px-8">
          <div className="mx-auto max-w-[1240px] rounded-[20px] bg-night p-7 sm:p-12 text-paper">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
              <div>
                <h2 className="font-display text-2xl sm:text-3xl font-bold text-paper">
                  Établissements raccordés au réseau MediLink
                </h2>
                <p className="mt-2 text-sm text-[var(--color-night-muted)]">
                  Fuseau horaire unifié Africa/Casablanca et dossiers partagés uniquement sur autorisation du patient.
                </p>
              </div>
              <Link
                to="/recherche"
                className="inline-flex h-10 items-center rounded-full bg-paper px-5 text-sm font-medium text-ink transition-colors duration-150 hover:bg-mist self-start sm:self-auto"
              >
                Consulter les disponibilités
              </Link>
            </div>

            <div className="mt-8 grid gap-4 md:grid-cols-3">
              {clinics.map((clinic) => (
                <div
                  key={clinic.id}
                  className="rounded-card bg-[var(--color-night-surface)] p-6 flex flex-col justify-between"
                >
                  <div>
                    <div className="flex items-center justify-between gap-2">
                      <Building2 className="h-5 w-5 text-[var(--color-night-muted)]" strokeWidth={1.75} />
                      <span className="font-mono text-xs text-[var(--color-night-muted)]">
                        {clinic.code}
                      </span>
                    </div>
                    <h3 className="mt-4 font-display text-lg font-bold text-paper">{clinic.name}</h3>
                    <p className="mt-1 text-sm text-[var(--color-night-muted)]">{clinic.city}</p>
                    <p className="mt-2 text-xs text-[var(--color-night-muted)]">{clinic.address}</p>
                  </div>
                  <p className="mt-4 pt-3 border-t border-[var(--color-night-rule)] text-xs text-[var(--color-night-muted)] tabular-nums">
                    Standard : {clinic.phone}
                  </p>
                </div>
              ))}
            </div>
          </div>
        </section>
      )}
    </PublicLayout>
  );
}
