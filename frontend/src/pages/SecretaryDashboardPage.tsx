import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { CalendarPlus, Check, CreditCard, ShieldCheck, UserX } from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { StatusPill } from '../components/ui/StatusPill';
import { DataStateView } from '../components/ui/DataStateView';
import { apiRequest, formatDateTimeFr, formatMad } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type { AppointmentDto } from '../types/api';

export function SecretaryDashboardPage() {
  const { user } = useAuthStore();
  const clinic = user?.clinicMemberships?.[0];

  const [appointments, setAppointments] = useState<AppointmentDto[]>([]);
  const [waitlist, setWaitlist] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  async function loadDesk() {
    setLoading(true);
    setError(null);
    try {
      const clinicQuery = clinic ? `?clinicId=${clinic.clinicId}` : '';
      const [appts, wl] = await Promise.all([
        apiRequest<AppointmentDto[]>(`/api/v1/appointments${clinicQuery}`),
        apiRequest<any[]>(`/api/v1/waitlist${clinicQuery}`),
      ]);
      setAppointments(appts);
      setWaitlist(wl);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadDesk();
  }, []);

  async function updateArrivalStatus(id: string, status: string) {
    try {
      await apiRequest(`/api/v1/appointments/${id}/status?status=${status}`, {
        method: 'PATCH',
      });
      loadDesk();
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function settleAtDesk(appt: AppointmentDto) {
    try {
      await apiRequest('/api/v1/payments/checkout', {
        method: 'POST',
        body: JSON.stringify({
          appointmentId: appt.id,
          idempotencyKey: `desk-${appt.id}`,
          simulationScenario: 'APPROVE',
          holderDisplayName: appt.patientName,
          maskedTestLast4: '0000',
        }),
      });
      loadDesk();
    } catch (err: any) {
      alert(err.message);
    }
  }

  return (
    <WorkspaceLayout
      title={`Accueil, ${clinic?.clinicName || 'Établissement'}`}
      subtitle="Gestion administrative des arrivées, encaissement au guichet et suivi de la liste d’attente."
      actions={
        <Link
          to="/recherche"
          className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
        >
          <CalendarPlus className="h-4 w-4" strokeWidth={1.75} />
          <span>Planifier un rendez-vous</span>
        </Link>
      }
    >
      <div className="mb-5 rounded-control bg-paper border border-rule px-4 py-3 flex items-center gap-2.5 text-xs text-muted">
        <ShieldCheck className="h-4 w-4 text-cobalt shrink-0" />
        <span>
          Secret médical actif (règle RG2) : ce poste affiche uniquement les coordonnées administratives, horaires et règlements, sans aucun motif ni dossier clinique.
        </span>
      </div>

      {loading || error ? (
        <DataStateView loading={loading} error={error} onRetry={loadDesk} />
      ) : (
        <div className="space-y-6">
          <section className="rounded-card border border-rule bg-paper overflow-hidden">
            <div className="px-6 py-4 border-b border-rule flex items-center justify-between">
              <h2 className="font-display text-lg font-bold text-ink">
                Registre des rendez-vous de l’établissement
              </h2>
              <span className="text-xs font-medium text-muted tabular-nums">
                {appointments.length} entrée(s)
              </span>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-rule bg-mist text-xs font-medium text-muted">
                  <tr>
                    <th className="px-6 py-3">Horaire</th>
                    <th className="px-4 py-3">Patient</th>
                    <th className="px-4 py-3">Praticien</th>
                    <th className="px-4 py-3">Statut</th>
                    <th className="px-4 py-3 text-right">Montant</th>
                    <th className="px-6 py-3 text-right">Actions guichet</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-rule">
                  {appointments.map((a) => (
                    <tr key={a.id} className="hover:bg-mist/50">
                      <td className="px-6 py-3.5 font-mono text-xs text-ink tabular-nums whitespace-nowrap">
                        {formatDateTimeFr(a.startTime)}
                      </td>
                      <td className="px-4 py-3.5 font-medium text-ink">
                        {a.dependentName ? `${a.dependentName} (${a.patientName})` : a.patientName}
                      </td>
                      <td className="px-4 py-3.5 text-muted">{a.doctorName}</td>
                      <td className="px-4 py-3.5">
                        <StatusPill status={a.status} />
                      </td>
                      <td className="px-4 py-3.5 text-right font-medium text-ink tabular-nums whitespace-nowrap">
                        {formatMad(a.feeMad)}
                      </td>
                      <td className="px-6 py-3.5 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          {a.paymentStatus !== 'PAID' && a.status !== 'CANCELLED' && (
                            <button
                              type="button"
                              onClick={() => settleAtDesk(a)}
                              className="inline-flex h-8 items-center gap-1 rounded-control bg-cobalt px-2.5 text-xs font-medium text-paper hover:bg-deep"
                            >
                              <CreditCard className="h-3.5 w-3.5" />
                              <span>Encaisser</span>
                            </button>
                          )}
                          {a.status === 'CONFIRMED' && (
                            <>
                              <button
                                type="button"
                                onClick={() => updateArrivalStatus(a.id, 'IN_PROGRESS')}
                                className="inline-flex h-8 items-center gap-1 rounded-control border border-rule bg-paper px-2.5 text-xs font-medium text-ink hover:bg-mist"
                              >
                                <Check className="h-3.5 w-3.5 text-status-ok" />
                                <span>Arrivé</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => updateArrivalStatus(a.id, 'NO_SHOW')}
                                className="inline-flex h-8 items-center gap-1 rounded-control border border-rule bg-paper px-2.5 text-xs text-muted hover:bg-mist"
                              >
                                <UserX className="h-3.5 w-3.5" />
                                <span>Absent</span>
                              </button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          <section className="rounded-card border border-rule bg-paper p-6">
            <h2 className="font-display text-lg font-bold text-ink">
              Liste d’attente de la clinique ({waitlist.length})
            </h2>
            {waitlist.length === 0 ? (
              <p className="mt-2 text-sm text-muted">
                Aucune demande en liste d’attente pour cet établissement.
              </p>
            ) : (
              <div className="mt-3 divide-y divide-rule text-sm">
                {waitlist.map((w) => (
                  <div key={w.id} className="py-2.5 flex items-center justify-between gap-4">
                    <div>
                      <span className="font-medium text-ink">{w.patientName}</span>
                      <span className="ml-2 text-xs text-muted">
                        pour {w.doctorName}, souhaité le {w.preferredDate}
                      </span>
                    </div>
                    <StatusPill status={w.status} />
                  </div>
                ))}
              </div>
            )}
          </section>
        </div>
      )}
    </WorkspaceLayout>
  );
}
