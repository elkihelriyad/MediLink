import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  Download,
  Lock,
  RotateCcw,
} from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { StatusPill } from '../components/ui/StatusPill';
import { DataStateView } from '../components/ui/DataStateView';
import {
  apiDownloadBlob,
  apiRequest,
  formatDateTimeFr,
  formatMad,
} from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type { AppointmentDto, PaymentTransactionDto } from '../types/api';

export function PaymentCheckoutPage() {
  const { appointmentId } = useParams<{ appointmentId: string }>();
  const { user } = useAuthStore();

  const [appointment, setAppointment] = useState<AppointmentDto | null>(null);
  const [scenario, setScenario] = useState<'APPROVE' | 'INSUFFICIENT_FUNDS' | 'NETWORK_DECLINE'>(
    'APPROVE'
  );
  const [holderName, setHolderName] = useState(
    user ? `${user.firstName} ${user.lastName}` : ''
  );
  const [remainingSeconds, setRemainingSeconds] = useState<number | null>(null);
  const [completedTx, setCompletedTx] = useState<PaymentTransactionDto | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    apiRequest<AppointmentDto[]>('/api/v1/appointments')
      .then((list) => {
        const found = list.find((a) => a.id === appointmentId) || null;
        setAppointment(found);
      })
      .catch((err) => setError(err.message));
  }, [appointmentId]);

  // Live 5-minute lock countdown
  useEffect(() => {
    if (!appointment?.lockExpiresAt) {
      setRemainingSeconds(null);
      return;
    }
    const update = () => {
      const diff = Math.max(
        0,
        Math.floor((new Date(appointment.lockExpiresAt!).getTime() - Date.now()) / 1000)
      );
      setRemainingSeconds(diff);
    };
    update();
    const timer = window.setInterval(update, 1000);
    return () => window.clearInterval(timer);
  }, [appointment]);

  async function handleCheckout(e: React.FormEvent) {
    e.preventDefault();
    if (!appointment) return;
    setSubmitting(true);
    setError(null);
    try {
      const idemKey = `checkout-${appointment.id}-${scenario}-${
        scenario === 'APPROVE' ? 'final' : Date.now()
      }`;
      const tx = await apiRequest<PaymentTransactionDto>('/api/v1/payments/checkout', {
        method: 'POST',
        body: JSON.stringify({
          appointmentId: appointment.id,
          idempotencyKey: idemKey,
          simulationScenario: scenario,
          holderDisplayName: holderName,
          maskedTestLast4: scenario === 'APPROVE' ? '4242' : '0002',
        }),
      });
      if (tx.status === 'PAID') {
        setCompletedTx(tx);
      } else {
        setError(tx.failureReason || 'Le paiement simulé a été refusé.');
      }
    } catch (err: any) {
      setError(err.message || 'Erreur lors du traitement du règlement.');
    } finally {
      setSubmitting(false);
    }
  }

  // ECRAN 11, CONFIRMATION DE PAIEMENT & RECU PDF (GUIDE.md 11-Confirmation-Paiement)
  if (completedTx) {
    return (
      <WorkspaceLayout
        title="Confirmation de règlement"
        subtitle="Votre consultation est confirmée et votre reçu numéroté est disponible."
      >
        <div className="mx-auto max-w-lg rounded-card border border-rule bg-paper p-8 space-y-6">
          <div className="text-center">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-status-ok-bg text-status-ok">
              <CheckCircle2 className="h-8 w-8" strokeWidth={1.75} />
            </div>
            <h2 className="mt-4 font-display text-2xl font-bold text-ink">
              Règlement confirmé
            </h2>
            <p className="mt-1 text-sm text-muted">
              Un justificatif numéroté sans rupture de séquence a été émis par l’établissement.
            </p>
          </div>

          <dl className="divide-y divide-dashed divide-rule border-y border-dashed border-rule py-3 text-sm">
            <div className="py-2.5 flex items-center justify-between">
              <dt className="text-muted">Référence facture</dt>
              <dd className="font-mono font-bold text-ink">{completedTx.invoiceNumber}</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between">
              <dt className="text-muted">Montant acquitté</dt>
              <dd className="font-bold text-ink tabular-nums">
                {formatMad(completedTx.amountMad)}
              </dd>
            </div>
            <div className="py-2.5 flex items-center justify-between">
              <dt className="text-muted">Établissement</dt>
              <dd className="text-ink">{completedTx.clinicName}</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between">
              <dt className="text-muted">Praticien</dt>
              <dd className="text-ink">{completedTx.doctorName}</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between">
              <dt className="text-muted">Date et heure</dt>
              <dd className="text-ink tabular-nums">{formatDateTimeFr(completedTx.paidAt)}</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between">
              <dt className="text-muted">Mode</dt>
              <dd className="text-muted">Simulation (carte de test •••• 4242)</dd>
            </div>
          </dl>

          <div className="space-y-2.5">
            <button
              type="button"
              onClick={() =>
                apiDownloadBlob(
                  `/api/v1/payments/${completedTx.id}/receipt-pdf`,
                  `${completedTx.invoiceNumber || 'recu'}.pdf`
                )
              }
              className="inline-flex h-11 w-full items-center justify-center gap-2 rounded-control bg-cobalt text-sm font-semibold text-paper hover:bg-deep"
            >
              <Download className="h-4 w-4" />
              <span>Télécharger le reçu officiel (PDF)</span>
            </button>

            <div className="grid grid-cols-2 gap-2.5">
              <Link
                to="/patient"
                className="inline-flex h-10 items-center justify-center rounded-control border border-rule text-xs font-medium text-ink hover:bg-mist"
              >
                Mon tableau de bord
              </Link>
              <Link
                to="/transactions"
                className="inline-flex h-10 items-center justify-center rounded-control border border-rule text-xs font-medium text-ink hover:bg-mist"
              >
                Historique des paiements
              </Link>
            </div>
          </div>
        </div>
      </WorkspaceLayout>
    );
  }

  // ECRAN 10, CHECKOUT DEUX COLONNES INSPIRE DE STRIPE EN MAD (GUIDE.md 10-Paiement)
  return (
    <WorkspaceLayout
      title="Règlement de la consultation"
      subtitle="Finalisez la confirmation de votre créneau médical en dirhams marocains (MAD)."
    >
      {!appointment ? (
        <DataStateView
          loading={!error}
          error={error}
          empty={Boolean(error)}
        />
      ) : (
        <div className="mx-auto max-w-[980px] rounded-card border border-rule bg-paper overflow-hidden grid lg:grid-cols-12">
          {/* Left Summary Column */}
          <div className="lg:col-span-5 bg-mist p-7 sm:p-9 flex flex-col justify-between">
            <div>
              <p className="text-xs font-semibold text-cobalt">{appointment.clinicName}</p>
              <p className="mt-2 font-display text-4xl font-bold text-ink tabular-nums">
                {formatMad(appointment.feeMad)}
              </p>
              <p className="mt-1 text-xs text-muted">
                Tarif conventionné en dirhams marocains
              </p>

              <dl className="mt-7 space-y-3 border-t border-rule pt-5 text-sm">
                <div className="flex justify-between gap-2">
                  <dt className="text-muted">Praticien</dt>
                  <dd className="font-semibold text-ink text-right">{appointment.doctorName}</dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-muted">Spécialité</dt>
                  <dd className="text-ink text-right">{appointment.doctorSpecialty}</dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-muted">Horaire réservé</dt>
                  <dd className="font-mono text-xs text-ink tabular-nums text-right">
                    {formatDateTimeFr(appointment.startTime)}
                  </dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-muted">Modalité</dt>
                  <dd className="text-ink">
                    {appointment.mode === 'VIDEO' ? 'Téléconsultation vidéo' : 'Présentiel'}
                  </dd>
                </div>
              </dl>
            </div>

            {remainingSeconds !== null && (
              <div className="mt-8 rounded-control bg-paper p-3.5 flex items-center justify-between text-xs">
                <span className="inline-flex items-center gap-1.5 text-muted">
                  <Clock className="h-3.5 w-3.5 text-cobalt" />
                  Maintien atomique du créneau
                </span>
                <span className="font-mono font-bold text-ink tabular-nums">
                  {Math.floor(remainingSeconds / 60)}:
                  {String(remainingSeconds % 60).padStart(2, '0')}
                </span>
              </div>
            )}
          </div>

          {/* Right Checkout Column */}
          <form onSubmit={handleCheckout} className="lg:col-span-7 p-7 sm:p-9 space-y-5">
            <div className="rounded-control border border-cobalt/30 bg-mist p-3.5 text-xs text-ink">
              <p className="font-bold text-cobalt">
                Mode démonstration, Prestataire de paiement simulé
              </p>
              <p className="mt-0.5 text-muted">
                Aucune donnée bancaire réelle (numéro PAN ou cryptogramme CVC) n’est collectée ni stockée, et aucun prélèvement réel n’est effectué.
              </p>
            </div>

            {error && (
              <div
                role="alert"
                className="rounded-control border border-status-danger bg-status-danger-bg p-3.5 text-xs text-status-danger flex items-start gap-2"
              >
                <AlertCircle className="h-4 w-4 shrink-0 mt-0.5" />
                <span>{error}</span>
              </div>
            )}

            <div>
              <label htmlFor="pay-holder" className="block text-xs font-medium text-muted mb-1">
                Nom du titulaire sur le reçu
              </label>
              <input
                id="pay-holder"
                type="text"
                required
                value={holderName}
                onChange={(e) => setHolderName(e.target.value)}
                className="h-11 w-full rounded-control border border-rule px-3.5 text-sm text-ink"
              />
            </div>

            <fieldset className="space-y-2">
              <legend className="text-xs font-medium text-muted mb-1">
                Scénario de transaction simulée à exécuter
              </legend>

              <label
                className={`flex items-center justify-between rounded-control border p-3.5 text-sm cursor-pointer ${
                  scenario === 'APPROVE'
                    ? 'border-cobalt bg-mist/60 font-medium'
                    : 'border-rule'
                }`}
              >
                <span className="flex items-center gap-2.5">
                  <input
                    type="radio"
                    name="scenario"
                    checked={scenario === 'APPROVE'}
                    onChange={() => setScenario('APPROVE')}
                  />
                  <span>Carte de démonstration acceptée (•••• 4242)</span>
                </span>
                <span className="text-xs text-status-ok font-semibold">Succès</span>
              </label>

              <label
                className={`flex items-center justify-between rounded-control border p-3.5 text-sm cursor-pointer ${
                  scenario === 'INSUFFICIENT_FUNDS'
                    ? 'border-cobalt bg-mist/60 font-medium'
                    : 'border-rule'
                }`}
              >
                <span className="flex items-center gap-2.5">
                  <input
                    type="radio"
                    name="scenario"
                    checked={scenario === 'INSUFFICIENT_FUNDS'}
                    onChange={() => setScenario('INSUFFICIENT_FUNDS')}
                  />
                  <span>Simuler un refus émetteur (provision insuffisante)</span>
                </span>
                <span className="text-xs text-status-danger font-semibold">Échec</span>
              </label>

              <label
                className={`flex items-center justify-between rounded-control border p-3.5 text-sm cursor-pointer ${
                  scenario === 'NETWORK_DECLINE'
                    ? 'border-cobalt bg-mist/60 font-medium'
                    : 'border-rule'
                }`}
              >
                <span className="flex items-center gap-2.5">
                  <input
                    type="radio"
                    name="scenario"
                    checked={scenario === 'NETWORK_DECLINE'}
                    onChange={() => setScenario('NETWORK_DECLINE')}
                  />
                  <span>Simuler une coupure réseau bancaire</span>
                </span>
                <span className="text-xs text-status-warn font-semibold">Timeout</span>
              </label>
            </fieldset>

            <button
              type="submit"
              disabled={submitting || remainingSeconds === 0}
              className="inline-flex h-12 w-full items-center justify-center gap-2 rounded-control bg-night text-sm font-semibold text-paper transition-colors duration-150 hover:bg-cobalt disabled:opacity-55"
            >
              <Lock className="h-4 w-4" />
              <span>
                {submitting
                  ? 'Traitement idempotent en cours…'
                  : `Payer ${formatMad(appointment.feeMad)} (simulation)`}
              </span>
            </button>
          </form>
        </div>
      )}
    </WorkspaceLayout>
  );
}

