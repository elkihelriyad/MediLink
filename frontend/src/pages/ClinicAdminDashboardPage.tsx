import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Plus, ShieldAlert, Users } from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { DataStateView } from '../components/ui/DataStateView';
import { apiRequest, formatAuditActionFr, formatDateTimeFr, formatMad } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type { AuditLogDto } from '../types/api';

interface ClinicStats {
  activeAppointmentsWindow: number;
  noShowCount: number;
  noShowRatePercent: number;
  videoConsultationsCount: number;
  inPersonConsultationsCount: number;
  videoSharePercent: number;
  netRevenueMad: number;
  emergencyBreakGlassCount: number;
}

export function ClinicAdminDashboardPage() {
  const { user } = useAuthStore();
  const clinic = user?.clinicMemberships?.[0];

  const [stats, setStats] = useState<ClinicStats | null>(null);
  const [acts, setActs] = useState<any[]>([]);
  const [audits, setAudits] = useState<AuditLogDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [actCode, setActCode] = useState('');
  const [actLabel, setActLabel] = useState('');
  const [actDuration, setActDuration] = useState(30);
  const [actPrice, setActPrice] = useState('300');
  const [actConv] = useState('20');

  async function loadAdmin() {
    setLoading(true);
    setError(null);
    try {
      const cid = clinic?.clinicId;
      const q = cid ? `?clinicId=${cid}` : '';
      const [st, au, ac] = await Promise.all([
        apiRequest<ClinicStats>(`/api/v1/admin/analytics${q}`),
        apiRequest<AuditLogDto[]>(`/api/v1/admin/audit-logs${q}`),
        cid ? apiRequest<any[]>(`/api/v1/public/clinics/${cid}/acts`) : Promise.resolve([]),
      ]);
      setStats(st);
      setAudits(au);
      setActs(ac);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadAdmin();
  }, []);

  async function handleCreateAct(e: React.FormEvent) {
    e.preventDefault();
    if (!clinic) return;
    try {
      await apiRequest('/api/v1/admin/acts', {
        method: 'POST',
        body: JSON.stringify({
          clinicId: clinic.clinicId,
          code: actCode,
          label: actLabel,
          durationMinutes: Number(actDuration),
          priceMad: Number(actPrice),
          teleconsultationCompatible: true,
          insuranceConventionRate: Number(actConv),
        }),
      });
      setActCode('');
      setActLabel('');
      loadAdmin();
    } catch (err: any) {
      alert(err.message);
    }
  }

  return (
    <WorkspaceLayout
      title={`Pilotage, ${clinic?.clinicName || 'Établissement'}`}
      subtitle="Indicateurs opérationnels calculés en temps réel, barèmes tarifaires MAD et journal d’audit de la clinique."
      actions={
        <Link
          to="/administration"
          className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
        >
          <Users className="h-4 w-4" strokeWidth={1.75} />
          <span>Gérer le personnel et les modèles</span>
        </Link>
      }
    >
      {loading || error || !stats ? (
        <DataStateView loading={loading} error={error} onRetry={loadAdmin} />
      ) : (
        <div className="space-y-6">
          <section className="rounded-card border border-rule bg-paper p-6">
            <dl className="grid gap-6 sm:grid-cols-2 lg:grid-cols-4 sm:divide-x sm:divide-rule">
              <div className="sm:pr-4">
                <dt className="text-xs font-medium text-muted">Consultations actives (±30 j)</dt>
                <dd className="mt-1 font-display text-3xl font-bold text-ink tabular-nums">
                  {stats.activeAppointmentsWindow}
                </dd>
                <p className="mt-1 text-xs text-muted tabular-nums">
                  {stats.inPersonConsultationsCount} présentiel / {stats.videoConsultationsCount} vidéo ({stats.videoSharePercent} %)
                </p>
              </div>

              <div className="sm:px-6">
                <dt className="text-xs font-medium text-muted">Taux de rendez-vous non honorés</dt>
                <dd className="mt-1 font-display text-3xl font-bold text-ink tabular-nums">
                  {stats.noShowRatePercent} %
                </dd>
                <p className="mt-1 text-xs text-muted tabular-nums">
                  {stats.noShowCount} absence(s) constatée(s) (cible CDC &lt; 8 %)
                </p>
              </div>

              <div className="sm:px-6">
                <dt className="text-xs font-medium text-muted">Recettes nettes encaissées</dt>
                <dd className="mt-1 font-display text-3xl font-bold text-ink tabular-nums">
                  {formatMad(stats.netRevenueMad)}
                </dd>
                <p className="mt-1 text-xs text-muted">Facturation séquentielle simulée</p>
              </div>

              <div className="sm:pl-6">
                <dt className="text-xs font-medium text-muted">Procédures « bris de glace »</dt>
                <dd className="mt-1 font-display text-3xl font-bold text-ink tabular-nums">
                  {stats.emergencyBreakGlassCount}
                </dd>
                <p className="mt-1 text-xs text-muted">Accès d’urgence soumis à contrôle</p>
              </div>
            </dl>
          </section>

          <div className="grid gap-6 lg:grid-cols-12">
            {/* BAREME DES ACTES ET CONVENTIONS (Exigence E2) */}
            <section className="lg:col-span-6 rounded-card border border-rule bg-paper p-6">
              <h2 className="font-display text-lg font-bold text-ink">
                Actes médicaux et tarifs conventionnés
              </h2>
              <p className="text-xs text-muted">
                Barème officiel en dirhams (MAD) et part de prise en charge déclarative.
              </p>

              <div className="mt-4 divide-y divide-rule text-sm">
                {acts.map((act) => (
                  <div key={act.id} className="py-3 flex items-center justify-between gap-3">
                    <div>
                      <p className="font-medium text-ink">{act.label}</p>
                      <p className="text-xs text-muted tabular-nums">
                        {act.code}, Durée {act.durationMinutes} min, Convention {act.insuranceConventionRate} %
                      </p>
                    </div>
                    <span className="font-semibold text-ink tabular-nums shrink-0">
                      {formatMad(act.priceMad)}
                    </span>
                  </div>
                ))}
              </div>

              <form onSubmit={handleCreateAct} className="mt-5 pt-4 border-t border-rule space-y-3">
                <p className="text-xs font-semibold text-ink">Ajouter un acte tarifé</p>
                <div className="grid gap-2.5 sm:grid-cols-3">
                  <input
                    type="text"
                    required
                    placeholder="Code (ex. ECHO-ABD)"
                    value={actCode}
                    onChange={(e) => setActCode(e.target.value)}
                    className="h-9 rounded-control border border-rule px-3 text-xs"
                  />
                  <input
                    type="text"
                    required
                    placeholder="Intitulé de l’acte"
                    value={actLabel}
                    onChange={(e) => setActLabel(e.target.value)}
                    className="h-9 sm:col-span-2 rounded-control border border-rule px-3 text-xs"
                  />
                </div>
                <div className="grid gap-2.5 sm:grid-cols-3">
                  <input
                    type="number"
                    min={10}
                    step={5}
                    value={actDuration}
                    onChange={(e) => setActDuration(Number(e.target.value))}
                    placeholder="Durée (min)"
                    className="h-9 rounded-control border border-rule px-3 text-xs"
                  />
                  <input
                    type="number"
                    min={0}
                    value={actPrice}
                    onChange={(e) => setActPrice(e.target.value)}
                    placeholder="Tarif MAD"
                    className="h-9 rounded-control border border-rule px-3 text-xs"
                  />
                  <button
                    type="submit"
                    className="inline-flex h-9 items-center justify-center gap-1 rounded-control bg-cobalt px-3 text-xs font-medium text-paper hover:bg-deep"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    <span>Enregistrer</span>
                  </button>
                </div>
              </form>
            </section>

            {/* JOURNAL D'AUDIT DE L'ETABLISSEMENT */}
            <section className="lg:col-span-6 rounded-card border border-rule bg-paper p-6">
              <h2 className="font-display text-lg font-bold text-ink">
                Journal d’audit de l’établissement
              </h2>
              <p className="text-xs text-muted">
                Traçabilité complète des lectures de dossiers, signatures et opérations sensibles.
              </p>

              <div className="mt-4 divide-y divide-rule max-h-[380px] overflow-y-auto">
                {audits.slice(0, 12).map((a) => (
                  <div key={a.id} className="py-2.5 text-xs space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-ink flex items-center gap-1.5">
                        {a.anomalyAlert && (
                          <ShieldAlert className="h-3.5 w-3.5 text-status-danger" />
                        )}
                        {formatAuditActionFr(a.action)}
                      </span>
                      <span className="text-muted tabular-nums">
                        {formatDateTimeFr(a.occurredAt)}
                      </span>
                    </div>
                    <p className="text-muted">
                      {a.actorEmail || 'Système'}, {a.details}
                    </p>
                    <p className="font-mono text-[11px] text-muted truncate">
                      SHA-256 : {a.entryHash}
                    </p>
                  </div>
                ))}
              </div>
            </section>
          </div>
        </div>
      )}
    </WorkspaceLayout>
  );
}
