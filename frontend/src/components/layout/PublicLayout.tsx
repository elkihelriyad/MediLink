import React, { useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { Menu, X } from 'lucide-react';
import { MediLinkLogo } from '../brand/MediLinkLogo';
import { defaultRouteForRole, useAuthStore } from '../../store/authStore';

interface PublicLayoutProps {
  children: React.ReactNode;
  transparentHeader?: boolean;
}

export function PublicLayout({ children, transparentHeader = false }: PublicLayoutProps) {
  const { user } = useAuthStore();
  const [menuOpen, setMenuOpen] = useState(false);

  return (
    <div className="min-h-screen flex flex-col bg-paper text-ink">
      <header
        className={`${
          transparentHeader
            ? 'bg-paper border-b border-rule'
            : 'bg-paper border-b border-rule'
        } sticky top-0 z-40`}
      >
        <div className="mx-auto flex h-16 max-w-[1240px] items-center justify-between gap-4 px-5 sm:px-8">
          <Link to="/" aria-label="Accueil MediLink" className="shrink-0">
            <MediLinkLogo />
          </Link>

          <nav aria-label="Navigation principale" className="hidden lg:flex items-center gap-7">
            <NavLink
              to="/recherche"
              className={({ isActive }) =>
                `whitespace-nowrap text-sm transition-colors duration-150 ${
                  isActive ? 'text-cobalt font-medium' : 'text-muted hover:text-ink'
                }`
              }
            >
              Praticiens et créneaux
            </NavLink>
            <NavLink
              to="/verifier-ordonnance"
              className={({ isActive }) =>
                `whitespace-nowrap text-sm transition-colors duration-150 ${
                  isActive ? 'text-cobalt font-medium' : 'text-muted hover:text-ink'
                }`
              }
            >
              Vérifier une ordonnance
            </NavLink>
            <NavLink
              to="/a-propos"
              className={({ isActive }) =>
                `whitespace-nowrap text-sm transition-colors duration-150 ${
                  isActive ? 'text-cobalt font-medium' : 'text-muted hover:text-ink'
                }`
              }
            >
              À propos
            </NavLink>
          </nav>

          <div className="hidden lg:flex items-center gap-3 shrink-0">
            {user ? (
              <Link
                to={defaultRouteForRole(user.primaryRole)}
                className="inline-flex h-10 items-center whitespace-nowrap rounded-full bg-cobalt px-5 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
              >
                Mon espace ({user.firstName})
              </Link>
            ) : (
              <>
                <Link
                  to="/connexion"
                  className="inline-flex h-10 items-center whitespace-nowrap rounded-full px-4 text-sm font-medium text-ink transition-colors duration-150 hover:bg-mist"
                >
                  Connexion
                </Link>
                <Link
                  to="/recherche"
                  className="inline-flex h-10 items-center whitespace-nowrap rounded-full bg-cobalt px-5 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
                >
                  Prendre rendez-vous
                </Link>
              </>
            )}
          </div>

          <button
            type="button"
            aria-label={menuOpen ? 'Fermer le menu' : 'Ouvrir le menu'}
            aria-expanded={menuOpen}
            onClick={() => setMenuOpen((v) => !v)}
            className="inline-flex h-11 w-11 items-center justify-center rounded-control text-ink lg:hidden"
          >
            {menuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>

        {menuOpen && (
          <div className="border-t border-rule bg-paper px-5 py-4 lg:hidden">
            <div className="flex flex-col gap-3">
              <Link
                to="/recherche"
                onClick={() => setMenuOpen(false)}
                className="py-2 text-base text-ink"
              >
                Praticiens et créneaux
              </Link>
              <Link
                to="/verifier-ordonnance"
                onClick={() => setMenuOpen(false)}
                className="py-2 text-base text-ink"
              >
                Vérifier une ordonnance
              </Link>
              <Link
                to="/a-propos"
                onClick={() => setMenuOpen(false)}
                className="py-2 text-base text-ink"
              >
                À propos
              </Link>
              <div className="pt-2 flex flex-col gap-2 border-t border-rule">
                {user ? (
                  <Link
                    to={defaultRouteForRole(user.primaryRole)}
                    onClick={() => setMenuOpen(false)}
                    className="inline-flex h-11 items-center justify-center rounded-full bg-cobalt px-5 text-sm font-medium text-paper"
                  >
                    Accéder à mon espace
                  </Link>
                ) : (
                  <>
                    <Link
                      to="/connexion"
                      onClick={() => setMenuOpen(false)}
                      className="inline-flex h-11 items-center justify-center rounded-full border border-rule px-5 text-sm font-medium text-ink"
                    >
                      Connexion
                    </Link>
                    <Link
                      to="/recherche"
                      onClick={() => setMenuOpen(false)}
                      className="inline-flex h-11 items-center justify-center rounded-full bg-cobalt px-5 text-sm font-medium text-paper"
                    >
                      Prendre rendez-vous
                    </Link>
                  </>
                )}
              </div>
            </div>
          </div>
        )}
      </header>

      <main className="flex-1">{children}</main>

      <footer className="border-t border-rule bg-night text-paper">
        <div className="mx-auto max-w-[1240px] px-5 py-12 sm:px-8">
          <div className="grid gap-8 md:grid-cols-3">
            <div>
              <MediLinkLogo variant="light-ink" />
              <p className="mt-3 max-w-sm text-sm text-[var(--color-night-muted)]">
                Plateforme multi-établissements de prise de rendez-vous, téléconsultation sécurisée et dossier médical partagé sous consentement.
              </p>
            </div>

            <div>
              <p className="text-sm font-semibold text-paper">Accès rapides</p>
              <ul className="mt-3 space-y-2 text-sm text-[var(--color-night-muted)]">
                <li>
                  <Link to="/recherche" className="hover:text-paper transition-colors duration-150">
                    Rechercher une disponibilité
                  </Link>
                </li>
                <li>
                  <Link to="/verifier-ordonnance" className="hover:text-paper transition-colors duration-150">
                    Vérifier l’authenticité d’une ordonnance
                  </Link>
                </li>
                <li>
                  <Link to="/connexion" className="hover:text-paper transition-colors duration-150">
                    Portail patient et équipe médicale
                  </Link>
                </li>
              </ul>
            </div>

            <div>
              <p className="text-sm font-semibold text-paper">Cadre académique</p>
              <p className="mt-3 text-sm text-[var(--color-night-muted)]">
                École Nationale des Sciences Appliquées de Safi, Filière Génie Informatique et Intelligence Artificielle, module Programmation Java Avancée.
              </p>
              <Link
                to="/a-propos"
                className="mt-2 inline-block text-sm text-paper underline underline-offset-4"
              >
                Crédits du groupe et mentions de démonstration
              </Link>
            </div>
          </div>
        </div>
      </footer>
    </div>
  );
}
