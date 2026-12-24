import React, { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ChevronLeft,
  ChevronRight,
  Clock,
  Plus,
  Video,
  X,
} from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { StatusPill } from '../components/ui/StatusPill';
import { DataStateView } from '../components/ui/DataStateView';
import { apiRequest, formatDateFr, formatMad, formatTimeFr } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type { AppointmentDto, ClinicDto, DoctorSummaryDto } from '../types/api';

const HOURS = Array.from({ length: 12 }, (_, i) => i + 8); // 08:00 -> 19:00
const HOUR_HEIGHT_PX = 80;
const WEEKDAY_SHORT = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim'];

function startOfIsoWeek(d: Date): Date {
  const copy = new Date(d.getFullYear(), d.getMonth(), d.getDate());
  const day = copy.getDay(); // 0=Sun..6=Sat
  const diff = day === 0 ? -6 : 1 - day;
  copy.setDate(copy.getDate() + diff);
  return copy;
}

function toIsoDate(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(
    d.getDate()
  ).padStart(2, '0')}`;
}

function toLocalDateTimeStr(dateStr: string, hour: number, minute: number): string {
  return `${dateStr}T${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}:00`;
}

function appointmentCardPalette(status: string, selected: boolean): string {
  if (selected) {
    return 'bg-cobalt text-paper border-deep';
  }
  switch (status) {
    case 'CONFIRMED':
    case 'IN_PROGRESS':
      return 'bg-status-ok-bg text-ink border-status-ok';
    case 'LOCKED':
      return 'bg-status-warn-bg text-ink border-status-warn';
    case 'CANCELLED':
    case 'NO_SHOW':
      return 'bg-status-danger-bg text-ink border-status-danger opacity-75';
    default:
      return 'bg-mist text-ink border-rule';
  }
}

export function AgendaPage() {
  const { user } = useAuthStore();
  const [viewMode, setViewMode] = useState<'DAY' | 'WEEK' | 'MONTH'>('WEEK');
  const [anchorDate, setAnchorDate] = useState<Date>(() => new Date());
  const [clinics, setClinics] = useState<ClinicDto[]>([]);
  const [doctors, setDoctors] = useState<DoctorSummaryDto[]>([]);
  const [clinicFilter, setClinicFilter] = useState<string>('');
  const [doctorFilter, setDoctorFilter] = useState<string>('');

  const [appointments, setAppointments] = useState<AppointmentDto[]>([]);
  const [selectedAppt, setSelectedAppt] = useState<AppointmentDto | null>(null);
  const [rescheduleDate, setRescheduleDate] = useState('');
  const [rescheduleTime, setRescheduleTime] = useState('09:00');
  const [feedback, setFeedback] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const [showScheduleForm, setShowScheduleForm] = useState(false);
  const [wsClinicId, setWsClinicId] = useState('');
  const [wsDay, setWsDay] = useState(1);
  const [wsStart, setWsStart] = useState('09:00');
  const [wsEnd, setWsEnd] = useState('13:00');
  const [wsStep] = useState(30);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([
      apiRequest<ClinicDto[]>('/api/v1/public/clinics'),
      apiRequest<DoctorSummaryDto[]>('/api/v1/public/doctors'),
    ])
      .then(([cl, docs]) => {
        setClinics(cl);
        setDoctors(docs);
        if (cl.length > 0) {
          setWsClinicId(user?.clinicMemberships?.[0]?.clinicId || cl[0].id);
        }
      })
      .catch(() => {});
  }, [user]);

  async function loadCalendar() {
    setLoading(true);
    setError(null);
    try {
      const rangeStart = new Date(anchorDate.getFullYear(), anchorDate.getMonth() - 1, 1);
      const rangeEnd = new Date(anchorDate.getFullYear(), anchorDate.getMonth() + 2, 0);
      const params = new URLSearchParams({
        from: `${toIsoDate(rangeStart)}T00:00:00`,
        to: `${toIsoDate(rangeEnd)}T23:59:59`,
      });
      if (clinicFilter) params.set('clinicId', clinicFilter);
      if (doctorFilter) params.set('doctorId', doctorFilter);
      const data = await apiRequest<AppointmentDto[]>(`/api/v1/appointments?${params.toString()}`);
      setAppointments(data);
    } catch (err: any) {
      setError(err.message || 'Impossible de charger l’agenda.');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadCalendar();
  }, [anchorDate, clinicFilter, doctorFilter]);

  const visibleDays = useMemo(() => {
    if (viewMode === 'DAY') {
      return [new Date(anchorDate.getFullYear(), anchorDate.getMonth(), anchorDate.getDate())];
    }
    const monday = startOfIsoWeek(anchorDate);
    return Array.from({ length: 7 }, (_, idx) => {
      const d = new Date(monday);
      d.setDate(monday.getDate() + idx);
      return d;
    });
  }, [anchorDate, viewMode]);

  const miniMonthDays = useMemo(() => {
    const first = new Date(anchorDate.getFullYear(), anchorDate.getMonth(), 1);
    const startMonday = startOfIsoWeek(first);
    return Array.from({ length: 42 }, (_, idx) => {
      const d = new Date(startMonday);
      d.setDate(startMonday.getDate() + idx);
      return d;
    });
  }, [anchorDate]);

  function stepPeriod(delta: number) {
    const next = new Date(anchorDate);
    if (viewMode === 'DAY') next.setDate(next.getDate() + delta);
    else if (viewMode === 'WEEK') next.setDate(next.getDate() + delta * 7);
    else next.setMonth(next.getMonth() + delta);
    setAnchorDate(next);
  }

  async function applyReschedule(appt: AppointmentDto, newStartIso: string) {
    setFeedback(null);
    try {
      const startObj = new Date(newStartIso);
      const endObj = new Date(startObj.getTime() + appt.durationMinutes * 60_000);
      const pad = (n: number) => String(n).padStart(2, '0');
      const newEndIso = `${endObj.getFullYear()}-${pad(endObj.getMonth() + 1)}-${pad(
        endObj.getDate()
      )}T${pad(endObj.getHours())}:${pad(endObj.getMinutes())}:00`;

      const updated = await apiRequest<AppointmentDto>(
        `/api/v1/appointments/${appt.id}/reschedule`,
        {
          method: 'PATCH',
          body: JSON.stringify({
            newStartTime: newStartIso,
            newEndTime: newEndIso,
          }),
        }
      );
      setSelectedAppt(updated);
      setFeedback({
        type: 'ok',
        text: 'Créneau déplacé et validé sans conflit inter-établissements.',
      });
      loadCalendar();
    } catch (err: any) {
      setFeedback({
        type: 'err',
        text: err.message || 'Conflit horaire détecté par le serveur.',
      });
    }
  }

  async function handleDropOnCell(e: React.DragEvent, dayIso: string, hour: number) {
    e.preventDefault();
    const apptId = e.dataTransfer.getData('text/medilink-appt-id');
    if (!apptId) return;
    const appt = appointments.find((a) => a.id === apptId);
    if (!appt) return;
    const targetStart = toLocalDateTimeStr(dayIso, hour, 0);
    await applyReschedule(appt, targetStart);
  }

  async function handleAddDoctorSchedule(e: React.FormEvent) {
    e.preventDefault();
    const docId = user?.doctorId || doctorFilter || doctors[0]?.id;
    if (!docId || !wsClinicId) return;
    try {
      await apiRequest(`/api/v1/doctors/${docId}/schedules`, {
        method: 'POST',
        body: JSON.stringify({
          clinicId: wsClinicId,
          dayOfWeek: Number(wsDay),
          startTime: wsStart,
          endTime: wsEnd,
          slotDurationMinutes: Number(wsStep),
          allowedMode: 'BOTH',
        }),
      });
      setShowScheduleForm(false);
      setFeedback({ type: 'ok', text: 'Plage récurrente ajoutée aux disponibilités.' });
    } catch (err: any) {
      setFeedback({ type: 'err', text: err.message });
    }
  }

  const now = new Date();
  const todayIso = toIsoDate(now);
  const currentMinuteOffset =
    now.getHours() >= 8 && now.getHours() < 20
      ? ((now.getHours() - 8) * 60 + now.getMinutes()) * (HOUR_HEIGHT_PX / 60)
      : null;

  const monthTitle = new Intl.DateTimeFormat('fr-FR', {
    month: 'long',
    year: 'numeric',
  }).format(anchorDate);

  return (
    <WorkspaceLayout
      title="Agenda clinique"
      subtitle="Planification proportionnelle par durée, détection de conflits inter-cliniques et déplacement interactif."
      actions={
        <div className="flex flex-wrap items-center gap-2">
          {user?.primaryRole === 'DOCTOR' && (
            <button
              type="button"
              onClick={() => setShowScheduleForm((v) => !v)}
              className="inline-flex h-10 items-center gap-1.5 rounded-control border border-rule bg-paper px-3.5 text-sm font-medium text-ink hover:bg-mist"
            >
              <Clock className="h-4 w-4" />
              <span>Plages de travail</span>
            </button>
          )}
          <Link
            to="/recherche"
            className="inline-flex h-10 items-center gap-1.5 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
          >
            <Plus className="h-4 w-4" />
            <span>Nouveau rendez-vous</span>
          </Link>
        </div>
      }
    >
      {feedback && (
        <div
          role="status"
          className={`mb-4 rounded-control border px-4 py-3 text-sm flex items-center justify-between ${
            feedback.type === 'ok'
              ? 'border-status-ok bg-status-ok-bg text-status-ok'
              : 'border-status-danger bg-status-danger-bg text-status-danger'
          }`}
        >
          <span>{feedback.text}</span>
          <button type="button" onClick={() => setFeedback(null)} aria-label="Fermer">
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {showScheduleForm && (
        <form
          onSubmit={handleAddDoctorSchedule}
          className="mb-5 rounded-card border border-rule bg-paper p-5 grid gap-3 sm:grid-cols-6 sm:items-end"
        >
          <div className="sm:col-span-2">
            <label className="block text-xs font-medium text-muted mb-1">Établissement</label>
            <select
              value={wsClinicId}
              onChange={(e) => setWsClinicId(e.target.value)}
              className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
            >
              {clinics.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="block text-xs font-medium text-muted mb-1">Jour</label>
            <select
              value={wsDay}
              onChange={(e) => setWsDay(Number(e.target.value))}
              className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
            >
              {WEEKDAY_SHORT.map((lbl, idx) => (
                <option key={lbl} value={idx + 1}>
                  {lbl}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="block text-xs font-medium text-muted mb-1">Début</label>
            <input
              type="time"
              value={wsStart}
              onChange={(e) => setWsStart(e.target.value)}
              className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-muted mb-1">Fin</label>
            <input
              type="time"
              value={wsEnd}
              onChange={(e) => setWsEnd(e.target.value)}
              className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
            />
          </div>
          <button
            type="submit"
            className="h-10 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
          >
            Enregistrer
          </button>
        </form>
      )}

      <div className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-card border border-rule bg-paper p-4">
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setAnchorDate(new Date())}
            className="h-9 rounded-full border border-rule bg-mist px-4 text-xs font-semibold text-cobalt hover:bg-paper"
          >
            Aujourd’hui
          </button>
          <div className="inline-flex items-center rounded-full border border-rule p-0.5">
            <button
              type="button"
              aria-label="Période précédente"
              onClick={() => stepPeriod(-1)}
              className="h-8 w-8 inline-flex items-center justify-center rounded-full text-ink hover:bg-mist"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <button
              type="button"
              aria-label="Période suivante"
              onClick={() => stepPeriod(1)}
              className="h-8 w-8 inline-flex items-center justify-center rounded-full text-ink hover:bg-mist"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
          <h2 className="ml-1 font-display text-lg font-bold capitalize text-ink">
            {monthTitle}
          </h2>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {user?.primaryRole !== 'DOCTOR' && (
            <select
              aria-label="Filtrer par praticien"
              value={doctorFilter}
              onChange={(e) => setDoctorFilter(e.target.value)}
              className="h-9 rounded-full border border-rule bg-paper px-3.5 text-xs text-ink"
            >
              <option value="">Tous les praticiens</option>
              {doctors.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.fullName}
                </option>
              ))}
            </select>
          )}

          <select
            aria-label="Filtrer par établissement"
            value={clinicFilter}
            onChange={(e) => setClinicFilter(e.target.value)}
            className="h-9 rounded-full border border-rule bg-paper px-3.5 text-xs text-ink"
          >
            <option value="">Tous les établissements autorisés</option>
            {clinics.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>

          <div
            role="tablist"
            aria-label="Mode d'affichage du calendrier"
            className="inline-flex rounded-full bg-mist p-1"
          >
            {(['DAY', 'WEEK', 'MONTH'] as const).map((m) => (
              <button
                key={m}
                type="button"
                role="tab"
                aria-selected={viewMode === m}
                onClick={() => setViewMode(m)}
                className={`rounded-full px-3.5 py-1 text-xs font-medium transition-colors duration-150 ${
                  viewMode === m ? 'bg-cobalt text-paper' : 'text-muted hover:text-ink'
                }`}
              >
                {m === 'DAY' ? 'Jour' : m === 'WEEK' ? 'Semaine' : 'Mois'}
              </button>
            ))}
          </div>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-12 items-start">
        {/* Left Sidebar : Mini-calendar + Legend */}
        <aside className="lg:col-span-3 space-y-5">
          <div className="rounded-card border border-rule bg-paper p-5">
            <div className="flex items-center justify-between mb-3">
              <span className="text-sm font-semibold capitalize text-ink">{monthTitle}</span>
              <div className="flex items-center gap-1">
                <button
                  type="button"
                  aria-label="Mois précédent"
                  onClick={() =>
                    setAnchorDate(new Date(anchorDate.getFullYear(), anchorDate.getMonth() - 1, 1))
                  }
                  className="h-7 w-7 inline-flex items-center justify-center rounded-full bg-mist text-cobalt"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  aria-label="Mois suivant"
                  onClick={() =>
                    setAnchorDate(new Date(anchorDate.getFullYear(), anchorDate.getMonth() + 1, 1))
                  }
                  className="h-7 w-7 inline-flex items-center justify-center rounded-full bg-mist text-ink"
                >
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>

            <div className="grid grid-cols-7 text-center text-[11px] font-medium text-muted mb-1.5">
              {WEEKDAY_SHORT.map((d) => (
                <span key={d}>{d.slice(0, 2)}</span>
              ))}
            </div>

            <div className="grid grid-cols-7 gap-1 text-center text-xs tabular-nums">
              {miniMonthDays.map((day) => {
                const iso = toIsoDate(day);
                const inMonth = day.getMonth() === anchorDate.getMonth();
                const isSelected = iso === toIsoDate(anchorDate);
                const isToday = iso === todayIso;
                const hasAppt = appointments.some((a) => a.startTime.startsWith(iso));
                return (
                  <button
                    key={iso}
                    type="button"
                    onClick={() => setAnchorDate(day)}
                    className={`h-8 w-8 mx-auto rounded-full flex flex-col items-center justify-center transition-colors duration-150 ${
                      isSelected
                        ? 'bg-cobalt text-paper font-semibold'
                        : isToday
                        ? 'bg-mist text-cobalt font-semibold'
                        : inMonth
                        ? 'text-ink hover:bg-mist'
                        : 'text-muted/50'
                    }`}
                  >
                    <span>{day.getDate()}</span>
                    {hasAppt && !isSelected && (
                      <span className="h-1 w-1 rounded-full bg-cobalt" />
                    )}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="rounded-card border border-rule bg-paper p-5 space-y-3">
            <h3 className="text-sm font-semibold text-ink">Statuts et ergonomie</h3>
            <ul className="space-y-2 text-xs text-muted">
              <li className="flex items-center justify-between">
                <span>Rendez-vous confirmé</span>
                <StatusPill status="CONFIRMED" />
              </li>
              <li className="flex items-center justify-between">
                <span>Verrou temporaire (5 min)</span>
                <StatusPill status="LOCKED" />
              </li>
              <li className="flex items-center justify-between">
                <span>Annulé / Non honoré</span>
                <StatusPill status="CANCELLED" />
              </li>
            </ul>
            <p className="pt-2 border-t border-rule text-xs text-muted">
              Glissez-déposez un créneau sur une case horaire ou cliquez dessus pour le reprogrammer avec contrôle serveur.
            </p>
          </div>
        </aside>

        {/* Main Proportional Calendar Grid */}
        <section className="lg:col-span-9 rounded-card border border-rule bg-paper overflow-hidden">
          {loading || error ? (
            <div className="p-6">
              <DataStateView loading={loading} error={error} onRetry={loadCalendar} />
            </div>
          ) : viewMode === 'MONTH' ? (
            <div className="p-4">
              <div className="grid grid-cols-7 border-b border-rule pb-2 text-xs font-semibold text-muted">
                {WEEKDAY_SHORT.map((w) => (
                  <div key={w} className="px-2">
                    {w}
                  </div>
                ))}
              </div>
              <div className="grid grid-cols-7 gap-px bg-rule mt-1">
                {miniMonthDays.map((day) => {
                  const iso = toIsoDate(day);
                  const dayAppts = appointments.filter((a) => a.startTime.startsWith(iso));
                  return (
                    <div
                      key={iso}
                      onClick={() => {
                        setAnchorDate(day);
                        setViewMode('DAY');
                      }}
                      className="min-h-[96px] bg-paper p-2 cursor-pointer hover:bg-mist/40"
                    >
                      <span
                        className={`text-xs font-medium tabular-nums ${
                          iso === todayIso
                            ? 'inline-flex h-6 w-6 items-center justify-center rounded-full bg-cobalt text-paper'
                            : 'text-ink'
                        }`}
                      >
                        {day.getDate()}
                      </span>
                      <div className="mt-1 space-y-1">
                        {dayAppts.slice(0, 3).map((a) => (
                          <div
                            key={a.id}
                            onClick={(e) => {
                              e.stopPropagation();
                              setSelectedAppt(a);
                              setRescheduleDate(a.startTime.slice(0, 10));
                              setRescheduleTime(a.startTime.slice(11, 16));
                            }}
                            className="truncate rounded bg-mist px-1.5 py-0.5 text-[11px] font-medium text-ink"
                          >
                            {formatTimeFr(a.startTime)} {a.patientName}
                          </div>
                        ))}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <div className={viewMode === 'WEEK' ? 'min-w-[780px]' : 'min-w-[360px]'}>
                {/* Day Headers */}
                <div
                  className="grid border-b border-rule bg-mist/60"
                  style={{
                    gridTemplateColumns: `72px repeat(${visibleDays.length}, minmax(0, 1fr))`,
                  }}
                >
                  <div className="px-3 py-3 text-xs text-muted">GMT+1</div>
                  {visibleDays.map((day) => {
                    const iso = toIsoDate(day);
                    const isToday = iso === todayIso;
                    const weekday = WEEKDAY_SHORT[(day.getDay() + 6) % 7];
                    return (
                      <div
                        key={iso}
                        className="border-l border-rule px-3 py-3 text-center"
                      >
                        <span
                          className={`text-xs font-semibold ${
                            isToday ? 'text-cobalt' : 'text-muted'
                          }`}
                        >
                          {weekday} {day.getDate()}
                        </span>
                      </div>
                    );
                  })}
                </div>

                {/* Proportional Time Grid */}
                <div
                  className="relative grid"
                  style={{
                    gridTemplateColumns: `72px repeat(${visibleDays.length}, minmax(0, 1fr))`,
                    height: `${HOURS.length * HOUR_HEIGHT_PX}px`,
                  }}
                >
                  {/* Hour Labels Column */}
                  <div className="relative bg-paper">
                    {HOURS.map((hour, idx) => (
                      <div
                        key={hour}
                        style={{ top: `${idx * HOUR_HEIGHT_PX}px`, height: `${HOUR_HEIGHT_PX}px` }}
                        className="absolute inset-x-0 border-b border-rule/60 pr-2 pt-1 text-right font-mono text-[11px] text-muted tabular-nums"
                      >
                        {String(hour).padStart(2, '0')}:00
                      </div>
                    ))}
                  </div>

                  {currentMinuteOffset !== null && (
                    <div
                      aria-hidden="true"
                      style={{ top: `${currentMinuteOffset}px` }}
                      className="pointer-events-none absolute left-[72px] right-0 z-20 border-t-2 border-dashed border-cobalt"
                    />
                  )}

                  {/* Day Columns */}
                  {visibleDays.map((day) => {
                    const dayIso = toIsoDate(day);
                    const dayAppointments = appointments.filter((a) =>
                      a.startTime.startsWith(dayIso)
                    );

                    return (
                      <div
                        key={dayIso}
                        className="relative border-l border-rule bg-paper"
                      >
                        {/* Drop target hourly cells */}
                        {HOURS.map((hour, idx) => (
                          <div
                            key={hour}
                            onDragOver={(e) => e.preventDefault()}
                            onDrop={(e) => handleDropOnCell(e, dayIso, hour)}
                            style={{
                              top: `${idx * HOUR_HEIGHT_PX}px`,
                              height: `${HOUR_HEIGHT_PX}px`,
                            }}
                            className={`absolute inset-x-0 border-b border-rule/60 transition-colors duration-150 hover:bg-mist/40 ${
                              hour === 13 ? 'bg-mist/50' : ''
                            }`}
                          />
                        ))}

                        {/* Proportionally Positioned Appointments */}
                        {dayAppointments.map((appt) => {
                          const startH = parseInt(appt.startTime.slice(11, 13), 10);
                          const startM = parseInt(appt.startTime.slice(14, 16), 10);
                          const minutesFrom8 = (startH - 8) * 60 + startM;
                          if (minutesFrom8 < -30 || minutesFrom8 > HOURS.length * 60) {
                            return null;
                          }
                          const topPx = Math.max(0, minutesFrom8 * (HOUR_HEIGHT_PX / 60));
                          const heightPx = Math.max(
                            38,
                            appt.durationMinutes * (HOUR_HEIGHT_PX / 60) - 3
                          );
                          const isSelected = selectedAppt?.id === appt.id;

                          return (
                            <button
                              key={appt.id}
                              type="button"
                              draggable={
                                appt.status === 'CONFIRMED' || appt.status === 'LOCKED'
                              }
                              onDragStart={(e) => {
                                e.dataTransfer.setData('text/medilink-appt-id', appt.id);
                              }}
                              onClick={() => {
                                setSelectedAppt(appt);
                                setRescheduleDate(appt.startTime.slice(0, 10));
                                setRescheduleTime(appt.startTime.slice(11, 16));
                              }}
                              style={{ top: `${topPx}px`, height: `${heightPx}px` }}
                              className={`absolute inset-x-1 z-10 overflow-hidden rounded-control border px-2 py-1 text-left leading-tight transition-colors duration-150 ${appointmentCardPalette(
                                appt.status,
                                isSelected
                              )}`}
                            >
                              <div className="flex items-center justify-between gap-1">
                                <span className="truncate text-xs font-semibold">
                                  {appt.dependentName || appt.patientName}
                                </span>
                                <span className="shrink-0 font-mono text-[10px]">
                                  {appt.clinicCode}
                                </span>
                              </div>
                              <p
                                className={`mt-0.5 truncate text-[11px] tabular-nums ${
                                  isSelected ? 'text-paper/90' : 'text-muted'
                                }`}
                              >
                                {formatTimeFr(appt.startTime)} à {formatTimeFr(appt.endTime)}
                              </p>
                            </button>
                          );
                        })}
                      </div>
                    );
                  })}
                </div>
              </div>
            </div>
          )}
        </section>
      </div>

      {/* PANNEAU DE DETAIL & REPROGRAMMATION DU RENDEZ-VOUS SELECTIONNE */}
      {selectedAppt && (
        <div className="mt-6 rounded-card border border-rule bg-paper p-6">
          <div className="flex flex-wrap items-start justify-between gap-4 border-b border-rule pb-4">
            <div>
              <div className="flex items-center gap-2.5">
                <h3 className="font-display text-xl font-bold text-ink">
                  {selectedAppt.dependentName
                    ? `${selectedAppt.dependentName} (repr. ${selectedAppt.patientName})`
                    : selectedAppt.patientName}
                </h3>
                <StatusPill status={selectedAppt.status} />
              </div>
              <p className="mt-1 text-sm text-muted">
                {selectedAppt.doctorName}, {selectedAppt.clinicName} ({selectedAppt.clinicCity})
              </p>
            </div>
            <button
              type="button"
              onClick={() => setSelectedAppt(null)}
              aria-label="Fermer le détail"
              className="h-9 w-9 inline-flex items-center justify-center rounded-control border border-rule text-ink hover:bg-mist"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="mt-4 grid gap-6 lg:grid-cols-2">
            <dl className="grid grid-cols-2 gap-3 text-sm">
              <div>
                <dt className="text-xs text-muted">Date et plage</dt>
                <dd className="mt-0.5 font-medium text-ink tabular-nums">
                  {formatDateFr(selectedAppt.startTime)} ({formatTimeFr(selectedAppt.startTime)}  à {' '}
                  {formatTimeFr(selectedAppt.endTime)})
                </dd>
              </div>
              <div>
                <dt className="text-xs text-muted">Durée & tarif</dt>
                <dd className="mt-0.5 font-medium text-ink tabular-nums">
                  {selectedAppt.durationMinutes} min, {formatMad(selectedAppt.feeMad)}
                </dd>
              </div>
              <div>
                <dt className="text-xs text-muted">Modalité</dt>
                <dd className="mt-0.5 text-ink">
                  {selectedAppt.mode === 'VIDEO' ? 'Téléconsultation vidéo' : 'Présentiel'}
                </dd>
              </div>
              <div>
                <dt className="text-xs text-muted">Règlement</dt>
                <dd className="mt-0.5">
                  <StatusPill status={selectedAppt.paymentStatus} />
                </dd>
              </div>
            </dl>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                applyReschedule(selectedAppt, `${rescheduleDate}T${rescheduleTime}:00`);
              }}
              className="rounded-control bg-mist p-4 space-y-3"
            >
              <p className="text-xs font-semibold text-ink">
                Déplacer ce rendez-vous (contrôle de conflit serveur)
              </p>
              <div className="grid gap-2.5 sm:grid-cols-3">
                <input
                  type="date"
                  required
                  value={rescheduleDate}
                  onChange={(e) => setRescheduleDate(e.target.value)}
                  className="h-9 rounded-control border border-rule bg-paper px-2.5 text-xs"
                />
                <input
                  type="time"
                  required
                  value={rescheduleTime}
                  onChange={(e) => setRescheduleTime(e.target.value)}
                  className="h-9 rounded-control border border-rule bg-paper px-2.5 text-xs"
                />
                <button
                  type="submit"
                  className="h-9 rounded-control bg-cobalt px-3 text-xs font-medium text-paper hover:bg-deep"
                >
                  Valider l’horaire
                </button>
              </div>
              <div className="flex flex-wrap gap-2 pt-1">
                {selectedAppt.mode === 'VIDEO' && (
                  <Link
                    to={`/teleconsultation/${selectedAppt.id}`}
                    className="inline-flex h-8 items-center gap-1.5 rounded-control bg-night px-3 text-xs font-medium text-paper"
                  >
                    <Video className="h-3.5 w-3.5" />
                    <span>Salle vidéo</span>
                  </Link>
                )}
                {user?.primaryRole === 'DOCTOR' && (
                  <Link
                    to={`/dossiers/${selectedAppt.patientUserId}`}
                    className="inline-flex h-8 items-center rounded-control border border-rule bg-paper px-3 text-xs font-medium text-ink"
                  >
                    Ouvrir le dossier patient
                  </Link>
                )}
              </div>
            </form>
          </div>
        </div>
      )}
    </WorkspaceLayout>
  );
}
