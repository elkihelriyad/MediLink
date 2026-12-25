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
  const [quote, setQuote] = useState<{
    grossAmountMad: number;
    discountAmountMad: number;
    netAmountMad: number;
    insuranceConventionRate: number;
    currency: string;
    lockExpiresAt: string | null;
  } | null>(null);
  const [holderName, setHolderName] = useState(
    user ? `${user.firstName} ${user.lastName}` : ''
  );
  const [cardNumber, setCardNumber] = useState('4242 4242 4242 4242');
  const [cardExpiry, setCardExpiry] = useState('12/28');
  const [cardCvc, setCardCvc] = useState('123');
  const [scenario, setScenario] = useState<'APPROVE' | 'INSUFFICIENT_FUNDS' | 'NETWORK_TIMEOUT'>('APPROVE');
  const [checkoutStep, setCheckoutStep] = useState<'CARD' | 'THREE_DS'>('CARD');
  const [threeDsCode, setThreeDsCode] = useState('');
  const [attemptNumber, setAttemptNumber] = useState(1);
  const [remainingSeconds, setRemainingSeconds] = useState<number | null>(null);
  const [completedTx, setCompletedTx] = useState<PaymentTransactionDto | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const digitsOnly = cardNumber.replace(/\D/g, '');
  const maskedLast4 = digitsOnly.length >= 4 ? digitsOnly.slice(-4) : '4242';

  function selectTestCard(preset: 'APPROVE' | 'INSUFFICIENT_FUNDS' | 'NETWORK_TIMEOUT') {
    setScenario(preset);
    setError(null);
    if (preset === 'APPROVE') {
      setCardNumber('4242 4242 4242 4242');
    } else if (preset === 'INSUFFICIENT_FUNDS') {
      setCardNumber('4000 0000 0000 0002');
    } else {
      setCardNumber('4000 0000 0000 0099');
    }
    setCardExpiry('12/28');
    setCardCvc('123');
  }

  function handleCardNumberChange(val: string) {
    const clean = val.replace(/\D/g, '').slice(0, 16);
    const formatted = clean.replace(/(\d{4})(?=\d)/g, '$1 ');
    setCardNumber(formatted);
    if (clean.endsWith('0002')) setScenario('INSUFFICIENT_FUNDS');
    else if (clean.endsWith('0099')) setScenario('NETWORK_TIMEOUT');
    else setScenario('APPROVE');
  }

  function handleExpiryChange(val: string) {
    const clean = val.replace(/\D/g, '').slice(0, 4);
    if (clean.length >= 3) {
      setCardExpiry(`${clean.slice(0, 2)}/${clean.slice(2)}`);
    } else {
      setCardExpiry(clean);
    }
  }

  useEffect(() => {
    if (!appointmentId) return;
    Promise.all([
      apiRequest<AppointmentDto[]>('/api/v1/appointments'),
      apiRequest<any>(`/api/v1/payments/quote/${appointmentId}`).catch(() => null),
    ])
      .then(([list, q]) => {
        const found = list.find((a) => a.id === appointmentId) || null;
        setAppointment(found);
        if (q) setQuote(q);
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

  function handleCardContinue(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    if (digitsOnly.length < 16) {
      setError('Veuillez saisir un numéro de carte de test à 16 chiffres.');
      return;
    }
    if (!/^\d{2}\/\d{2}$/.test(cardExpiry)) {
      setError('Date d’expiration invalide (format MM/AA).');
      return;
    }
    if (cardCvc.replace(/\D/g, '').length < 3) {
      setError('Code de sécurité CVC invalide (3 chiffres).');
      return;
    }
    setThreeDsCode('');
    setCheckoutStep('THREE_DS');
  }

  async function handleCheckout(e: React.FormEvent) {
    e.preventDefault();
    if (!appointment) return;
    if (threeDsCode.trim() !== '123456') {
      setError('Code 3D Secure invalide. Pour cette démo, saisissez 123456.');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const idemKey = `checkout-${appointment.id}-${appointment.scheduleVersion || 1}-a${attemptNumber}`;
      const tx = await apiRequest<PaymentTransactionDto>('/api/v1/payments/checkout', {
        method: 'POST',
        body: JSON.stringify({
          appointmentId: appointment.id,
          idempotencyKey: idemKey,
          simulationScenario: scenario,
          holderDisplayName: holderName,
          maskedTestLast4: maskedLast4,
        }),
      });
      if (tx.status === 'PAID') {
        setCompletedTx(tx);
      } else {
        setAttemptNumber((n) => n + 1);
        setCheckoutStep('CARD');
        setError(tx.failureReason || 'Le paiement a été refusé.');
      }
    } catch (err: any) {
      setAttemptNumber((n) => n + 1);
      setCheckoutStep('CARD');
      setError(err.message || 'Erreur lors du traitement du règlement.');
    } finally {
      setSubmitting(false);
    }
  }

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
              <dd className="text-muted">
                Passerelle test (carte •••• {completedTx.cardLast4Masked || '4242'})
              </dd>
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
                {formatMad(quote?.netAmountMad ?? appointment.netPayableMad ?? appointment.feeMad)}
              </p>
              <p className="mt-1 text-xs text-muted">
                Net à payer en dirhams marocains
              </p>

              <dl className="mt-7 space-y-3 border-t border-rule pt-5 text-sm">
                <div className="flex justify-between gap-2">
                  <dt className="text-muted">Tarif brut de l’acte</dt>
                  <dd className="text-ink tabular-nums">
                    {formatMad(quote?.grossAmountMad ?? appointment.feeMad)}
                  </dd>
                </div>
                {(quote?.discountAmountMad ?? appointment.discountAmountMad ?? 0) > 0 && (
                  <div className="flex justify-between gap-2">
                    <dt className="text-muted">
                      Convention déclarée ({quote?.insuranceConventionRate ?? 0} %)
                    </dt>
                    <dd className="text-status-ok font-medium tabular-nums">
                      -{formatMad(quote?.discountAmountMad ?? appointment.discountAmountMad ?? 0)}
                    </dd>
                  </div>
                )}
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
          {checkoutStep === 'CARD' ? (
            <form onSubmit={handleCardContinue} className="lg:col-span-7 p-7 sm:p-9 space-y-5">
              <div className="rounded-control border border-cobalt/30 bg-mist p-3.5 text-xs text-ink">
                <p className="font-bold text-cobalt">
                  Passerelle de test CMI / Stripe-ready — Aucun débit réel
                </p>
                <p className="mt-0.5 text-muted">
                  Utilisez une carte fictive ci-dessous : le numéro complet et le CVC ne quittent jamais votre navigateur.
                </p>
              </div>

              <div className="space-y-1.5">
                <p className="text-xs font-medium text-muted">Cartes de démonstration rapide</p>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => selectTestCard('APPROVE')}
                    className={`rounded-control border px-2.5 py-1 text-xs font-medium transition-colors ${
                      scenario === 'APPROVE'
                        ? 'border-status-ok bg-status-ok-bg text-status-ok'
                        : 'border-rule bg-paper text-ink hover:bg-mist'
                    }`}
                  >
                    •••• 4242 — Acceptée
                  </button>
                  <button
                    type="button"
                    onClick={() => selectTestCard('INSUFFICIENT_FUNDS')}
                    className={`rounded-control border px-2.5 py-1 text-xs font-medium transition-colors ${
                      scenario === 'INSUFFICIENT_FUNDS'
                        ? 'border-status-danger bg-status-danger-bg text-status-danger'
                        : 'border-rule bg-paper text-ink hover:bg-mist'
                    }`}
                  >
                    •••• 0002 — Refusée
                  </button>
                  <button
                    type="button"
                    onClick={() => selectTestCard('NETWORK_TIMEOUT')}
                    className={`rounded-control border px-2.5 py-1 text-xs font-medium transition-colors ${
                      scenario === 'NETWORK_TIMEOUT'
                        ? 'border-cobalt bg-mist text-cobalt'
                        : 'border-rule bg-paper text-ink hover:bg-mist'
                    }`}
                  >
                    •••• 0099 — Timeout
                  </button>
                </div>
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
                  Nom du titulaire de la carte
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

              <div>
                <label htmlFor="pay-card" className="block text-xs font-medium text-muted mb-1">
                  Numéro de carte de test
                </label>
                <input
                  id="pay-card"
                  type="text"
                  inputMode="numeric"
                  required
                  value={cardNumber}
                  onChange={(e) => handleCardNumberChange(e.target.value)}
                  placeholder="4242 4242 4242 4242"
                  className="h-11 w-full rounded-control border border-rule px-3.5 font-mono text-sm tracking-wider text-ink"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label htmlFor="pay-expiry" className="block text-xs font-medium text-muted mb-1">
                    Expiration (MM/AA)
                  </label>
                  <input
                    id="pay-expiry"
                    type="text"
                    inputMode="numeric"
                    required
                    value={cardExpiry}
                    onChange={(e) => handleExpiryChange(e.target.value)}
                    placeholder="12/28"
                    className="h-11 w-full rounded-control border border-rule px-3.5 font-mono text-sm text-ink"
                  />
                </div>
                <div>
                  <label htmlFor="pay-cvc" className="block text-xs font-medium text-muted mb-1">
                    Code CVC
                  </label>
                  <input
                    id="pay-cvc"
                    type="password"
                    inputMode="numeric"
                    maxLength={4}
                    required
                    value={cardCvc}
                    onChange={(e) => setCardCvc(e.target.value.replace(/\D/g, '').slice(0, 4))}
                    placeholder="123"
                    className="h-11 w-full rounded-control border border-rule px-3.5 font-mono text-sm text-ink"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={remainingSeconds === 0}
                className="inline-flex h-12 w-full items-center justify-center gap-2 rounded-control bg-night text-sm font-semibold text-paper transition-colors duration-150 hover:bg-cobalt disabled:opacity-55"
              >
                <Lock className="h-4 w-4" />
                <span>
                  Continuer vers 3D Secure —{' '}
                  {formatMad(quote?.netAmountMad ?? appointment.netPayableMad ?? appointment.feeMad)}
                </span>
              </button>
            </form>
          ) : (
            <form onSubmit={handleCheckout} className="lg:col-span-7 p-7 sm:p-9 space-y-5">
              <div className="rounded-control border border-rule bg-mist p-4 space-y-1">
                <p className="text-xs font-bold text-ink">
                  Vérification 3D Secure (banque de démonstration)
                </p>
                <p className="text-xs text-muted">
                  Carte <span className="font-mono text-ink">•••• {maskedLast4}</span> — Montant :{' '}
                  <strong className="text-ink">
                    {formatMad(quote?.netAmountMad ?? appointment.netPayableMad ?? appointment.feeMad)}
                  </strong>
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
                <label htmlFor="pay-3ds" className="block text-xs font-medium text-muted mb-1">
                  Code de confirmation 3D Secure (code test : <span className="font-mono font-bold text-ink">123456</span>)
                </label>
                <input
                  id="pay-3ds"
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  autoFocus
                  required
                  value={threeDsCode}
                  onChange={(e) => setThreeDsCode(e.target.value.replace(/\D/g, ''))}
                  placeholder="123456"
                  className="h-12 w-full rounded-control border border-rule px-4 text-center font-mono text-xl tracking-widest text-ink"
                />
              </div>

              <button
                type="submit"
                disabled={submitting || remainingSeconds === 0 || threeDsCode.length !== 6}
                className="inline-flex h-12 w-full items-center justify-center gap-2 rounded-control bg-night text-sm font-semibold text-paper transition-colors duration-150 hover:bg-cobalt disabled:opacity-55"
              >
                <Lock className="h-4 w-4" />
                <span>
                  {submitting
                    ? 'Autorisation bancaire en cours…'
                    : `Valider et payer ${formatMad(quote?.netAmountMad ?? appointment.netPayableMad ?? appointment.feeMad)}`}
                </span>
              </button>

              <button
                type="button"
                onClick={() => {
                  setCheckoutStep('CARD');
                  setError(null);
                }}
                className="w-full text-center text-xs text-muted hover:text-ink"
              >
                Modifier la carte de test
              </button>
            </form>
          )}
        </div>
      )}
    </WorkspaceLayout>
  );
}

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
