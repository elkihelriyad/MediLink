import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { KeyRound, ShieldCheck } from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import { MediLinkLogo } from '../components/brand/MediLinkLogo';
import { apiRequest } from '../lib/api';
import { defaultRouteForRole, useAuthStore } from '../store/authStore';
import type { AuthResponseDto } from '../types/api';

function AuthShell({
  title,
  subtitle,
  children,
}: {
  title: string;
  subtitle: string;
  children: React.ReactNode;
}) {
  return (
    <div className="min-h-screen grid lg:grid-cols-2 bg-paper text-ink">
      {/* Left Form Half */}
      <div className="flex flex-col justify-between px-6 py-8 sm:px-12 lg:px-16">
        <div>
          <Link to="/" aria-label="Retour à l'accueil MediLink">
            <MediLinkLogo />
          </Link>
        </div>

        <div className="mx-auto w-full max-w-[440px] py-8">
          <h1 className="font-display text-2xl sm:text-3xl font-bold text-ink">{title}</h1>
          <p className="mt-2 text-sm text-muted">{subtitle}</p>
          <div className="mt-7">{children}</div>
        </div>

        <p className="text-xs text-muted">
          Protection des données de santé conforme à la loi 09-08. Connexion chiffrée et journalisée.
        </p>
      </div>

      <div className="hidden lg:flex relative overflow-hidden bg-night text-paper p-14 flex-col justify-between">
        <img
          src="/assets/safi-wave-night.jpg"
          alt=""
          width={1024}
          height={768}
          className="absolute inset-0 h-full w-full object-cover opacity-85"
        />
        <div
          aria-hidden="true"
          className="absolute inset-0"
          style={{
            background:
              'linear-gradient(180deg, rgba(16,30,56,0.55) 0%, rgba(16,30,56,0.88) 100%)',
          }}
        />
        <div className="relative z-10">
          <span className="inline-flex items-center gap-2 rounded-full bg-[var(--color-night-surface)] px-3.5 py-1.5 text-xs text-[var(--color-night-muted)]">
            <ShieldCheck className="h-3.5 w-3.5" />
            Authentification et traçabilité multi-établissements
          </span>
        </div>

        <div className="relative z-10 max-w-md">
          <h2 className="font-display text-3xl font-bold text-paper">
            Votre espace MediLink
          </h2>
          <p className="mt-3 text-sm text-[var(--color-night-muted)]">
            Retrouvez vos rendez-vous, vos documents et vos téléconsultations dans les établissements du réseau.
          </p>
        </div>
      </div>
    </div>
  );
}

