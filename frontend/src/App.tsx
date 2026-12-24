import React from 'react';
import { Link, Navigate, Route, Routes } from 'react-router-dom';
import { defaultRouteForRole, useAuthStore } from './store/authStore';
import type { SystemRole } from './types/api';
import { HomePage } from './pages/HomePage';
import { AboutCreditsPage } from './pages/AboutCreditsPage';
import {
  ConfirmAttendancePage,
  PublicVerifyPrescriptionPage,
} from './pages/PublicVerifyPrescriptionPage';
import { LoginPage, PasswordRecoveryPage, RegisterPage } from './pages/AuthPages';
import { PatientDashboardPage } from './pages/PatientDashboardPage';
import { DoctorDashboardPage } from './pages/DoctorDashboardPage';
import { SecretaryDashboardPage } from './pages/SecretaryDashboardPage';
import { ClinicAdminDashboardPage } from './pages/ClinicAdminDashboardPage';
import { SuperAdminDashboardPage } from './pages/SuperAdminDashboardPage';
import { AgendaPage } from './pages/AgendaPage';
import { BookingSearchPage, DoctorReservationPage } from './pages/BookingSearchPage';
import { TeleconsultationPage } from './pages/TeleconsultationPage';
import { MedicalRecordPage } from './pages/MedicalRecordPage';
import { PrescriptionsPage } from './pages/PrescriptionsPage';
import {
  PaymentCheckoutPage,
  TransactionsPage,
} from './pages/PaymentAndTransactionsPages';
import {
  AdministrationPage,
  SettingsAndNotificationsPage,
} from './pages/AdministrationAndSettingsPages';
import { PublicLayout } from './components/layout/PublicLayout';

function RequireAuth({
  allowedRoles,
  children,
}: {
  allowedRoles?: SystemRole[];
  children: React.ReactNode;
}) {
  const { user, accessToken } = useAuthStore();
  if (!user || !accessToken) {
    return <Navigate to="/connexion" replace />;
  }
  if (allowedRoles && !allowedRoles.includes(user.primaryRole)) {
    return (
      <PublicLayout>
        <div className="mx-auto max-w-lg px-5 py-20 text-center">
          <div className="rounded-card border border-rule bg-paper p-8 space-y-4">
            <h1 className="font-display text-2xl font-bold text-ink">
              Autorisations insuffisantes (403)
            </h1>
            <p className="text-sm text-muted">
              Votre rôle ({user.primaryRole}) n’est pas habilité à consulter cet espace conformément à la politique de cloisonnement MediLink.
            </p>
            <Link
              to={defaultRouteForRole(user.primaryRole)}
              className="inline-flex h-10 items-center rounded-control bg-cobalt px-5 text-sm font-medium text-paper"
            >
              Retourner à mon espace autorisé
            </Link>
          </div>
        </div>
      </PublicLayout>
    );
  }
  return <>{children}</>;
}

function NotFoundPage() {
  const { user } = useAuthStore();
  return (
    <PublicLayout>
      <div className="mx-auto max-w-lg px-5 py-20 text-center">
        <div className="rounded-card border border-rule bg-paper p-8 space-y-4">
          <p className="text-sm font-semibold text-cobalt">Code <span className="font-mono">404</span></p>
          <h1 className="font-display text-2xl font-bold text-ink">
            Page introuvable
          </h1>
          <p className="text-sm text-muted">
            L’adresse demandée n’existe pas ou a été déplacée au sein du portail MediLink.
          </p>
          <Link
            to={user ? defaultRouteForRole(user.primaryRole) : '/'}
            className="inline-flex h-10 items-center rounded-control bg-cobalt px-5 text-sm font-medium text-paper"
          >
            Retour à l’accueil
          </Link>
        </div>
      </div>
    </PublicLayout>
  );
}

