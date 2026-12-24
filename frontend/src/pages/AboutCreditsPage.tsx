import { Link } from 'react-router-dom';
import { GraduationCap, ShieldAlert } from 'lucide-react';
import { PublicLayout } from '../components/layout/PublicLayout';

const TEAM_MEMBERS = [
  'EL KIHEL Riyad',
  'BENYAS Mohamed Ali',
  'MOUMNI Walid',
  'EL MESSAOUDI Othmane',
  'DEBBAGH Khalid',
  'AMIR ABDELLAH',
];

export function AboutCreditsPage() {
  return (
    <PublicLayout>
      <div className="mx-auto max-w-[1040px] px-5 py-12 sm:px-8 sm:py-16">
        <div className="bg-paper p-2 sm:p-4">
          <div className="flex flex-col gap-6 sm:flex-row sm:items-center sm:justify-between border-b border-rule pb-8">
            <img
              src="/ensa-logo.png"
              alt="École Nationale des Sciences Appliquées de Safi, Université Cadi Ayyad"
              width={520}
              height={110}
              className="h-auto max-h-20 w-auto object-contain"
            />
          </div>

          <div className="mt-8">
            <h1 className="font-display text-3xl sm:text-4xl font-bold text-ink">
              À propos du projet MediLink
            </h1>
            <p className="mt-3 text-base text-muted max-w-[68ch]">
              MediLink est une plateforme multi-établissements de gestion de cliniques, de prise de rendez-vous atomique et de téléconsultation sécurisée conçue dans le cadre du cycle ingénieur à l’École Nationale des Sciences Appliquées de Safi.
            </p>
          </div>

          <dl className="mt-8 grid gap-4 sm:grid-cols-3 rounded-card bg-mist p-6">
            <div>
              <dt className="text-xs font-medium text-muted">Établissement</dt>
              <dd className="mt-1 text-sm font-semibold text-ink">
                École Nationale des Sciences Appliquées de Safi
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-muted">Filière</dt>
              <dd className="mt-1 text-sm font-semibold text-ink">
                Génie Informatique et Intelligence Artificielle
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-muted">Module</dt>
              <dd className="mt-1 text-sm font-semibold text-ink">
                PROGRAMMATION JAVA AVANCÉE
              </dd>
            </div>
          </dl>

          <div className="mt-10">
            <div className="flex items-center gap-2.5">
              <GraduationCap className="h-5 w-5 text-cobalt" strokeWidth={1.75} />
              <h2 className="font-display text-xl font-bold text-ink">
                Membres de l’équipe de réalisation
              </h2>
            </div>

            <ul className="mt-4 grid gap-3 sm:grid-cols-2 md:grid-cols-3">
              {TEAM_MEMBERS.map((member) => (
                <li
                  key={member}
                  className="rounded-control border border-rule bg-paper px-4 py-3 text-sm font-semibold text-ink"
                >
                  {member}
                </li>
              ))}
            </ul>
          </div>

          <div className="mt-10 rounded-card bg-mist p-6">
            <div className="flex items-start gap-3">
              <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-cobalt" strokeWidth={1.75} />
              <div className="text-sm text-ink space-y-2">
                <p className="font-semibold">
                  Avertissement éthique, médical et financier
                </p>
                <p className="text-muted">
                  MediLink est un livrable universitaire d’ingénierie logicielle. Il ne constitue pas un dispositif médical certifié ou homologué pour la prise en charge clinique réelle sans audit réglementaire indépendant.
                </p>
                <p className="text-muted">
                  L’intégralité des cliniques, praticiens, patients, dossiers médicaux, prescriptions et transactions en dirhams (MAD) présents dans l’environnement de démonstration sont strictement fictifs. Aucun numéro de carte bancaire réel n’est collecté et aucune transaction financière réelle n’est exécutée.
                </p>
              </div>
            </div>
          </div>

          <div className="mt-8 flex flex-wrap gap-3">
            <Link
              to="/recherche"
              className="inline-flex h-10 items-center rounded-control bg-cobalt px-4 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
            >
              Explorer les disponibilités
            </Link>
            <Link
              to="/connexion"
              className="inline-flex h-10 items-center rounded-control border border-rule px-4 text-sm font-medium text-ink transition-colors duration-150 hover:bg-mist"
            >
              Tester les cinq espaces métiers
            </Link>
          </div>
        </div>
      </div>
    </PublicLayout>
  );
}