export function LoginPage() {
  const navigate = useNavigate();
  const { setSession } = useAuthStore();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [step, setStep] = useState<'CREDENTIALS' | 'TWO_FACTOR' | 'EMAIL_OTP'>('CREDENTIALS');
  const [challengeToken, setChallengeToken] = useState('');
  const [code, setCode] = useState('');
  const [maskedTarget, setMaskedTarget] = useState<string | null>(null);
  const [expiresMinutes, setExpiresMinutes] = useState<number | null>(null);
  const [totpEnrolled, setTotpEnrolled] = useState(true);
  const [totpSecretManual, setTotpSecretManual] = useState<string | null>(null);
  const [totpProvisioningUri, setTotpProvisioningUri] = useState<string | null>(null);
  const [copiedSecret, setCopiedSecret] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  async function handleLoginSubmit(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await apiRequest<AuthResponseDto>('/api/v1/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      });
      if (res.status === 'AUTHENTICATED' && res.accessToken && res.user) {
        setSession(res.accessToken, res.refreshToken, res.user);
        navigate(defaultRouteForRole(res.user.primaryRole));
      } else if (res.status === 'TWO_FACTOR_REQUIRED') {
        setChallengeToken(res.challengeToken || '');
        setMaskedTarget(res.maskedDestination || null);
        setExpiresMinutes(res.expiresInMinutes || 5);
        setTotpEnrolled(res.totpEnrolled ?? true);
        setTotpSecretManual(res.totpSecretManual || null);
        setTotpProvisioningUri(res.totpProvisioningUri || null);
        setCopiedSecret(false);
        setStep('TWO_FACTOR');
      } else if (res.status === 'OTP_REQUIRED') {
        setMaskedTarget(res.maskedDestination || null);
        setExpiresMinutes(res.expiresInMinutes || 10);
        setStep('EMAIL_OTP');
      }
    } catch (err: any) {
      setError(err.message || 'Identifiants incorrects.');
    } finally {
      setLoading(false);
    }
  }

  async function handleVerifyCode(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res =
        step === 'TWO_FACTOR'
          ? await apiRequest<AuthResponseDto>('/api/v1/auth/verify-2fa', {
              method: 'POST',
              body: JSON.stringify({ challengeToken, code }),
            })
          : await apiRequest<AuthResponseDto>('/api/v1/auth/verify-otp', {
              method: 'POST',
              body: JSON.stringify({ email, otpCode: code }),
            });

      if (res.status === 'AUTHENTICATED' && res.accessToken && res.user) {
        setSession(res.accessToken, res.refreshToken, res.user);
        navigate(defaultRouteForRole(res.user.primaryRole));
      }
    } catch (err: any) {
      setError(err.message || 'Code de vérification invalide.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <AuthShell
      title={
        step === 'CREDENTIALS'
          ? 'Connexion à votre espace'
          : 'Vérification en deux étapes'
      }
      subtitle={
        step === 'CREDENTIALS'
          ? 'Accédez à vos rendez-vous, téléconsultations ou outils d’établissement.'
          : 'Saisissez le code à 6 chiffres généré par votre application TOTP ou reçu par notification.'
      }
    >
      {error && (
        <div
          role="alert"
          className="mb-5 rounded-control border border-status-danger bg-status-danger-bg px-4 py-3 text-sm text-status-danger"
        >
          {error}
        </div>
      )}

      {step === 'CREDENTIALS' ? (
        <>
          <form onSubmit={handleLoginSubmit} className="space-y-4">
            <div>
              <label htmlFor="login-email" className="block text-sm font-medium text-ink mb-1.5">
                Adresse e-mail
              </label>
              <input
                id="login-email"
                name="email"
                type="email"
                autoComplete="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="prenom.nom@exemple.ma"
                className="h-11 w-full rounded-control border border-rule bg-paper px-3.5 text-base sm:text-sm text-ink"
              />
            </div>

            <div>
              <div className="flex items-center justify-between mb-1.5">
                <label htmlFor="login-password" className="text-sm font-medium text-ink">
                  Mot de passe
                </label>
                <Link
                  to="/recuperation"
                  className="text-xs font-medium text-cobalt hover:text-deep"
                >
                  Mot de passe oublié ?
                </Link>
              </div>
              <input
                id="login-password"
                name="password"
                type="password"
                autoComplete="current-password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="h-11 w-full rounded-control border border-rule bg-paper px-3.5 text-base sm:text-sm text-ink"
              />
            </div>

            <button
              type="submit"
              disabled={loading}
              className="h-11 w-full rounded-control bg-cobalt text-sm font-semibold text-paper transition-colors duration-150 hover:bg-deep disabled:opacity-55"
            >
              {loading ? 'Connexion en cours…' : 'Se connecter'}
            </button>
          </form>

          <p className="mt-5 text-center text-sm text-muted">
            Nouveau patient sur le réseau ?{' '}
            <Link to="/inscription" className="font-medium text-cobalt hover:text-deep">
              Créer un compte patient
            </Link>
          </p>
        </>
      ) : (
        <form onSubmit={handleVerifyCode} className="space-y-4">
          {step === 'TWO_FACTOR' && !totpEnrolled && totpProvisioningUri && totpSecretManual && (
            <div className="rounded-control border border-rule bg-mist p-4 space-y-3">
              <div className="text-xs font-semibold text-ink">
                Première connexion : configurez votre application d’authentification (TOTP)
              </div>
              <div className="flex flex-col sm:flex-row items-center gap-4">
                <div className="rounded-control bg-paper p-2 border border-rule shrink-0">
                  <QRCodeSVG value={totpProvisioningUri} size={124} />
                </div>
                <div className="space-y-2 text-xs text-muted">
                  <p>
                    Scannez ce QR code avec Google Authenticator, Authy, 2FAS ou Microsoft Authenticator, puis saisissez le code à 6 chiffres ci-dessous.
                  </p>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-ink bg-paper border border-rule rounded px-2 py-1 select-all">
                      {totpSecretManual}
                    </span>
                    <button
                      type="button"
                      onClick={() => {
                        navigator.clipboard?.writeText(totpSecretManual);
                        setCopiedSecret(true);
                      }}
                      className="text-xs font-medium text-cobalt hover:text-deep"
                    >
                      {copiedSecret ? 'Copiée' : 'Copier la clé'}
                    </button>
                  </div>
                  <p className="text-[11px]">
                    Par sécurité, ce QR code ne sera plus affiché après validation de votre premier code TOTP.
                  </p>
                </div>
              </div>
            </div>
          )}

          {maskedTarget && (
            <div className="rounded-control bg-mist p-3.5 text-xs text-ink">
              {step === 'TWO_FACTOR' ? (
                <span>
                  Utilisez votre application d’authentification TOTP ou le code de secours envoyé à{' '}
                  <strong>{maskedTarget}</strong>
                  {expiresMinutes ? ` (valable ${expiresMinutes} min)` : ''}.
                </span>
              ) : (
                <span>
                  Code d’activation envoyé à <strong>{maskedTarget}</strong>
                  {expiresMinutes ? ` (valable ${expiresMinutes} min)` : ''}.
                </span>
              )}
            </div>
          )}

          <div>
            <label htmlFor="otp-code" className="block text-sm font-medium text-ink mb-1.5">
              Code de sécurité à 6 chiffres
            </label>
            <input
              id="otp-code"
              type="text"
              inputMode="numeric"
              pattern="[0-9]{6}"
              maxLength={6}
              autoFocus
              required
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
              placeholder="000000"
              className="h-12 w-full rounded-control border border-rule bg-paper px-4 text-center font-mono text-xl tracking-widest text-ink"
            />
          </div>

          <button
            type="submit"
            disabled={loading || code.length !== 6}
            className="h-11 w-full rounded-control bg-cobalt text-sm font-semibold text-paper transition-colors duration-150 hover:bg-deep disabled:opacity-55"
          >
            {loading ? 'Vérification…' : 'Valider et ouvrir la session'}
          </button>

          <button
            type="button"
            onClick={() => {
              setStep('CREDENTIALS');
              setCode('');
              setTotpEnrolled(true);
              setTotpSecretManual(null);
              setTotpProvisioningUri(null);
              setCopiedSecret(false);
              setError(null);
            }}
            className="w-full text-center text-sm text-muted hover:text-ink"
          >
            Retour aux identifiants
          </button>
        </form>
      )}
    </AuthShell>
  );
}

export function RegisterPage() {
  const navigate = useNavigate();
  const { setSession } = useAuthStore();

  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [birthDate, setBirthDate] = useState('');
  const [password, setPassword] = useState('');
  const [otpChannel, setOtpChannel] = useState<'EMAIL' | 'SMS'>('EMAIL');
  const [consentAccepted, setConsentAccepted] = useState(false);

  const [otpStep, setOtpStep] = useState(false);
  const [otpCode, setOtpCode] = useState('');
  const [maskedTarget, setMaskedTarget] = useState<string | null>(null);
  const [expiresMinutes, setExpiresMinutes] = useState(10);
  const [resendCooldown, setResendCooldown] = useState(0);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const t = window.setTimeout(() => setResendCooldown((s) => s - 1), 1000);
    return () => window.clearTimeout(t);
  }, [resendCooldown]);

  async function handleRegister(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    setInfoMsg(null);
    try {
      const res = await apiRequest<AuthResponseDto>('/api/v1/auth/register', {
        method: 'POST',
        body: JSON.stringify({
          firstName,
          lastName,
          email,
          phone,
          birthDate: birthDate || null,
          password,
          consentAccepted,
          otpChannel,
          policyVersion: 'v1.0-0908-2026',
        }),
      });
      setMaskedTarget(res.maskedDestination || null);
      setExpiresMinutes(res.expiresInMinutes || 10);
      setResendCooldown(60);
      setInfoMsg(res.message || null);
      setOtpStep(true);
    } catch (err: any) {
      setError(err.message || 'Échec de l’inscription.');
    } finally {
      setLoading(false);
    }
  }

  async function handleResendOtp() {
    setLoading(true);
    setError(null);
    setInfoMsg(null);
    try {
      const res = await apiRequest<AuthResponseDto>('/api/v1/auth/resend-otp', {
        method: 'POST',
        body: JSON.stringify({ email, otpChannel }),
      });
      setMaskedTarget(res.maskedDestination || maskedTarget);
      setExpiresMinutes(res.expiresInMinutes || 10);
      setResendCooldown(60);
      setInfoMsg(res.message || 'Nouveau code envoyé.');
    } catch (err: any) {
      setError(err.message || 'Impossible de renvoyer le code.');
    } finally {
      setLoading(false);
    }
  }

  async function handleConfirmOtp(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await apiRequest<AuthResponseDto>('/api/v1/auth/verify-otp', {
        method: 'POST',
        body: JSON.stringify({ email, otpCode }),
      });
      if (res.accessToken && res.user) {
        setSession(res.accessToken, res.refreshToken, res.user);
        navigate('/patient');
      }
    } catch (err: any) {
      setError(err.message || 'Code invalide.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <AuthShell
      title={otpStep ? 'Activez votre compte patient' : 'Créer un compte patient'}
      subtitle={
        otpStep
          ? 'Saisissez le code à usage unique envoyé pour valider votre identité.'
          : 'Réservez vos consultations et gérez le suivi médical de vos proches en toute confidentialité.'
      }
    >
      {error && (
        <div
          role="alert"
          className="mb-5 rounded-control border border-status-danger bg-status-danger-bg px-4 py-3 text-sm text-status-danger"
        >
          {error}
        </div>
      )}

      {!otpStep ? (
        <form onSubmit={handleRegister} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label htmlFor="reg-first" className="block text-sm font-medium text-ink mb-1">
                Prénom
              </label>
              <input
                id="reg-first"
                type="text"
                required
                value={firstName}
                onChange={(e) => setFirstName(e.target.value)}
                className="h-11 w-full rounded-control border border-rule bg-paper px-3 text-sm text-ink"
              />
            </div>
            <div>
              <label htmlFor="reg-last" className="block text-sm font-medium text-ink mb-1">
                Nom
              </label>
              <input
                id="reg-last"
                type="text"
                required
                value={lastName}
                onChange={(e) => setLastName(e.target.value)}
                className="h-11 w-full rounded-control border border-rule bg-paper px-3 text-sm text-ink"
              />
            </div>
          </div>

          <div>
            <label htmlFor="reg-email" className="block text-sm font-medium text-ink mb-1">
              Adresse e-mail
            </label>
            <input
              id="reg-email"
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="h-11 w-full rounded-control border border-rule bg-paper px-3 text-sm text-ink"
            />
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label htmlFor="reg-phone" className="block text-sm font-medium text-ink mb-1">
                Téléphone mobile
              </label>
              <input
                id="reg-phone"
                type="tel"
                placeholder="+212 6..."
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                className="h-11 w-full rounded-control border border-rule bg-paper px-3 text-sm text-ink"
              />
            </div>
            <div>
              <label htmlFor="reg-birth" className="block text-sm font-medium text-ink mb-1">
                Date de naissance
              </label>
              <input
                id="reg-birth"
                type="date"
                value={birthDate}
                onChange={(e) => setBirthDate(e.target.value)}
                className="h-11 w-full rounded-control border border-rule bg-paper px-3 text-sm text-ink"
              />
            </div>
          </div>

          <div>
            <label htmlFor="reg-pwd" className="block text-sm font-medium text-ink mb-1">
              Mot de passe (8 caractères minimum)
            </label>
            <input
              id="reg-pwd"
              type="password"
              minLength={8}
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              className="h-11 w-full rounded-control border border-rule bg-paper px-3 text-sm text-ink"
            />
          </div>

          <fieldset className="rounded-control border border-rule p-3 space-y-2">
            <legend className="px-1 text-xs font-medium text-muted">
              Canal de réception du code de vérification
            </legend>
            <div className="flex flex-wrap gap-4 text-xs text-ink">
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input
                  type="radio"
                  name="otpChannel"
                  checked={otpChannel === 'EMAIL'}
                  onChange={() => setOtpChannel('EMAIL')}
                />
                <span>Par e-mail</span>
              </label>
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input
                  type="radio"
                  name="otpChannel"
                  checked={otpChannel === 'SMS'}
                  disabled={!phone.trim()}
                  onChange={() => setOtpChannel('SMS')}
                />
                <span>Par SMS (téléphone requis)</span>
              </label>
            </div>
          </fieldset>

          <label className="flex items-start gap-2.5 rounded-control bg-mist p-3.5 text-xs text-ink cursor-pointer">
            <input
              type="checkbox"
              required
              checked={consentAccepted}
              onChange={(e) => setConsentAccepted(e.target.checked)}
              className="mt-0.5 h-4 w-4 rounded border-rule text-cobalt"
            />
            <span>
              J’accepte explicitement le traitement sécurisé de mes données de santé dans le cadre de ma prise en charge MediLink (consentement horodaté v1.0-0908, révocable depuis mes paramètres).
            </span>
          </label>

          <button
            type="submit"
            disabled={loading}
            className="h-11 w-full rounded-control bg-cobalt text-sm font-semibold text-paper transition-colors duration-150 hover:bg-deep disabled:opacity-55"
          >
            {loading ? 'Création du compte…' : 'Recevoir mon code d’activation'}
          </button>

          <p className="text-center text-sm text-muted">
            Déjà inscrit ?{' '}
            <Link to="/connexion" className="font-medium text-cobalt hover:text-deep">
              Se connecter
            </Link>
          </p>
        </form>
      ) : (
        <form onSubmit={handleConfirmOtp} className="space-y-4">
          <div className="rounded-control bg-mist p-3.5 text-xs text-ink space-y-1">
            {infoMsg && <p className="font-medium">{infoMsg}</p>}
            {maskedTarget && (
              <p className="text-muted">
                Destinataire : <strong className="text-ink">{maskedTarget}</strong> (validité :{' '}
                {expiresMinutes} minutes).
              </p>
            )}
          </div>

          <div>
            <label htmlFor="reg-otp" className="block text-sm font-medium text-ink mb-1.5">
              Code à usage unique (6 chiffres)
            </label>
            <input
              id="reg-otp"
              type="text"
              inputMode="numeric"
              maxLength={6}
              required
              value={otpCode}
              onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, ''))}
              className="h-12 w-full rounded-control border border-rule bg-paper px-4 text-center font-mono text-xl tracking-widest text-ink"
            />
          </div>

          <button
            type="submit"
            disabled={loading || otpCode.length !== 6}
            className="h-11 w-full rounded-control bg-cobalt text-sm font-semibold text-paper transition-colors duration-150 hover:bg-deep disabled:opacity-55"
          >
            {loading ? 'Activation…' : 'Activer mon compte'}
          </button>

          <button
            type="button"
            disabled={loading || resendCooldown > 0}
            onClick={handleResendOtp}
            className="w-full text-center text-xs font-medium text-cobalt hover:text-deep disabled:text-muted"
          >
            {resendCooldown > 0
              ? `Renvoyer un code dans ${resendCooldown} s`
              : 'Renvoyer un nouveau code'}
          </button>
        </form>
      )}
    </AuthShell>
  );
}

