import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { CheckCircle2, QrCode, ShieldAlert } from 'lucide-react';
import { PublicLayout } from '../components/layout/PublicLayout';
import { apiRequest, formatDateTimeFr } from '../lib/api';
import { StatusPill } from '../components/ui/StatusPill';

interface VerificationPayload {
  authentic: boolean;
  verificationCode: string;
  status: string;
  currentlyActiveVersion: boolean;
  versionNumber: number;
  clinicName: string;
  clinicCity: string;
  doctorName: string;
  doctorLicense: string;
  patientInitials: string;
  linesCount: number;
  signedAt: string;
  validUntil: string;
  signatureHash: string;
  signatureNature: string;
}

export function PublicVerifyPrescriptionPage() {
  const { code: paramCode } = useParams<{ code?: string }>();
  const [codeInput, setCodeInput] = useState(paramCode || '');
  const [result, setResult] = useState<VerificationPayload | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  async function verify(codeToCheck: string) {
    if (!codeToCheck.trim()) return;
    setLoading(true);
    setError(null);
    setResult(null);
    try {
      const data = await apiRequest<VerificationPayload>(
        `/api/v1/public/prescriptions/verify/${encodeURIComponent(codeToCheck.trim())}`
      );
      setResult(data);
    } catch (err: any) {
      setError(err.message || 'Code de vérification introuvable.');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (paramCode) {
      setCodeInput(paramCode);
      verify(paramCode);
    }
  }, [paramCode]);

  return (
    <PublicLayout>
      <div className="mx-auto max-w-[780px] px-5 py-12 sm:px-8 sm:py-16">
        <div className="bg-paper p-2 sm:p-4">
          <div className="flex items-center gap-3">
            <div className="flex h-11 w-11 items-center justify-center rounded-control bg-mist text-cobalt">
              <QrCode className="h-5 w-5" strokeWidth={1.75} />
            </div>
            <div>
              <h1 className="font-display text-2xl sm:text-3xl font-bold text-ink">
                Vérification publique d’ordonnance
              </h1>
              <p className="text-sm text-muted">
                Contrôlez l’authenticité et la version active d’une prescription MediLink sans exposer le diagnostic médical.
              </p>
            </div>
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              verify(codeInput);
            }}
            className="mt-6 flex flex-col gap-3 sm:flex-row"
          >
            <label htmlFor="rx-verify-code" className="sr-only">
              Code de vérification figurant sous le QR code
            </label>
            <input
              id="rx-verify-code"
              type="text"
              value={codeInput}
              onChange={(e) => setCodeInput(e.target.value)}
              placeholder="Ex. RX-2026-4F9A1C2B8E"
              className="h-11 flex-1 rounded-control border border-rule bg-paper px-3.5 font-mono text-sm text-ink"
              required
            />
            <button
              type="submit"
              disabled={loading}
              className="h-11 rounded-control bg-cobalt px-5 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep disabled:opacity-55"
            >
              {loading ? 'Vérification…' : 'Vérifier le document'}
            </button>
          </form>

          {error && (
            <div
              role="alert"
              className="mt-6 rounded-card border border-status-danger bg-status-danger-bg p-5 text-status-danger"
            >
              <div className="flex items-start gap-3">
                <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0" />
                <div>
                  <p className="font-semibold">Ordonnance non reconnue</p>
                  <p className="mt-1 text-sm">{error}</p>
                </div>
              </div>
            </div>
          )}

          {result && (
            <div className="mt-6 rounded-card bg-mist p-6 space-y-5">
              <div className="flex flex-wrap items-center justify-between gap-3 border-b border-rule pb-4">
                <div className="flex items-center gap-2.5">
                  <CheckCircle2 className="h-5 w-5 text-status-ok" strokeWidth={1.75} />
                  <span className="font-semibold text-ink">
                    Signature cryptographique authentifiée
                  </span>
                </div>
                <StatusPill
                  status={result.status}
                  customLabel={
                    result.currentlyActiveVersion
                      ? `Version active v${result.versionNumber}`
                      : `Version remplacée v${result.versionNumber}`
                  }
                />
              </div>

              <dl className="grid gap-4 sm:grid-cols-2 text-sm">
                <div>
                  <dt className="text-xs text-muted">Praticien signataire</dt>
                  <dd className="mt-0.5 font-semibold text-ink">
                    {result.doctorName} ({result.doctorLicense})
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted">Établissement émetteur</dt>
                  <dd className="mt-0.5 font-semibold text-ink">
                    {result.clinicName}, {result.clinicCity}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted">Initiales du patient & lignes</dt>
                  <dd className="mt-0.5 text-ink tabular-nums">
                    {result.patientInitials}, {result.linesCount} spécialité(s) prescrite(s)
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-muted">Horodatage de signature</dt>
                  <dd className="mt-0.5 text-ink tabular-nums">
                    {formatDateTimeFr(result.signedAt)}
                  </dd>
                </div>
              </dl>

              <div className="rounded-control bg-paper p-4 border border-rule">
                <p className="text-xs text-muted">Empreinte SHA-256 du document</p>
                <p className="mt-1 break-all font-mono text-xs text-ink">{result.signatureHash}</p>
                <p className="mt-2 text-xs text-muted">{result.signatureNature}</p>
              </div>
            </div>
          )}
        </div>
      </div>
    </PublicLayout>
  );
}

export function ConfirmAttendancePage() {
  const { token } = useParams<{ token: string }>();
  const [state, setState] = useState<'loading' | 'ok' | 'err'>('loading');
  const [startTime, setStartTime] = useState('');

  useEffect(() => {
    if (!token) return;
    apiRequest<{ confirmed: boolean; startTime: string }>(
      `/api/v1/public/appointments/confirm-attendance/${token}`,
      { method: 'POST' }
    )
      .then((res) => {
        setStartTime(res.startTime);
        setState('ok');
      })
      .catch(() => setState('err'));
  }, [token]);

  return (
    <PublicLayout>
      <div className="mx-auto max-w-[560px] px-5 py-16 text-center">
        <div className="rounded-card border border-rule bg-paper p-8">
          {state === 'loading' && <p className="text-sm text-muted">Confirmation de votre présence…</p>}
          {state === 'ok' && (
            <>
              <CheckCircle2 className="mx-auto h-10 w-10 text-status-ok" />
              <h1 className="mt-4 font-display text-2xl font-bold text-ink">
                Votre présence est confirmée
              </h1>
              <p className="mt-2 text-sm text-muted">
                L’équipe d’accueil a bien enregistré votre confirmation pour le créneau du{' '}
                <span className="font-medium text-ink">{formatDateTimeFr(startTime)}</span>.
              </p>
              <Link
                to="/connexion"
                className="mt-6 inline-flex h-10 items-center rounded-control bg-cobalt px-5 text-sm font-medium text-paper"
              >
                Ouvrir mon espace patient
              </Link>
            </>
          )}
          {state === 'err' && (
            <>
              <ShieldAlert className="mx-auto h-10 w-10 text-status-danger" />
              <h1 className="mt-4 font-display text-2xl font-bold text-ink">
                Lien de confirmation expiré ou invalide
              </h1>
              <Link
                to="/connexion"
                className="mt-6 inline-flex h-10 items-center rounded-control bg-cobalt px-5 text-sm font-medium text-paper"
              >
                Accéder à mon compte
              </Link>
            </>
          )}
        </div>
      </div>
    </PublicLayout>
  );
}
