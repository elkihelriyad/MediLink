import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  Building2,
  CalendarCheck,
  Clock,
  MapPin,
  Search,
  Video,
} from 'lucide-react';
import { PublicLayout } from '../components/layout/PublicLayout';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { DataStateView } from '../components/ui/DataStateView';
import { apiRequest, formatDateFr, formatMad } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type {
  AppointmentDto,
  AvailableSlotDto,
  ClinicDto,
  DependentDto,
  DoctorSummaryDto,
} from '../types/api';

function PageWrapper({
  title,
  subtitle,
  children,
}: {
  title: string;
  subtitle: string;
  children: React.ReactNode;
}) {
  const { user } = useAuthStore();
  if (user) {
    return (
      <WorkspaceLayout title={title} subtitle={subtitle}>
        {children}
      </WorkspaceLayout>
    );
  }
  return (
    <PublicLayout>
      <div className="mx-auto max-w-[1240px] px-5 py-10 sm:px-8">
        <div className="mb-8">
          <h1 className="font-display text-3xl font-bold text-ink">{title}</h1>
          <p className="mt-1 text-sm text-muted">{subtitle}</p>
        </div>
        {children}
      </div>
    </PublicLayout>
  );
}

export function BookingSearchPage() {
  const [searchParams] = useSearchParams();
  const [clinics, setClinics] = useState<ClinicDto[]>([]);
  const [doctors, setDoctors] = useState<DoctorSummaryDto[]>([]);
  const [city, setCity] = useState(searchParams.get('city') || '');
  const [clinicId, setClinicId] = useState(searchParams.get('clinicId') || '');
  const [specialty, setSpecialty] = useState(searchParams.get('specialty') || '');
  const [videoOnly, setVideoOnly] = useState(searchParams.get('video') === '1');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  async function runSearch() {
    setLoading(true);
    setError(null);
    try {
      const qs = new URLSearchParams();
      if (city) qs.set('city', city);
      if (clinicId) qs.set('clinicId', clinicId);
      if (specialty) qs.set('specialty', specialty);
      if (videoOnly) qs.set('videoOnly', 'true');
      const [cl, docs] = await Promise.all([
        apiRequest<ClinicDto[]>('/api/v1/public/clinics'),
        apiRequest<DoctorSummaryDto[]>(`/api/v1/public/doctors?${qs.toString()}`),
      ]);
      setClinics(cl);
      setDoctors(docs);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    runSearch();
  }, []);

  const cities = Array.from(new Set(clinics.map((c) => c.city)));

  return (
    <PageWrapper
      title="Praticiens et disponibilités"
      subtitle="Recherchez par spécialité, établissement ou modalité de consultation."
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          runSearch();
        }}
        className="mb-8 rounded-card border border-rule bg-paper p-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-5 lg:items-end"
      >
        <div>
          <label htmlFor="s-spec" className="block text-xs font-medium text-muted mb-1">
            Spécialité
          </label>
          <input
            id="s-spec"
            type="text"
            placeholder="Cardiologie, Pédiatrie…"
            value={specialty}
            onChange={(e) => setSpecialty(e.target.value)}
            className="h-10 w-full rounded-control border border-rule px-3 text-sm"
          />
        </div>

        <div>
          <label htmlFor="s-city" className="block text-xs font-medium text-muted mb-1">
            Ville
          </label>
          <select
            id="s-city"
            value={city}
            onChange={(e) => setCity(e.target.value)}
            className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
          >
            <option value="">Toutes les villes</option>
            {cities.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor="s-clinic" className="block text-xs font-medium text-muted mb-1">
            Établissement
          </label>
          <select
            id="s-clinic"
            value={clinicId}
            onChange={(e) => setClinicId(e.target.value)}
            className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
          >
            <option value="">Tous les établissements</option>
            {clinics.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>
        </div>

        <label className="inline-flex h-10 items-center gap-2 text-sm text-ink cursor-pointer">
          <input
            type="checkbox"
            checked={videoOnly}
            onChange={(e) => setVideoOnly(e.target.checked)}
            className="h-4 w-4 rounded border-rule text-cobalt"
          />
          <span>Téléconsultation vidéo</span>
        </label>

        <button
          type="submit"
          className="inline-flex h-10 items-center justify-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
        >
          <Search className="h-4 w-4" />
          <span>Filtrer</span>
        </button>
      </form>

      {loading || error || doctors.length === 0 ? (
        <DataStateView
          loading={loading}
          error={error}
          empty={!loading && doctors.length === 0}
          emptyTitle="Aucun praticien ne correspond à ces critères"
          emptyDescription="Élargissez la ville ou la spécialité pour afficher l’ensemble du réseau."
          actionLabel="Réinitialiser les filtres"
          onAction={() => {
            setCity('');
            setClinicId('');
            setSpecialty('');
            setVideoOnly(false);
          }}
        />
      ) : (
        <div className="grid gap-5 md:grid-cols-2">
          {doctors.map((doc) => (
            <article
              key={doc.id}
              className="rounded-card border border-rule bg-paper p-6 flex flex-col justify-between"
            >
              <div>
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <h2 className="font-display text-xl font-bold text-ink">{doc.fullName}</h2>
                    <p className="text-sm font-medium text-cobalt">{doc.specialtyName}</p>
                    <p className="mt-0.5 text-xs text-muted">
                      N° Ordre : <span className="font-mono">{doc.licenseNumber}</span>
                    </p>
                  </div>
                  <div className="text-right">
                    <p className="text-sm font-bold text-ink tabular-nums">
                      {formatMad(doc.consultationFeeMad)}
                    </p>
                    {doc.teleconsultationEnabled && (
                      <p className="text-xs text-muted tabular-nums">
                        Vidéo : {formatMad(doc.teleconsultationFeeMad)}
                      </p>
                    )}
                  </div>
                </div>

                {doc.biography && (
                  <p className="mt-3 text-sm text-muted">{doc.biography}</p>
                )}

                <div className="mt-4 space-y-1.5">
                  {doc.clinics.map((c) => (
                    <div key={c.id} className="flex items-center gap-2 text-xs text-ink">
                      <MapPin className="h-3.5 w-3.5 text-cobalt shrink-0" />
                      <span>
                        {c.name}, {c.city}
                      </span>
                    </div>
                  ))}
                </div>
              </div>

              <div className="mt-6 pt-4 border-t border-rule flex items-center justify-between gap-3">
                <span className="inline-flex items-center gap-1.5 text-xs text-muted">
                  {doc.teleconsultationEnabled && <Video className="h-3.5 w-3.5 text-cobalt" />}
                  {doc.teleconsultationEnabled
                    ? 'Présentiel et téléconsultation'
                    : 'Présentiel uniquement'}
                </span>
                <Link
                  to={`/reservation/${doc.id}`}
                  className="inline-flex h-10 items-center rounded-control bg-cobalt px-4 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
                >
                  Sélectionner un créneau
                </Link>
              </div>
            </article>
          ))}
        </div>
      )}
    </PageWrapper>
  );
}