export function PasswordRecoveryPage() {
  const [email, setEmail] = useState('');
  const [otpCode, setOtpCode] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [step, setStep] = useState<'ASK' | 'CONFIRM' | 'DONE'>('ASK');
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  async function requestCode(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      await apiRequest<{ message: string }>(
        '/api/v1/auth/password-recovery/request',
        { method: 'POST', body: JSON.stringify({ email }) }
      );
      setStep('CONFIRM');
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  async function confirmReset(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      await apiRequest('/api/v1/auth/password-recovery/confirm', {
        method: 'POST',
        body: JSON.stringify({ email, otpCode, newPassword }),
      });
      setStep('DONE');
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  return (
    <AuthShell
      title="Récupération de compte"
      subtitle="Réinitialisez votre mot de passe en toute sécurité avec révocation automatique des sessions précédentes."
    >
      {error && (
        <div
          role="alert"
          className="mb-4 rounded-control border border-status-danger bg-status-danger-bg px-4 py-3 text-sm text-status-danger"
        >
          {error}
        </div>
      )}

      {step === 'ASK' && (
        <form onSubmit={requestCode} className="space-y-4">
          <div>
            <label htmlFor="rec-email" className="block text-sm font-medium text-ink mb-1.5">
              Adresse e-mail du compte
            </label>
            <input
              id="rec-email"
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="h-11 w-full rounded-control border border-rule bg-paper px-3.5 text-sm text-ink"
            />
          </div>
          <button
            type="submit"
            disabled={loading}
            className="h-11 w-full rounded-control bg-cobalt text-sm font-semibold text-paper hover:bg-deep"
          >
            {loading ? 'Envoi…' : 'Envoyer le code de récupération'}
          </button>
          <p className="text-center text-sm text-muted">
            <Link to="/connexion" className="font-medium text-cobalt">
              Retour à la connexion
            </Link>
          </p>
        </form>
      )}

      {step === 'CONFIRM' && (
        <form onSubmit={confirmReset} className="space-y-4">
          <p className="rounded-control bg-mist p-3 text-xs text-muted">
            Si un compte correspond à cette adresse, un code de récupération à 6 chiffres vient d’être envoyé (validité : 15 minutes).
          </p>
          <div>
            <label htmlFor="rec-otp" className="block text-sm font-medium text-ink mb-1">
              Code à 6 chiffres
            </label>
            <input
              id="rec-otp"
              type="text"
              maxLength={6}
              required
              value={otpCode}
              onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, ''))}
              className="h-11 w-full rounded-control border border-rule bg-paper px-3.5 font-mono text-sm"
            />
          </div>
          <div>
            <label htmlFor="rec-new-pwd" className="block text-sm font-medium text-ink mb-1">
              Nouveau mot de passe (8 caractères min.)
            </label>
            <input
              id="rec-new-pwd"
              type="password"
              minLength={8}
              required
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              className="h-11 w-full rounded-control border border-rule bg-paper px-3.5 text-sm"
            />
          </div>
          <button
            type="submit"
            disabled={loading}
            className="h-11 w-full rounded-control bg-cobalt text-sm font-semibold text-paper hover:bg-deep"
          >
            Enregistrer le nouveau mot de passe
          </button>
        </form>
      )}

      {step === 'DONE' && (
        <div className="rounded-card bg-mist p-6 text-center space-y-4">
          <KeyRound className="mx-auto h-8 w-8 text-cobalt" />
          <p className="text-sm font-medium text-ink">
            Votre mot de passe a été mis à jour et vos anciennes sessions ont été révoquées.
          </p>
          <Link
            to="/connexion"
            className="inline-flex h-10 items-center rounded-control bg-cobalt px-5 text-sm font-medium text-paper"
          >
            Se connecter maintenant
          </Link>
        </div>
      )}
    </AuthShell>
  );
}