export function App() {
  return (
    <Routes>
      {/* Pages publiques */}
      <Route path="/" element={<HomePage />} />
      <Route path="/a-propos" element={<AboutCreditsPage />} />
      <Route path="/verifier-ordonnance" element={<PublicVerifyPrescriptionPage />} />
      <Route path="/verifier-ordonnance/:code" element={<PublicVerifyPrescriptionPage />} />
      <Route path="/confirmer-presence/:token" element={<ConfirmAttendancePage />} />
      <Route path="/recherche" element={<BookingSearchPage />} />
      <Route path="/reservation/:doctorId" element={<DoctorReservationPage />} />

      {/* Authentification */}
      <Route path="/connexion" element={<LoginPage />} />
      <Route path="/inscription" element={<RegisterPage />} />
      <Route path="/recuperation" element={<PasswordRecoveryPage />} />

      {/* Cinq espaces metiers distincts */}
      <Route
        path="/patient"
        element={
          <RequireAuth allowedRoles={['PATIENT']}>
            <PatientDashboardPage />
          </RequireAuth>
        }
      />
      <Route
        path="/medecin"
        element={
          <RequireAuth allowedRoles={['DOCTOR']}>
            <DoctorDashboardPage />
          </RequireAuth>
        }
      />
      <Route
        path="/secretaire"
        element={
          <RequireAuth allowedRoles={['SECRETARY']}>
            <SecretaryDashboardPage />
          </RequireAuth>
        }
      />
      <Route
        path="/admin-clinique"
        element={
          <RequireAuth allowedRoles={['CLINIC_ADMIN']}>
            <ClinicAdminDashboardPage />
          </RequireAuth>
        }
      />
      <Route
        path="/super-admin"
        element={
          <RequireAuth allowedRoles={['SUPER_ADMIN']}>
            <SuperAdminDashboardPage />
          </RequireAuth>
        }
      />

      {/* Modules fonctionnels */}
      <Route
        path="/agenda"
        element={
          <RequireAuth allowedRoles={['DOCTOR', 'SECRETARY', 'CLINIC_ADMIN', 'SUPER_ADMIN']}>
            <AgendaPage />
          </RequireAuth>
        }
      />
      <Route
        path="/teleconsultation/:appointmentId"
        element={
          <RequireAuth allowedRoles={['PATIENT', 'DOCTOR']}>
            <TeleconsultationPage />
          </RequireAuth>
        }
      />
      <Route
        path="/dossiers"
        element={
          <RequireAuth allowedRoles={['PATIENT', 'DOCTOR']}>
            <MedicalRecordPage />
          </RequireAuth>
        }
      />
      <Route
        path="/dossiers/:patientId"
        element={
          <RequireAuth allowedRoles={['PATIENT', 'DOCTOR']}>
            <MedicalRecordPage />
          </RequireAuth>
        }
      />
      <Route
        path="/ordonnances"
        element={
          <RequireAuth allowedRoles={['PATIENT', 'DOCTOR']}>
            <PrescriptionsPage />
          </RequireAuth>
        }
      />
      <Route
        path="/paiement/:appointmentId"
        element={
          <RequireAuth allowedRoles={['PATIENT', 'SECRETARY', 'CLINIC_ADMIN']}>
            <PaymentCheckoutPage />
          </RequireAuth>
        }
      />
      <Route
        path="/transactions"
        element={
          <RequireAuth>
            <TransactionsPage />
          </RequireAuth>
        }
      />
      <Route
        path="/administration"
        element={
          <RequireAuth allowedRoles={['CLINIC_ADMIN', 'SUPER_ADMIN']}>
            <AdministrationPage />
          </RequireAuth>
        }
      />
      <Route
        path="/parametres"
        element={
          <RequireAuth>
            <SettingsAndNotificationsPage />
          </RequireAuth>
        }
      />
      <Route
        path="/notifications"
        element={
          <RequireAuth>
            <SettingsAndNotificationsPage />
          </RequireAuth>
        }
      />

      {/* Page d'erreur 404 */}
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