// ECRAN 12, HISTORIQUE DES TRANSACTIONS & FACTURES (GUIDE.md 12-Transactions)
export function TransactionsPage() {
  const { user } = useAuthStore();
  const [transactions, setTransactions] = useState<PaymentTransactionDto[]>([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [dateFilter, setDateFilter] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const canRefund =
    user?.primaryRole === 'CLINIC_ADMIN' ||
    user?.primaryRole === 'SUPER_ADMIN' ||
    user?.primaryRole === 'SECRETARY';

  async function loadTransactions() {
    setLoading(true);
    setError(null);
    try {
      const data = await apiRequest<PaymentTransactionDto[]>('/api/v1/payments');
      setTransactions(data);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadTransactions();
  }, []);

  async function handleRefund(tx: PaymentTransactionDto) {
    const raw = window.prompt(
      `Montant à rembourser en MAD (maximum ${tx.amountMad - tx.refundedAmountMad} MAD) :`,
      String(tx.amountMad - tx.refundedAmountMad)
    );
    if (!raw) return;
    try {
      await apiRequest(`/api/v1/payments/${tx.id}/refund`, {
        method: 'POST',
        body: JSON.stringify({
          refundAmountMad: Number(raw),
          reason: 'Remboursement validé depuis le journal des transactions',
        }),
      });
      loadTransactions();
    } catch (err: any) {
      alert(err.message);
    }
  }

  const filtered = transactions.filter((t) => {
    if (statusFilter && t.status !== statusFilter) return false;
    if (dateFilter && !(t.createdAt || '').startsWith(dateFilter)) return false;
    return true;
  });

  return (
    <WorkspaceLayout
      title="Historique des transactions et factures"
      subtitle="Filtrage par date et statut, alignement tabulaire des montants MAD et téléchargement direct des factures."
    >
      <div className="mb-5 rounded-card border border-rule bg-paper p-4 flex flex-wrap items-center gap-3">
        <div>
          <label htmlFor="tx-date" className="sr-only">
            Filtrer par date
          </label>
          <input
            id="tx-date"
            type="date"
            value={dateFilter}
            onChange={(e) => setDateFilter(e.target.value)}
            className="h-9 rounded-control border border-rule px-3 text-xs"
          />
        </div>

        <select
          aria-label="Filtrer par statut"
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="h-9 rounded-control border border-rule bg-paper px-3 text-xs"
        >
          <option value="">Tous les statuts</option>
          <option value="PAID">Réglé</option>
          <option value="FAILED">Échec</option>
          <option value="PARTIALLY_REFUNDED">Remboursement partiel</option>
          <option value="REFUNDED">Remboursé</option>
        </select>

        {(statusFilter || dateFilter) && (
          <button
            type="button"
            onClick={() => {
              setStatusFilter('');
              setDateFilter('');
            }}
            className="text-xs font-medium text-cobalt hover:text-deep"
          >
            Effacer les filtres
          </button>
        )}
      </div>

      {loading || error || filtered.length === 0 ? (
        <DataStateView
          loading={loading}
          error={error}
          empty={!loading && filtered.length === 0}
          emptyTitle="Aucune transaction correspondante"
          emptyDescription="Les paiements simulés et factures apparaîtront dans ce registre."
        />
      ) : (
        <section className="rounded-card border border-rule bg-paper overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-rule bg-mist text-xs font-medium text-muted">
                <tr>
                  <th className="px-6 py-3">N° Facture</th>
                  <th className="px-4 py-3">Date</th>
                  <th className="px-4 py-3">Établissement & Praticien</th>
                  <th className="px-4 py-3">Statut</th>
                  <th className="px-4 py-3 text-right">Montant</th>
                  <th className="px-6 py-3 text-right">Justificatif</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-rule">
                {filtered.map((tx) => (
                  <tr key={tx.id} className="hover:bg-mist/50">
                    <td className="px-6 py-3.5 font-mono text-xs font-semibold text-ink whitespace-nowrap">
                      {tx.invoiceNumber || ': '}
                    </td>
                    <td className="px-4 py-3.5 text-xs text-muted tabular-nums whitespace-nowrap">
                      {formatDateTimeFr(tx.paidAt || tx.createdAt)}
                    </td>
                    <td className="px-4 py-3.5">
                      <p className="font-medium text-ink">{tx.clinicName}</p>
                      <p className="text-xs text-muted">
                        {tx.doctorName}, Patient : {tx.patientName}
                      </p>
                    </td>
                    <td className="px-4 py-3.5">
                      <StatusPill status={tx.status} />
                    </td>
                    <td className="px-4 py-3.5 text-right font-semibold text-ink tabular-nums whitespace-nowrap">
                      {formatMad(tx.amountMad)}
                      {tx.refundedAmountMad > 0 && (
                        <span className="block text-xs font-normal text-status-warn">
                          Remboursé : -{formatMad(tx.refundedAmountMad)}
                        </span>
                      )}
                    </td>
                    <td className="px-6 py-3.5 text-right whitespace-nowrap">
                      <div className="inline-flex items-center gap-1.5">
                        {tx.invoiceNumber && (
                          <button
                            type="button"
                            onClick={() =>
                              apiDownloadBlob(
                                `/api/v1/payments/${tx.id}/receipt-pdf`,
                                `${tx.invoiceNumber}.pdf`
                              )
                            }
                            className="inline-flex h-8 items-center gap-1 rounded-control border border-rule px-2.5 text-xs font-medium text-ink hover:bg-mist"
                          >
                            <Download className="h-3.5 w-3.5" />
                            <span>Facture PDF</span>
                          </button>
                        )}
                        {canRefund &&
                          (tx.status === 'PAID' || tx.status === 'PARTIALLY_REFUNDED') && (
                            <button
                              type="button"
                              onClick={() => handleRefund(tx)}
                              className="inline-flex h-8 items-center gap-1 rounded-control border border-rule px-2.5 text-xs text-muted hover:bg-mist hover:text-ink"
                            >
                              <RotateCcw className="h-3.5 w-3.5" />
                              <span>Rembourser</span>
                            </button>
                          )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </WorkspaceLayout>
  );
}
