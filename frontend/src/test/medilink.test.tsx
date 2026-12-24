import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { formatMad } from '../lib/api';
import { defaultRouteForRole } from '../store/authStore';
import { StatusPill } from '../components/ui/StatusPill';
import { DataStateView } from '../components/ui/DataStateView';
import { AboutCreditsPage } from '../pages/AboutCreditsPage';
import { LoginPage } from '../pages/AuthPages';

describe('MediLink — Design System, Rôles & Composants Frontend (Vitest)', () => {
  it('formate correctement les montants en dirhams marocains (MAD)', () => {
    const formatted = formatMad(350);
    expect(formatted).toContain('350');
    expect(formatted).toContain('MAD');
  });

  it('associe chacun des 5 rôles à son espace métier dédié', () => {
    expect(defaultRouteForRole('PATIENT')).toBe('/patient');
    expect(defaultRouteForRole('DOCTOR')).toBe('/medecin');
    expect(defaultRouteForRole('SECRETARY')).toBe('/secretaire');
    expect(defaultRouteForRole('CLINIC_ADMIN')).toBe('/admin-clinique');
    expect(defaultRouteForRole('SUPER_ADMIN')).toBe('/super-admin');
    expect(defaultRouteForRole(null)).toBe('/connexion');
  });

  it('affiche les libellés sémantiques français dans StatusPill', () => {
    render(<StatusPill status="LOCKED" />);
    expect(screen.getByText('Verrouillé (5 min)')).toBeInTheDocument();

    render(<StatusPill status="SIGNED" />);
    expect(screen.getByText('Signée immuable')).toBeInTheDocument();
  });

  it('gère les états de chargement, erreur et absence de données dans DataStateView', () => {
    const { rerender } = render(<DataStateView loading />);
    expect(screen.getByRole('status')).toBeInTheDocument();

    rerender(<DataStateView error="Serveur indisponible" />);
    expect(screen.getByRole('alert')).toHaveTextContent('Serveur indisponible');

    rerender(<DataStateView empty emptyTitle="Aucun créneau ouvert" />);
    expect(screen.getByText('Aucun créneau ouvert')).toBeInTheDocument();
  });

  it('présente fidèlement les crédits académiques ENSA Safi et les 6 membres du groupe', () => {
    render(
      <MemoryRouter>
        <AboutCreditsPage />
      </MemoryRouter>
    );
    expect(screen.getByText('PROGRAMMATION JAVA AVANCÉE')).toBeInTheDocument();
    expect(screen.getByText('EL KIHEL Riyad')).toBeInTheDocument();
    expect(screen.getByText('BENYAS Mohamed Ali')).toBeInTheDocument();
    expect(screen.getByText('MOUMNI Walid')).toBeInTheDocument();
    expect(screen.getByText('EL MESSAOUDI Othmane')).toBeInTheDocument();
    expect(screen.getByText('DEBBAGH Khalid')).toBeInTheDocument();
    expect(screen.getByText('AMIR ABDELLAH')).toBeInTheDocument();
  });

  it('affiche le formulaire de connexion accessible avec labels explicites', () => {
    render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>
    );
    expect(screen.getByLabelText('Adresse e-mail')).toBeInTheDocument();
    expect(screen.getByLabelText('Mot de passe')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
  });
});
