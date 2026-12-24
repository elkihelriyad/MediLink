import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  CalendarPlus,
  CreditCard,
  Download,
  ShieldCheck,
  UserPlus,
  Video,
} from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { StatusPill } from '../components/ui/StatusPill';
import { DataStateView } from '../components/ui/DataStateView';
import {
  apiDownloadBlob,
  apiRequest,
  formatAuditActionFr,
  formatDateFr,
  formatDateTimeFr,
  formatMad,
} from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type {
  AppointmentDto,
  AuditLogDto,
  DependentDto,
  PrescriptionDto,
} from '../types/api';

export function PatientDashboardPage() {
  const { user } = useAuthStore();
  const navigate = useNavigate();

  const [appointments, setAppointments] = useState<AppointmentDto[]>([]);
  const [prescriptions, setPrescriptions] = useState<PrescriptionDto[]>([]);
  const [dependents, setDependents] = useState<DependentDto[]>([]);
  const [waitlist, setWaitlist] = useState<any[]>([]);
  const [auditLogs, setAuditLogs] = useState<AuditLogDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [showAddMinor, setShowAddMinor] = useState(false);
  const [minorFirst, setMinorFirst] = useState('');
  const [minorLast, setMinorLast] = useState(user?.lastName || '');
  const [minorBirth, setMinorBirth] = useState('');
  const [minorRelation] = useState('Enfant mineur');
  const [minorDelegateEmail, setMinorDelegateEmail] = useState('');

  async function loadAll() {
    setLoading(true);
    setError(null);
    try {
      const [appts, rxs, deps, wl, audits] = await Promise.all([
        apiRequest<AppointmentDto[]>('/api/v1/appointments'),
        apiRequest<PrescriptionDto[]>('/api/v1/prescriptions'),
        apiRequest<DependentDto[]>('/api/v1/patients/me/dependents'),
        apiRequest<any[]>('/api/v1/waitlist'),
        apiRequest<AuditLogDto[]>('/api/v1/patients/me/audit-trail'),
      ]);
      setAppointments(appts);
      setPrescriptions(rxs);
      setDependents(deps);
      setWaitlist(wl);
      setAuditLogs(audits);
    } catch (err: any) {
      setError(err.message || 'Impossible de charger votre tableau de bord.');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadAll();
  }, []);

  async function handleAddMinor(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('/api/v1/patients/me/dependents', {
        method: 'POST',
        body: JSON.stringify({
          firstName: minorFirst,
          lastName: minorLast,
          birthDate: minorBirth,
          relationship: minorRelation,
          delegatedToEmail: minorDelegateEmail || null,
        }),
      });
      setShowAddMinor(false);
      setMinorFirst('');
      setMinorBirth('');
      loadAll();
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleToggleDelegation(depId: string, nextActive: boolean) {
    await apiRequest(`/api/v1/patients/me/dependents/${depId}/delegation?active=${nextActive}`, {
      method: 'PATCH',
    });
    loadAll();
  }

  async function handleAcceptWaitlist(waitlistId: string) {
    try {
      const booked = await apiRequest<AppointmentDto>(`/api/v1/waitlist/${waitlistId}/accept`, {
        method: 'POST',
      });
      navigate(`/paiement/${booked.id}`);
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleCancel(apptId: string) {
    if (!window.confirm('Confirmer l’annulation de ce rendez-vous ?')) return;
    try {
      await apiRequest(`/api/v1/appointments/${apptId}/cancel`, {
        method: 'POST',
        body: JSON.stringify({ reason: 'Annulation depuis l’espace patient' }),
      });
      loadAll();
    } catch (err: any) {
      alert(err.message);
    }
  }

  const upcoming = appointments
    .filter((a) => ['LOCKED', 'CONFIRMED', 'IN_PROGRESS'].includes(a.status))
    .sort((a, b) => a.startTime.localeCompare(b.startTime));

  const primaryNext = upcoming[0] || null;
  const activeOffers = waitlist.filter((w) => w.status === 'OFFERED');

  return (
    <WorkspaceLayout
      title={`Bonjour ${user?.firstName || ''}`}
      subtitle="Consultez votre prochain rendez-vous, vos ordonnances signées et les accès à votre dossier médical."
      actions={
        <Link
          to="/recherche"
          className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
        >
          <CalendarPlus className="h-4 w-4" strokeWidth={1.75} />
          <span>Prendre rendez-vous</span>
        </Link>
      }
    >
      {loading || error ? (
        <DataStateView loading={loading} error={error} onRetry={loadAll} />
      ) : (
        <div className="space-y-6">
          {/* Offre prioritaire de liste d'attente (10 min) */}
          {activeOffers.map((offer) => (
            <div
              key={offer.id}
              className="rounded-card border border-status-warn bg-status-warn-bg p-5 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between"
            >
              <div>
                <p className="text-sm font-semibold text-status-warn">
                  Créneau libéré réservé en priorité pendant 10 minutes
                </p>
                <p className="mt-0.5 text-sm text-ink">
                  {offer.doctorName} ({offer.clinicName}), {formatDateTimeFr(offer.offeredStartTime)}
                </p>
              </div>
              <button
                type="button"
                onClick={() => handleAcceptWaitlist(offer.id)}
                className="h-10 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
              >
                Accepter ce créneau
              </button>
            </div>
          ))}

          {/* BLOC PRIORITAIRE : PROCHAIN RENDEZ-VOUS (GUIDE.md 03-Dashboard-Patient) */}
          <div className="grid gap-6 lg:grid-cols-12">
            <section className="lg:col-span-7 rounded-card border border-rule bg-paper p-6 flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between gap-3">
                  <h2 className="font-display text-lg font-bold text-ink">
                    Prochain rendez-vous
                  </h2>
                  {primaryNext && <StatusPill status={primaryNext.status} />}
                </div>

                {primaryNext ? (
                  <div className="mt-5 rounded-control bg-mist p-5">
                    <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                      <div>
                        <p className="font-display text-xl font-bold text-ink">
                          {primaryNext.doctorName}
                        </p>
                        <p className="text-sm text-muted">{primaryNext.doctorSpecialty}</p>
                        <p className="mt-2 text-sm font-medium text-ink">
                          {primaryNext.clinicName} ({primaryNext.clinicCity})
                        </p>
                        {primaryNext.dependentName && (
                          <p className="mt-1 text-xs font-medium text-cobalt">
                            Pour le proche : {primaryNext.dependentName}
                          </p>
                        )}
                      </div>
                      <div className="text-left sm:text-right">
                        <p className="font-mono text-sm font-semibold text-ink tabular-nums">
                          {formatDateTimeFr(primaryNext.startTime)}
                        </p>
                        <p className="mt-1 text-xs text-muted">
                          {primaryNext.mode === 'VIDEO'
                            ? 'Téléconsultation vidéo'
                            : 'Consultation en clinique'}
                        </p>
                        <p className="mt-1 text-sm font-semibold text-ink tabular-nums">
                          {formatMad(primaryNext.feeMad)}
                        </p>
                      </div>
                    </div>

                    <div className="mt-5 pt-4 border-t border-rule flex flex-wrap items-center gap-2.5">
                      {primaryNext.status === 'LOCKED' && (
                        <Link
                          to={`/paiement/${primaryNext.id}`}
                          className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
                        >
                          <CreditCard className="h-4 w-4" strokeWidth={1.75} />
                          <span>Finaliser le règlement (verrou 5 min)</span>
                        </Link>
                      )}
                      {primaryNext.mode === 'VIDEO' && primaryNext.status !== 'LOCKED' && (
                        <Link
                          to={`/teleconsultation/${primaryNext.id}`}
                          className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
                        >
                          <Video className="h-4 w-4" strokeWidth={1.75} />
                          <span>Rejoindre la salle de téléconsultation</span>
                        </Link>
                      )}
                      <button
                        type="button"
                        onClick={() => handleCancel(primaryNext.id)}
                        className="inline-flex h-10 items-center rounded-control border border-rule bg-paper px-3.5 text-sm text-ink hover:bg-mist"
                      >
                        Annuler le rendez-vous
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="mt-4">
                    <DataStateView
                      empty
                      emptyTitle="Aucun rendez-vous programmé"
                      emptyDescription="Trouvez un praticien disponible en présentiel ou en téléconsultation vidéo."
                      actionLabel="Rechercher un créneau"
                      onAction={() => navigate('/recherche')}
                    />
                  </div>
                )}
              </div>

              {upcoming.length > 1 && (
                <div className="mt-5 pt-4 border-t border-rule">
                  <p className="text-xs font-semibold text-muted mb-2.5">
                    Rendez-vous suivants ({upcoming.length - 1})
                  </p>
                  <ul className="space-y-2">
                    {upcoming.slice(1, 4).map((appt) => (
                      <li
                        key={appt.id}
                        className="flex items-center justify-between gap-3 text-sm py-1.5"
                      >
                        <div className="min-w-0">
                          <span className="font-medium text-ink">{appt.doctorName}</span>
                          <span className="ml-2 text-xs text-muted">{appt.clinicName}</span>
                        </div>
                        <div className="flex items-center gap-2.5 shrink-0">
                          {appt.mode === 'VIDEO' && appt.status !== 'LOCKED' && (
                            <Link
                              to={`/teleconsultation/${appt.id}`}
                              className="inline-flex items-center gap-1 rounded-control bg-mist px-2.5 py-1 text-xs font-medium text-cobalt hover:bg-cobalt hover:text-paper transition-colors duration-150"
                            >
                              <Video className="h-3.5 w-3.5" />
                              <span>Salle vidéo</span>
                            </Link>
                          )}
                          <span className="text-xs text-muted tabular-nums">
                            {formatDateTimeFr(appt.startTime)}
                          </span>
                        </div>
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </section>

            {/* ACCES RAPIDE DOCUMENTS & ORDONNANCES */}
            <section className="lg:col-span-5 rounded-card border border-rule bg-paper p-6 flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between">
                  <h2 className="font-display text-lg font-bold text-ink">
                    Ordonnances et dossier
                  </h2>
                  <Link
                    to="/dossiers"
                    className="text-sm font-medium text-cobalt hover:text-deep"
                  >
                    Ouvrir mon dossier
                  </Link>
                </div>

                <div className="mt-4 space-y-3">
                  {prescriptions.length === 0 ? (
                    <p className="rounded-control bg-mist p-4 text-sm text-muted">
                      Aucune ordonnance numérique émise pour le moment.
                    </p>
                  ) : (
                    prescriptions.slice(0, 3).map((rx) => (
                      <div
                        key={rx.id}
                        className="rounded-control bg-mist p-4 flex items-center justify-between gap-3"
                      >
                        <div className="min-w-0">
                          <p className="text-sm font-semibold text-ink truncate">
                            {rx.doctorName} (v{rx.versionNumber})
                          </p>
                          <p className="text-xs text-muted tabular-nums">
                            {formatDateFr(rx.createdAt)}, {rx.lines.length} médicament(s)
                          </p>
                        </div>
                        <button
                          type="button"
                          onClick={() =>
                            apiDownloadBlob(
                              `/api/v1/prescriptions/${rx.id}/pdf`,
                              `ordonnance-v${rx.versionNumber}.pdf`
                            )
                          }
                          className="inline-flex h-9 items-center gap-1.5 rounded-control bg-paper border border-rule px-3 text-xs font-medium text-ink hover:bg-cobalt hover:text-paper transition-colors duration-150 shrink-0"
                        >
                          <Download className="h-3.5 w-3.5" />
                          <span>PDF</span>
                        </button>
                      </div>
                    ))
                  )}
                </div>
              </div>

              <div className="mt-5 pt-4 border-t border-rule flex items-center justify-between text-sm">
                <Link to="/ordonnances" className="font-medium text-cobalt hover:text-deep">
                  Toutes mes prescriptions ({prescriptions.length})
                </Link>
                <Link to="/transactions" className="font-medium text-muted hover:text-ink">
                  Reçus MAD
                </Link>
              </div>
            </section>
          </div>

          {/* COMPTES LIES / PROCHES MINEURS (Exigence A3 & RG3) + TRACABILITE ACCES (Exigence D6) */}
          <div className="grid gap-6 lg:grid-cols-12">
            <section className="lg:col-span-6 rounded-card border border-rule bg-paper p-6">
              <div className="flex items-center justify-between gap-3">
                <div>
                  <h2 className="font-display text-lg font-bold text-ink">
                    Proches mineurs rattachés
                  </h2>
                  <p className="text-xs text-muted">
                    Gérez les rendez-vous de vos enfants avec délégation révocable.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setShowAddMinor((v) => !v)}
                  className="inline-flex h-9 items-center gap-1.5 rounded-control border border-rule px-3 text-xs font-medium text-ink hover:bg-mist"
                >
                  <UserPlus className="h-3.5 w-3.5" />
                  <span>Ajouter un mineur</span>
                </button>
              </div>

              {showAddMinor && (
                <form onSubmit={handleAddMinor} className="mt-4 rounded-control bg-mist p-4 space-y-3">
                  <div className="grid gap-2.5 sm:grid-cols-2">
                    <input
                      type="text"
                      required
                      placeholder="Prénom de l’enfant"
                      value={minorFirst}
                      onChange={(e) => setMinorFirst(e.target.value)}
                      className="h-10 rounded-control border border-rule bg-paper px-3 text-sm"
                    />
                    <input
                      type="text"
                      required
                      placeholder="Nom"
                      value={minorLast}
                      onChange={(e) => setMinorLast(e.target.value)}
                      className="h-10 rounded-control border border-rule bg-paper px-3 text-sm"
                    />
                  </div>
                  <div className="grid gap-2.5 sm:grid-cols-2">
                    <input
                      type="date"
                      required
                      value={minorBirth}
                      onChange={(e) => setMinorBirth(e.target.value)}
                      className="h-10 rounded-control border border-rule bg-paper px-3 text-sm"
                    />
                    <input
                      type="email"
                      placeholder="E-mail co-parent délégué (optionnel)"
                      value={minorDelegateEmail}
                      onChange={(e) => setMinorDelegateEmail(e.target.value)}
                      className="h-10 rounded-control border border-rule bg-paper px-3 text-sm"
                    />
                  </div>
                  <div className="flex justify-end gap-2">
                    <button
                      type="button"
                      onClick={() => setShowAddMinor(false)}
                      className="h-9 rounded-control px-3 text-xs text-muted"
                    >
                      Annuler
                    </button>
                    <button
                      type="submit"
                      className="h-9 rounded-control bg-cobalt px-4 text-xs font-medium text-paper"
                    >
                      Rattacher le proche
                    </button>
                  </div>
                </form>
              )}

              <div className="mt-4 divide-y divide-rule">
                {dependents.length === 0 ? (
                  <p className="py-4 text-sm text-muted">Aucun proche rattaché.</p>
                ) : (
                  dependents.map((dep) => (
                    <div
                      key={dep.id}
                      className="py-3 flex flex-wrap items-center justify-between gap-3"
                    >
                      <div>
                        <p className="text-sm font-semibold text-ink">
                          {dep.firstName} {dep.lastName}
                        </p>
                        <p className="text-xs text-muted">
                          {dep.relationship}, né(e) le {formatDateFr(dep.birthDate)}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => handleToggleDelegation(dep.id, !dep.delegationActive)}
                        className="rounded-control border border-rule px-2.5 py-1 text-xs font-medium text-ink hover:bg-mist"
                      >
                        {dep.delegationActive ? 'Délégation active' : 'Délégation révoquée'}
                      </button>
                    </div>
                  ))
                )}
              </div>
            </section>

            <section className="lg:col-span-6 rounded-card border border-rule bg-paper p-6">
              <div className="flex items-center justify-between gap-3">
                <div>
                  <h2 className="font-display text-lg font-bold text-ink">
                    Traçabilité des accès à mon dossier
                  </h2>
                  <p className="text-xs text-muted">
                    Chaque consultation ou modification est inscrite dans le journal chaîné SHA-256.
                  </p>
                </div>
                <ShieldCheck className="h-5 w-5 text-cobalt shrink-0" strokeWidth={1.75} />
              </div>

              <div className="mt-4 divide-y divide-rule">
                {auditLogs.slice(0, 4).map((log) => (
                  <div key={log.id} className="py-2.5 flex items-start justify-between gap-3 text-xs">
                    <div className="min-w-0">
                      <p className="font-medium text-ink">{formatAuditActionFr(log.action)}</p>
                      <p className="text-muted truncate">
                        {log.actorEmail || 'Système MediLink'}
                      </p>
                    </div>
                    <span className="text-muted tabular-nums shrink-0">
                      {formatDateTimeFr(log.occurredAt)}
                    </span>
                  </div>
                ))}
                {auditLogs.length === 0 && (
                  <p className="py-4 text-sm text-muted">Aucun événement enregistré.</p>
                )}
              </div>
            </section>
          </div>
        </div>
      )}
    </WorkspaceLayout>
  );
}
