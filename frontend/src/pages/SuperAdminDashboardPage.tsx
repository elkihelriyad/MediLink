import React, { useEffect, useState } from 'react';
import { Building2, CheckCircle2, Plus, ShieldAlert, ShieldCheck } from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { DataStateView } from '../components/ui/DataStateView';
import { apiRequest, formatAuditActionFr, formatDateTimeFr, formatMad } from '../lib/api';
import type { AuditLogDto, ClinicDto } from '../types/api';

export function SuperAdminDashboardPage() {
  const [clinics, setClinics] = useState<ClinicDto[]>([]);
  const [stats, setStats] = useState<any>(null);
  const [chainStatus, setChainStatus] = useState<{
    valid: boolean;
    checkedEntries: number;
    headHash?: string;
    reason?: string;
  } | null>(null);
  const [audits, setAudits] = useState<AuditLogDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [showNewClinic, setShowNewClinic] = useState(false);
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [city, setCity] = useState('');
  const [address, setAddress] = useState('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');

  async function loadNetwork() {
    setLoading(true);
    setError(null);
    try {
      const [cl, st, ch, au] = await Promise.all([
        apiRequest<ClinicDto[]>('/api/v1/public/clinics'),
        apiRequest<any>('/api/v1/admin/analytics'),
        apiRequest<any>('/api/v1/admin/audit/verify-chain'),
        apiRequest<AuditLogDto[]>('/api/v1/admin/audit-logs'),
      ]);
      setClinics(cl);
      setStats(st);
      setChainStatus(ch);
      setAudits(au);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadNetwork();
  }, []);

  async function handleCreateClinic(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('/api/v1/admin/clinics', {
        method: 'POST',
        body: JSON.stringify({
          code,
          name,
          city,
          address,
          phone,
          email,
          cancellationCutoffHours: 24,
          lateCancellationFeeMad: 100,
        }),
      });
      setShowNewClinic(false);
      setCode('');
      setName('');
      setCity('');
      setAddress('');
      setPhone('');
      setEmail('');
      loadNetwork();
    } catch (err: any) {
      alert(err.message);
    }
  }

  return (
    <WorkspaceLayout
      title="Gouvernance du réseau MediLink"
      subtitle="Supervision multi-établissements, conformité loi 09-08 et vérification cryptographique de la chaîne d’audit."
      actions={
        <button
          type="button"
          onClick={() => setShowNewClinic((v) => !v)}
          className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
        >
          <Plus className="h-4 w-4" />
          <span>Raccorder un établissement</span>
        </button>
      }
    >
      {loading || error ? (
        <DataStateView loading={loading} error={error} onRetry={loadNetwork} />
      ) : (
        <div className="space-y-6">
          {/* VERIFICATION CRYPTOGRAPHIQUE EN DIRECT DU JOURNAL D'AUDIT CHAINE (Exigence D6 / Section 10 CDC) */}
          {chainStatus && (
            <section
              className={`rounded-card border p-5 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between ${
                chainStatus.valid
                  ? 'border-status-ok bg-status-ok-bg text-status-ok'
                  : 'border-status-danger bg-status-danger-bg text-status-danger'
              }`}
            >
              <div className="flex items-start gap-3">
                {chainStatus.valid ? (
                  <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0" />
                ) : (
                  <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0" />
                )}
                <div>
                  <p className="text-sm font-bold">
                    {chainStatus.valid
                      ? `Intégrité de la chaîne d’audit SHA-256 vérifiée (${chainStatus.checkedEntries} maillons contrôlés)`
                      : `Alerte d’intégrité détectée : ${chainStatus.reason}`}
                  </p>
                  {chainStatus.headHash && (
                    <p className="mt-0.5 text-xs break-all">
                      Empreinte de tête : <span className="font-mono">{chainStatus.headHash}</span>
                    </p>
                  )}
                </div>
              </div>
              <button
                type="button"
                onClick={loadNetwork}
                className="h-9 rounded-control bg-paper px-3.5 text-xs font-semibold text-ink shrink-0"
              >
                Relancer le contrôle SHA-256
              </button>
            </section>
          )}

          {stats && (
            <section className="rounded-card border border-rule bg-paper p-6">
              <dl className="grid gap-6 sm:grid-cols-2 lg:grid-cols-4 sm:divide-x sm:divide-rule">
                <div>
                  <dt className="text-xs font-medium text-muted">Cliniques actives du réseau</dt>
                  <dd className="mt-1 font-display text-3xl font-bold text-ink tabular-nums">
                    {stats.totalClinicsCount}
                  </dd>
                </div>
                <div className="sm:px-6">
                  <dt className="text-xs font-medium text-muted">Praticiens affiliés</dt>
                  <dd className="mt-1 font-display text-3xl font-bold text-ink tabular-nums">
                    {stats.totalDoctorsCount}
                  </dd>
                </div>
                <div className="sm:px-6">
                  <dt className="text-xs font-medium text-muted">Volume financier consolidé</dt>
                  <dd className="mt-1 font-display text-3xl font-bold text-ink tabular-nums">
                    {formatMad(stats.netRevenueMad)}
                  </dd>
                </div>
                <div className="sm:pl-6">
                  <dt className="text-xs font-medium text-muted">Alertes d’audit / anomalies</dt>
                  <dd className="mt-1 font-display text-3xl font-bold text-ink tabular-nums">
                    {stats.securityAnomalyAlertsCount}
                  </dd>
                </div>
              </dl>
            </section>
          )}

          {showNewClinic && (
            <form
              onSubmit={handleCreateClinic}
              className="rounded-card border border-rule bg-paper p-6 space-y-4"
            >
              <h2 className="font-display text-lg font-bold text-ink">
                Nouvel établissement du réseau
              </h2>
              <div className="grid gap-3 sm:grid-cols-3">
                <input
                  type="text"
                  required
                  placeholder="Code court (ex. CAS)"
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  className="h-10 rounded-control border border-rule px-3 text-sm"
                />
                <input
                  type="text"
                  required
                  placeholder="Nom officiel de la clinique"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className="h-10 sm:col-span-2 rounded-control border border-rule px-3 text-sm"
                />
              </div>
              <div className="grid gap-3 sm:grid-cols-3">
                <input
                  type="text"
                  required
                  placeholder="Ville"
                  value={city}
                  onChange={(e) => setCity(e.target.value)}
                  className="h-10 rounded-control border border-rule px-3 text-sm"
                />
                <input
                  type="text"
                  required
                  placeholder="Adresse complète"
                  value={address}
                  onChange={(e) => setAddress(e.target.value)}
                  className="h-10 sm:col-span-2 rounded-control border border-rule px-3 text-sm"
                />
              </div>
              <div className="grid gap-3 sm:grid-cols-2">
                <input
                  type="text"
                  required
                  placeholder="Téléphone standard"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  className="h-10 rounded-control border border-rule px-3 text-sm"
                />
                <input
                  type="email"
                  required
                  placeholder="E-mail institutionnel"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  className="h-10 rounded-control border border-rule px-3 text-sm"
                />
              </div>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setShowNewClinic(false)}
                  className="h-10 rounded-control px-4 text-sm text-muted"
                >
                  Annuler
                </button>
                <button
                  type="submit"
                  className="h-10 rounded-control bg-cobalt px-5 text-sm font-medium text-paper hover:bg-deep"
                >
                  Créer l’établissement
                </button>
              </div>
            </form>
          )}

          {/* TABLEAU DES ETABLISSEMENTS */}
          <section className="rounded-card border border-rule bg-paper overflow-hidden">
            <div className="px-6 py-4 border-b border-rule flex items-center gap-2">
              <Building2 className="h-4 w-4 text-cobalt" />
              <h2 className="font-display text-lg font-bold text-ink">
                Établissements raccordés ({clinics.length})
              </h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-rule bg-mist text-xs font-medium text-muted">
                  <tr>
                    <th className="px-6 py-3">Code</th>
                    <th className="px-4 py-3">Établissement</th>
                    <th className="px-4 py-3">Ville</th>
                    <th className="px-4 py-3">Fuseau</th>
                    <th className="px-6 py-3 text-right">Politique d’annulation</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-rule">
                  {clinics.map((c) => (
                    <tr key={c.id}>
                      <td className="px-6 py-3.5 font-mono text-xs font-semibold text-cobalt">
                        {c.code}
                      </td>
                      <td className="px-4 py-3.5 font-medium text-ink">{c.name}</td>
                      <td className="px-4 py-3.5 text-muted">{c.city}</td>
                      <td className="px-4 py-3.5 font-mono text-xs text-muted">{c.timezone}</td>
                      <td className="px-6 py-3.5 text-right text-xs text-ink tabular-nums">
                        &lt; {c.cancellationCutoffHours} h : {formatMad(c.lateCancellationFeeMad)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          {/* DERNIERS EVENEMENTS D'AUDIT GLOBAL */}
          <section className="rounded-card border border-rule bg-paper p-6">
            <div className="flex items-center gap-2">
              <ShieldCheck className="h-4 w-4 text-cobalt" />
              <h2 className="font-display text-lg font-bold text-ink">
                Flux d’audit consolidé du réseau
              </h2>
            </div>
            <div className="mt-4 divide-y divide-rule">
              {audits.slice(0, 8).map((a) => (
                <div key={a.id} className="py-2.5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 text-xs">
                  <div>
                    <span className="font-semibold text-ink">{formatAuditActionFr(a.action)}</span>
                    <span className="ml-2 text-muted">
                      par {a.actorEmail || 'Système'}, {a.details}
                    </span>
                  </div>
                  <span className="font-mono text-muted tabular-nums shrink-0">
                    {formatDateTimeFr(a.occurredAt)}
                  </span>
                </div>
              ))}
            </div>
          </section>
        </div>
      )}
    </WorkspaceLayout>
  );
}