export function DoctorReservationPage() {
  const { doctorId } = useParams<{ doctorId: string }>();
  const navigate = useNavigate();
  const { user } = useAuthStore();

  const [doctor, setDoctor] = useState<DoctorSummaryDto | null>(null);
  const [selectedClinicId, setSelectedClinicId] = useState<string>('');
  const [selectedDate, setSelectedDate] = useState<string>(() => {
    const tomorrow = new Date();
    tomorrow.setDate(tomorrow.getDate() + 1);
    if (tomorrow.getDay() === 0) tomorrow.setDate(tomorrow.getDate() + 1);
    const pad = (n: number) => String(n).padStart(2, '0');
    return `${tomorrow.getFullYear()}-${pad(tomorrow.getMonth() + 1)}-${pad(tomorrow.getDate())}`;
  });
  const [mode, setMode] = useState<'IN_PERSON' | 'VIDEO'>('VIDEO');
  const [slots, setSlots] = useState<AvailableSlotDto[]>([]);
  const [selectedSlot, setSelectedSlot] = useState<AvailableSlotDto | null>(null);

  const [dependents, setDependents] = useState<DependentDto[]>([]);
  const [dependentId, setDependentId] = useState<string>('');
  const [acts, setActs] = useState<any[]>([]);
  const [medicalActId, setMedicalActId] = useState<string>('');
  const [additionalExam, setAdditionalExam] = useState(false);
  const [recurringWeeks, setRecurringWeeks] = useState(1);
  const [insuranceDeclared, setInsuranceDeclared] = useState('');
  const [reason, setReason] = useState('');

  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [waitlistDone, setWaitlistDone] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiRequest<DoctorSummaryDto[]>('/api/v1/public/doctors')
      .then((docs) => {
        const found = docs.find((d) => d.id === doctorId) || null;
        setDoctor(found);
        if (found) {
          if (!found.teleconsultationEnabled) setMode('IN_PERSON');
          if (found.clinics.length > 0) setSelectedClinicId(found.clinics[0].id);
        }
      })
      .catch((err) => setError(err.message));

    if (user?.primaryRole === 'PATIENT') {
      apiRequest<DependentDto[]>('/api/v1/patients/me/dependents')
        .then(setDependents)
        .catch(() => {});
    }
  }, [doctorId, user]);

  useEffect(() => {
    if (!selectedClinicId) return;
    apiRequest<any[]>(`/api/v1/public/clinics/${selectedClinicId}/acts`)
      .then(setActs)
      .catch(() => {});
  }, [selectedClinicId]);

  useEffect(() => {
    if (!doctorId || !selectedDate) return;
    setLoading(true);
    setSelectedSlot(null);
    const qs = new URLSearchParams({ date: selectedDate, mode });
    if (selectedClinicId) qs.set('clinicId', selectedClinicId);
    apiRequest<AvailableSlotDto[]>(`/api/v1/public/doctors/${doctorId}/slots?${qs.toString()}`)
      .then(setSlots)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, [doctorId, selectedDate, selectedClinicId, mode]);

  async function handleConfirmBooking(e: React.FormEvent) {
    e.preventDefault();
    if (!user) {
      navigate('/connexion');
      return;
    }
    if (!selectedSlot || !doctor) return;
    setSubmitting(true);
    setError(null);
    try {
      const created = await apiRequest<AppointmentDto>('/api/v1/appointments', {
        method: 'POST',
        body: JSON.stringify({
          doctorId: doctor.id,
          clinicId: selectedSlot.clinicId,
          dependentId: dependentId || null,
          medicalActId: medicalActId || null,
          additionalActLabel: additionalExam ? 'Examen complémentaire associé (+15 min)' : null,
          additionalDurationMinutes: additionalExam ? 15 : 0,
          startTime: selectedSlot.startTime,
          mode,
          reason: reason || 'Consultation médicale programmée',
          insuranceDeclared: insuranceDeclared || null,
          recurringWeeks,
          confirmImmediatelyAtDesk: user.primaryRole === 'SECRETARY',
        }),
      });
      if (created.status === 'CONFIRMED') {
        navigate('/secretaire');
      } else {
        navigate(`/paiement/${created.id}`);
      }
    } catch (err: any) {
      setError(err.message || 'Impossible de réserver ce créneau.');
    } finally {
      setSubmitting(false);
    }
  }

  async function handleJoinWaitlist() {
    if (!user) {
      navigate('/connexion');
      return;
    }
    if (!doctor || !selectedClinicId) return;
    try {
      await apiRequest('/api/v1/waitlist', {
        method: 'POST',
        body: JSON.stringify({
          doctorId: doctor.id,
          clinicId: selectedClinicId,
          preferredDate: selectedDate,
          mode,
          notes: 'Alerte prioritaire demandée en cas de désistement',
        }),
      });
      setWaitlistDone(true);
    } catch (err: any) {
      setError(err.message);
    }
  }

  return (
    <PageWrapper
      title="Réservation de consultation"
      subtitle="Votre créneau est verrouillé atomiquement pendant 5 minutes afin de garantir zéro double réservation."
    >
      {doctor && (
        <div className="mb-6 rounded-card bg-night p-6 text-paper flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="font-display text-2xl font-bold text-paper">{doctor.fullName}</h2>
            <p className="text-sm text-[var(--color-night-muted)]">
              {doctor.specialtyName}, N° Ordre {doctor.licenseNumber}
            </p>
            <div className="mt-2 flex flex-wrap gap-2">
              {doctor.clinics.map((c) => (
                <span
                  key={c.id}
                  className="inline-flex items-center gap-1.5 rounded-full bg-[var(--color-night-surface)] px-3 py-1 text-xs text-[var(--color-night-muted)]"
                >
                  <Building2 className="h-3.5 w-3.5" />
                  {c.name} ({c.city})
                </span>
              ))}
            </div>
          </div>

          <div className="text-left sm:text-right">
            <p className="text-xs text-[var(--color-night-muted)]">Tarif indicatif</p>
            <p className="font-display text-2xl font-bold text-paper tabular-nums">
              {formatMad(
                mode === 'VIDEO' ? doctor.teleconsultationFeeMad : doctor.consultationFeeMad
              )}
            </p>
          </div>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="mb-6 rounded-card border border-status-danger bg-status-danger-bg p-4 text-sm text-status-danger"
        >
          {error}
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-12 items-start">
        {/* Step 1 & 2 : Clinic, Mode, Date & Slots */}
        <section className="lg:col-span-7 rounded-card border border-rule bg-paper p-6 space-y-6">
          <div className="grid gap-4 sm:grid-cols-3">
            <div>
              <label htmlFor="bk-clinic" className="block text-xs font-medium text-muted mb-1">
                Établissement
              </label>
              <select
                id="bk-clinic"
                value={selectedClinicId}
                onChange={(e) => setSelectedClinicId(e.target.value)}
                className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
              >
                {doctor?.clinics.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label htmlFor="bk-date" className="block text-xs font-medium text-muted mb-1">
                Date souhaitée
              </label>
              <input
                id="bk-date"
                type="date"
                value={selectedDate}
                onChange={(e) => setSelectedDate(e.target.value)}
                className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
              />
            </div>

            <div>
              <span className="block text-xs font-medium text-muted mb-1">Modalité</span>
              <div className="grid grid-cols-2 gap-1.5">
                <button
                  type="button"
                  disabled={!doctor?.teleconsultationEnabled}
                  onClick={() => setMode('VIDEO')}
                  className={`h-10 rounded-control text-xs font-medium transition-colors duration-150 ${
                    mode === 'VIDEO'
                      ? 'bg-cobalt text-paper'
                      : 'border border-rule bg-paper text-ink hover:bg-mist'
                  } disabled:opacity-50`}
                >
                  Vidéo
                </button>
                <button
                  type="button"
                  onClick={() => setMode('IN_PERSON')}
                  className={`h-10 rounded-control text-xs font-medium transition-colors duration-150 ${
                    mode === 'IN_PERSON'
                      ? 'bg-cobalt text-paper'
                      : 'border border-rule bg-paper text-ink hover:bg-mist'
                  }`}
                >
                  Présentiel
                </button>
              </div>
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between mb-3">
              <h3 className="font-display text-base font-bold text-ink">
                Créneaux horaires du {formatDateFr(selectedDate)}
              </h3>
              <span className="text-xs text-muted">
                Les créneaux déjà pris ou verrouillés sont grisés
              </span>
            </div>

            {loading ? (
              <DataStateView loading skeletonRows={2} />
            ) : slots.length === 0 ? (
              <div className="rounded-control bg-mist p-5 text-sm text-muted">
                Aucune plage ouverte ce jour-là (dimanche ou congé). Sélectionnez un autre jour ouvrable.
              </div>
            ) : (
              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-2.5">
                {slots.map((slot) => {
                  const timeLabel = `${slot.startTime.slice(11, 16)} à ${slot.endTime.slice(11, 16)}`;
                  const isPicked = selectedSlot?.startTime === slot.startTime;
                  return (
                    <button
                      key={`${slot.clinicId}-${slot.startTime}`}
                      type="button"
                      disabled={!slot.available}
                      onClick={() => setSelectedSlot(slot)}
                      title={slot.statusLabel}
                      className={`rounded-control px-3 py-2.5 text-center transition-colors duration-150 ${
                        !slot.available
                          ? 'border border-rule bg-mist text-muted/60 line-through cursor-not-allowed'
                          : isPicked
                          ? 'bg-cobalt text-paper font-semibold'
                          : 'border border-rule bg-paper text-ink hover:bg-mist'
                      }`}
                    >
                      <span className="block font-mono text-xs tabular-nums">{timeLabel}</span>
                      <span
                        className={`block text-[10px] mt-0.5 ${
                          isPicked ? 'text-paper/85' : 'text-muted'
                        }`}
                      >
                        {slot.available ? slot.clinicCity : slot.statusLabel}
                      </span>
                    </button>
                  );
                })}
              </div>
            )}

            {/* Liste d'attente intelligente (Exigence B5) */}
            <div className="mt-5 pt-4 border-t border-rule flex flex-wrap items-center justify-between gap-3">
              <p className="text-xs text-muted">
                Votre horaire idéal est déjà réservé ? Inscrivez-vous sur la liste d’attente prioritaire.
              </p>
              {waitlistDone ? (
                <span className="text-xs font-semibold text-status-ok">
                  Inscription en liste d’attente enregistrée
                </span>
              ) : (
                <button
                  type="button"
                  onClick={handleJoinWaitlist}
                  className="rounded-control border border-rule px-3 py-1.5 text-xs font-medium text-ink hover:bg-mist"
                >
                  Rejoindre la liste d’attente
                </button>
              )}
            </div>
          </div>
        </section>

        {/* Step 3 : Options & Atomic Summary */}
        <form
          onSubmit={handleConfirmBooking}
          className="lg:col-span-5 rounded-card border border-rule bg-paper p-6 space-y-4"
        >
          <h3 className="font-display text-lg font-bold text-ink">
            Récapitulatif et options de soin
          </h3>

          {dependents.length > 0 && (
            <div>
              <label htmlFor="bk-dep" className="block text-xs font-medium text-muted mb-1">
                Bénéficiaire de la consultation
              </label>
              <select
                id="bk-dep"
                value={dependentId}
                onChange={(e) => setDependentId(e.target.value)}
                className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
              >
                <option value="">Moi-même ({user?.firstName} {user?.lastName})</option>
                {dependents.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.firstName} {d.lastName} ({d.relationship})
                  </option>
                ))}
              </select>
            </div>
          )}

          {acts.length > 0 && (
            <div>
              <label htmlFor="bk-act" className="block text-xs font-medium text-muted mb-1">
                Acte médical
              </label>
              <select
                id="bk-act"
                value={medicalActId}
                onChange={(e) => setMedicalActId(e.target.value)}
                className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
              >
                <option value="">Consultation standard</option>
                {acts.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.label} ({a.durationMinutes} min, {formatMad(a.priceMad)})
                  </option>
                ))}
              </select>
            </div>
          )}

          <label className="flex items-center gap-2.5 text-xs text-ink cursor-pointer">
            <input
              type="checkbox"
              checked={additionalExam}
              onChange={(e) => setAdditionalExam(e.target.checked)}
              className="h-4 w-4 rounded border-rule text-cobalt"
            />
            <span>Rendez-vous multi-actes : associer un examen complémentaire (+15 min)</span>
          </label>

          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label htmlFor="bk-rec" className="block text-xs font-medium text-muted mb-1">
                Suivi récurrent
              </label>
              <select
                id="bk-rec"
                value={recurringWeeks}
                onChange={(e) => setRecurringWeeks(Number(e.target.value))}
                className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
              >
                <option value={1}>Séance unique</option>
                <option value={2}>2 semaines consécutives</option>
                <option value={4}>4 semaines consécutives</option>
              </select>
            </div>
            <div>
              <label htmlFor="bk-ins" className="block text-xs font-medium text-muted mb-1">
                Couverture déclarée
              </label>
              <input
                id="bk-ins"
                type="text"
                placeholder="Ex. CNOPS, CNSS, AMO…"
                value={insuranceDeclared}
                onChange={(e) => setInsuranceDeclared(e.target.value)}
                className="h-10 w-full rounded-control border border-rule px-3 text-sm"
              />
            </div>
          </div>

          <div>
            <label htmlFor="bk-reason" className="block text-xs font-medium text-muted mb-1">
              Motif médical confidentiel (visible uniquement du médecin)
            </label>
            <textarea
              id="bk-reason"
              rows={2}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              placeholder="Précisez brièvement le motif de la consultation…"
              className="w-full rounded-control border border-rule px-3 py-2 text-sm"
            />
          </div>

          <div className="rounded-control bg-mist p-4 text-xs space-y-1.5">
            <div className="flex items-center justify-between">
              <span className="text-muted">Créneau sélectionné</span>
              <span className="font-mono font-semibold text-ink">
                {selectedSlot
                  ? `${formatDateFr(selectedSlot.startTime.slice(0, 10))} à ${selectedSlot.startTime.slice(11, 16)}`
                  : 'Aucun créneau choisi'}
              </span>
            </div>
            <div className="flex items-center justify-between">
              <span className="text-muted">Verrouillage garanti</span>
              <span className="inline-flex items-center gap-1 text-ink font-medium">
                <Clock className="h-3.5 w-3.5 text-cobalt" />5 minutes pendant le paiement
              </span>
            </div>
          </div>

          <button
            type="submit"
            disabled={!selectedSlot || submitting}
            className="inline-flex h-11 w-full items-center justify-center gap-2 rounded-control bg-cobalt px-5 text-sm font-semibold text-paper transition-colors duration-150 hover:bg-deep disabled:opacity-55"
          >
            <CalendarCheck className="h-4 w-4" />
            <span>
              {!user
                ? 'Se connecter pour réserver ce créneau'
                : submitting
                ? 'Verrouillage atomique…'
                : 'Verrouiller le créneau et passer au règlement'}
            </span>
          </button>
        </form>
      </div>
    </PageWrapper>
  );
}
