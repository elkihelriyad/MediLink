import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Calendar, Clock, FileCheck2, FileText, Video } from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { StatusPill } from '../components/ui/StatusPill';
import { DataStateView } from '../components/ui/DataStateView';
import { apiRequest, formatTimeFr } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type { AppointmentDto } from '../types/api';

interface WaitingQueueItem {
  sessionId: string;
  appointmentId: string;
  roomCode: string;
  patientName: string;
  patientUserId: string;
  clinicName: string;
  waitingSeconds: number;
}

export function DoctorDashboardPage() {
  const { user } = useAuthStore();
  const [todayAppointments, setTodayAppointments] = useState<AppointmentDto[]>([]);
  const [waitingQueue, setWaitingQueue] = useState<WaitingQueueItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  async function loadDay() {
    setLoading(true);
    setError(null);
    try {
      const now = new Date();
      const start = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 0, 0, 0);
      const end = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 7, 23, 59, 59);
      const toLocalIso = (d: Date) =>
        `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(
          d.getDate()
        ).padStart(2, '0')}T${String(d.getHours()).padStart(2, '0')}:${String(
          d.getMinutes()
        ).padStart(2, '0')}:00`;

      const [appts, queue] = await Promise.all([
        apiRequest<AppointmentDto[]>(
          `/api/v1/appointments?from=${toLocalIso(start)}&to=${toLocalIso(end)}`
        ),
        apiRequest<WaitingQueueItem[]>('/api/v1/teleconsultations/waiting-queue'),
      ]);
      setTodayAppointments(appts);
      setWaitingQueue(queue);
    } catch (err: any) {
      setError(err.message || 'Erreur lors du chargement de la journée.');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadDay();

    const token = useAuthStore.getState().accessToken;
    if (!token) return;
    const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const ws = new WebSocket(
      `${proto}//${(import.meta as any).env?.VITE_WS_HOST || window.location.host}/ws/teleconsultation?scope=doctor-queue&token=${encodeURIComponent(token)}`
    );
    ws.onmessage = (evt) => {
      try {
        const msg = JSON.parse(evt.data);
        if (msg.type === 'QUEUE_UPDATED') {
          apiRequest<WaitingQueueItem[]>('/api/v1/teleconsultations/waiting-queue')
            .then(setWaitingQueue)
            .catch(() => {});
        }
      } catch {
        // ignore malformed message
      }
    };
    return () => {
      ws.close();
    };
  }, []);

  const todayPrefix = new Date().toISOString().slice(0, 10);
  const strictlyToday = todayAppointments.filter((a) => a.startTime.startsWith(todayPrefix));
  const displayList = strictlyToday.length > 0 ? strictlyToday : todayAppointments;

  return (
    <WorkspaceLayout
      title={`Dr ${user?.firstName || ''} ${user?.lastName || ''}`}
      subtitle="Feuille de route clinique multi-établissements et salle d’attente virtuelle en direct."
      actions={
        <Link
          to="/agenda"
          className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
        >
          <Calendar className="h-4 w-4" strokeWidth={1.75} />
          <span>Ouvrir l’agenda clinique</span>
        </Link>
      }
    >
      {loading || error ? (
        <DataStateView loading={loading} error={error} onRetry={loadDay} />
      ) : (
        <div className="grid gap-6 lg:grid-cols-12">
          <section className="lg:col-span-8 rounded-card border border-rule bg-paper p-6">
            <div className="flex items-center justify-between gap-3 pb-4 border-b border-rule">
              <div>
                <h2 className="font-display text-lg font-bold text-ink">
                  Programme des consultations ({strictlyToday.length > 0 ? 'aujourd’hui' : '7 prochains jours'})
                </h2>
                <p className="text-xs text-muted">
                  L’établissement de rattachement est affiché en regard de chaque plage horaire.
                </p>
              </div>
              <span className="rounded-full bg-mist px-3 py-1 text-xs font-semibold text-ink tabular-nums">
                {displayList.length} créneau(x)
              </span>
            </div>

            {displayList.length === 0 ? (
              <div className="mt-4">
                <DataStateView
                  empty
                  emptyTitle="Aucune consultation planifiée sur cette plage"
                  emptyDescription="Consultez votre agenda hebdomadaire pour gérer vos disponibilités."
                />
              </div>
            ) : (
              <div className="divide-y divide-rule">
                {displayList.map((appt) => (
                  <div
                    key={appt.id}
                    className="py-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between"
                  >
                    <div className="flex items-start gap-4 min-w-0">
                      <div className="w-28 shrink-0">
                        <p className="font-mono text-sm font-bold text-ink tabular-nums">
                          {formatTimeFr(appt.startTime)} à {formatTimeFr(appt.endTime)}
                        </p>
                        <span className="mt-1 inline-block rounded bg-mist px-2 py-0.5 text-xs font-semibold text-cobalt">
                          {appt.clinicCode} · {appt.clinicCity}
                        </span>
                      </div>

                      <div className="min-w-0">
                        <div className="flex flex-wrap items-center gap-2">
                          <p className="text-sm font-bold text-ink">
                            {appt.dependentName
                              ? `${appt.dependentName} (repr. ${appt.patientName})`
                              : appt.patientName}
                          </p>
                          <StatusPill status={appt.status} />
                        </div>
                        <p className="mt-0.5 text-xs text-muted">{appt.clinicName}</p>
                        {appt.reason && (
                          <p className="mt-1 text-xs text-ink truncate max-w-md">
                            Motif : {appt.reason}
                          </p>
                        )}
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-2 shrink-0">
                      <Link
                        to={`/dossiers/${appt.patientUserId}`}
                        className="inline-flex h-9 items-center gap-1.5 rounded-control border border-rule px-3 text-xs font-medium text-ink hover:bg-mist"
                      >
                        <FileText className="h-3.5 w-3.5" />
                        <span>Dossier</span>
                      </Link>
                      <Link
                        to={`/ordonnances?patientId=${appt.patientUserId}`}
                        className="inline-flex h-9 items-center gap-1.5 rounded-control border border-rule px-3 text-xs font-medium text-ink hover:bg-mist"
                      >
                        <FileCheck2 className="h-3.5 w-3.5" />
                        <span>Prescrire</span>
                      </Link>
                      {appt.mode === 'VIDEO' && (
                        <Link
                          to={`/teleconsultation/${appt.id}`}
                          className="inline-flex h-9 items-center gap-1.5 rounded-control bg-cobalt px-3.5 text-xs font-medium text-paper hover:bg-deep"
                        >
                          <Video className="h-3.5 w-3.5" />
                          <span>Ouvrir la salle</span>
                        </Link>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </section>

          {/* SALLE D'ATTENTE VIRTUELLE EN DIRECT (Exigence C2) */}
          <section className="lg:col-span-4 space-y-6">
            <div className="rounded-card bg-night p-6 text-paper">
              <div className="flex items-center justify-between">
                <h2 className="font-display text-lg font-bold text-paper">
                  Salle d’attente virtuelle
                </h2>
                <span className="rounded-full bg-[var(--color-night-surface)] px-2.5 py-0.5 text-xs font-semibold text-paper tabular-nums">
                  {waitingQueue.length} connecté(s)
                </span>
              </div>
              <p className="mt-1 text-xs text-[var(--color-night-muted)]">
                Patients ayant validé leur pré-test audio/vidéo et prêts pour l’admission WebRTC.
              </p>

              <div className="mt-5 space-y-3">
                {waitingQueue.length === 0 ? (
                  <p className="rounded-control bg-[var(--color-night-surface)] p-4 text-xs text-[var(--color-night-muted)]">
                    Aucun patient n’est actuellement en attente dans la salle virtuelle.
                  </p>
                ) : (
                  waitingQueue.map((item) => (
                    <div
                      key={item.sessionId}
                      className="rounded-control bg-[var(--color-night-surface)] p-4 space-y-3"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div>
                          <p className="text-sm font-semibold text-paper">{item.patientName}</p>
                          <p className="text-xs text-[var(--color-night-muted)]">{item.clinicName}</p>
                        </div>
                        <span className="inline-flex items-center gap-1 rounded bg-night px-2 py-0.5 text-xs text-[var(--color-night-muted)] tabular-nums">
                          <Clock className="h-3 w-3" />
                          {Math.max(1, Math.round(item.waitingSeconds / 60))} min
                        </span>
                      </div>
                      <Link
                        to={`/teleconsultation/${item.appointmentId}`}
                        className="inline-flex h-9 w-full items-center justify-center gap-2 rounded-control bg-cobalt text-xs font-semibold text-paper hover:bg-deep"
                      >
                        <Video className="h-3.5 w-3.5" />
                        <span>Admettre en téléconsultation</span>
                      </Link>
                    </div>
                  ))
                )}
              </div>
            </div>

            <div className="rounded-card border border-rule bg-paper p-5">
              <h3 className="font-display text-base font-bold text-ink">
                Établissements d’exercice
              </h3>
              <ul className="mt-3 space-y-2 text-sm">
                {user?.clinicMemberships?.map((cm) => (
                  <li
                    key={cm.clinicId}
                    className="flex items-center justify-between rounded-control bg-mist px-3 py-2"
                  >
                    <span className="font-medium text-ink">{cm.clinicName}</span>
                    <span className="font-mono text-xs text-cobalt">{cm.clinicCode}</span>
                  </li>
                ))}
              </ul>
            </div>
          </section>
        </div>
      )}
    </WorkspaceLayout>
  );
}
