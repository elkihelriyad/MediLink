import { useAuthStore } from '../store/authStore';

export class ApiClientError extends Error {
  status: number;
  code: string;
  fieldErrors?: Record<string, string>;

  constructor(status: number, code: string, message: string, fieldErrors?: Record<string, string>) {
    super(message);
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

export async function apiRequest<T>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  const { accessToken, clearSession } = useAuthStore.getState();
  const headers = new Headers(options.headers || {});
  if (!(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (accessToken && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${accessToken}`);
  }

  const response = await fetch(path, {
    ...options,
    headers,
  });

  if (response.status === 204) {
    return undefined as T;
  }

  const contentType = response.headers.get('content-type') || '';
  const isJson = contentType.includes('application/json');
  const payload = isJson ? await response.json() : await response.text();

  if (!response.ok) {
    if (response.status === 401 && accessToken && !path.includes('/api/v1/auth/')) {
      clearSession();
    }
    if (isJson && payload && typeof payload === 'object') {
      throw new ApiClientError(
        response.status,
        payload.code || 'API_ERROR',
        payload.message || 'La requête n’a pas pu aboutir.',
        payload.fieldErrors
      );
    }
    throw new ApiClientError(
      response.status,
      'HTTP_ERROR',
      typeof payload === 'string' && payload ? payload : 'Erreur réseau lors de la communication avec le serveur.'
    );
  }

  return payload as T;
}

export async function apiDownloadBlob(path: string, filename: string): Promise<void> {
  const { accessToken } = useAuthStore.getState();
  const headers = new Headers();
  const isPdf = filename.toLowerCase().endsWith('.pdf');
  if (isPdf) {
    headers.set('Accept', 'application/pdf');
  }
  if (accessToken) {
    headers.set('Authorization', `Bearer ${accessToken}`);
  }
  let blob: Blob;
  try {
    const res = await fetch(path, { headers });
    if (!res.ok) {
      alert('Impossible de télécharger le document demandé. Veuillez réessayer.');
      return;
    }
    blob = await res.blob();
    if (blob.size === 0) {
      alert('Le document reçu est vide. Veuillez réessayer.');
      return;
    }
    if (isPdf) {
      const header = await blob.slice(0, 5).text();
      const trailer = await blob.slice(-1024).text();
      if (header !== '%PDF-' || !trailer.trimEnd().endsWith('%%EOF')) {
        alert('Le PDF reçu est incomplet ou invalide. Veuillez réessayer.');
        return;
      }
    }
  } catch {
    alert('Le téléchargement a été interrompu. Veuillez réessayer.');
    return;
  }
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  // Give the browser time to start reading the file after the click.
  window.setTimeout(() => URL.revokeObjectURL(url), 30_000);
}

export function formatAuditActionFr(action: string): string {
  const labels: Record<string, string> = {
    LOGIN_SUCCESS: 'Connexion authentifiée',
    LOGIN_FAILED: 'Tentative de connexion refusée',
    SESSION_REVOKED: 'Révocation de session active',
    APPOINTMENT_LOCKED_5MIN: 'Verrouillage atomique de créneau (5 min)',
    APPOINTMENT_CONFIRMED: 'Confirmation de rendez-vous',
    APPOINTMENT_CANCELLED: 'Annulation de rendez-vous',
    APPOINTMENT_RESCHEDULED: 'Reprogrammation de rendez-vous',
    PAYMENT_PAID: 'Règlement MAD confirmé',
    PAYMENT_REFUNDED: 'Remboursement enregistré',
    EHR_VIEWED: 'Consultation du dossier médical',
    MEDICAL_RECORD_VIEWED: 'Consultation du dossier médical',
    MEDICAL_RECORD_UPDATED: 'Mise à jour du dossier médical',
    EHR_UPDATED: 'Mise à jour du dossier médical',
    EHR_NOTE_CREATED: 'Signature d’observation clinique',
    CONSULTATION_NOTE_ADDED: 'Signature d’observation clinique',
    EMERGENCY_BREAK_GLASS: 'Accès d’urgence « bris de glace »',
    PRESCRIPTION_SIGNED: 'Signature d’ordonnance numérique QR',
    PRESCRIPTION_AMENDED: 'Amendement d’ordonnance (nouvelle version)',
    DOCUMENT_UPLOADED: 'Dépôt de document médical chiffré',
    DOCUMENT_DOWNLOADED: 'Téléchargement de document médical',
    CONSENT_UPDATED: 'Mise à jour du consentement patient',
    TELECONSULTATION_ENTERED: 'Entrée dans la salle de téléconsultation',
    TELECONSULTATION_STARTED: 'Ouverture d’appel vidéo WebRTC',
    TELECONSULTATION_ENDED: 'Clôture de la téléconsultation',
    TELECONSULTATION_INCIDENT: 'Bascule audio seul / incident réseau',
    GUEST_INVITE_CREATED: 'Invitation d’un tiers autorisé',
    CLINIC_CREATED: 'Raccordement d’un établissement',
    STAFF_ASSIGNED: 'Affectation d’un collaborateur',
    GDPR_EXPORT: 'Export des données personnelles (loi 09-08)',
    GDPR_ERASURE: 'Anonymisation du compte personnel',
  };
  return labels[action] || action;
}

export function formatMad(amount: number | string | null | undefined): string {
  const num = typeof amount === 'string' ? parseFloat(amount) : (amount ?? 0);
  return new Intl.NumberFormat('fr-MA', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(Number.isFinite(num) ? num : 0) + '\u00A0MAD';
}

export function formatDateTimeFr(iso: string | null | undefined): string {
  if (!iso) return ': ';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat('fr-FR', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(d);
}

export function formatDateFr(iso: string | null | undefined): string {
  if (!iso) return ': ';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat('fr-FR', {
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  }).format(d);
}

export function formatTimeFr(iso: string | null | undefined): string {
  if (!iso) return ': ';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso.slice(11, 16);
  return new Intl.DateTimeFormat('fr-FR', {
    hour: '2-digit',
    minute: '2-digit',
  }).format(d);
}
