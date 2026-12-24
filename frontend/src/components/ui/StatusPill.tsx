import type { AppointmentStatus } from '../../types/api';

interface StatusPillProps {
  status: AppointmentStatus | string;
  customLabel?: string;
}

const STATUS_MAP: Record<string, { label: string; classes: string }> = {
  CONFIRMED: { label: 'Confirmé', classes: 'bg-status-ok-bg text-status-ok' },
  PAID: { label: 'Réglé', classes: 'bg-status-ok-bg text-status-ok' },
  SIGNED: { label: 'Signée immuable', classes: 'bg-status-ok-bg text-status-ok' },
  LIVE: { label: 'En cours', classes: 'bg-status-ok-bg text-status-ok' },
  IN_PROGRESS: { label: 'En consultation', classes: 'bg-status-ok-bg text-status-ok' },
  COMPLETED: { label: 'Terminé', classes: 'bg-mist text-ink' },
  LOCKED: { label: 'Verrouillé (5 min)', classes: 'bg-status-warn-bg text-status-warn' },
  PATIENT_WAITING: { label: 'Salle d’attente', classes: 'bg-status-warn-bg text-status-warn' },
  WAITING: { label: 'En liste d’attente', classes: 'bg-status-warn-bg text-status-warn' },
  OFFERED: { label: 'Créneau proposé (10 min)', classes: 'bg-status-warn-bg text-status-warn' },
  DRAFT: { label: 'Brouillon', classes: 'bg-status-warn-bg text-status-warn' },
  PARTIALLY_REFUNDED: { label: 'Remboursement partiel', classes: 'bg-status-warn-bg text-status-warn' },
  CANCELLED: { label: 'Annulé', classes: 'bg-status-danger-bg text-status-danger' },
  FAILED: { label: 'Échec', classes: 'bg-status-danger-bg text-status-danger' },
  NO_SHOW: { label: 'Non honoré', classes: 'bg-status-danger-bg text-status-danger' },
  EXPIRED: { label: 'Expiré', classes: 'bg-mist text-muted' },
  SUPERSEDED: { label: 'Remplacée', classes: 'bg-mist text-muted' },
  REFUNDED: { label: 'Remboursé', classes: 'bg-mist text-muted' },
  UNPAID: { label: 'À régler', classes: 'bg-status-warn-bg text-status-warn' },
};

export function StatusPill({ status, customLabel }: StatusPillProps) {
  const entry = STATUS_MAP[status] || {
    label: status,
    classes: 'bg-mist text-muted',
  };
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-medium ${entry.classes}`}
    >
      {customLabel || entry.label}
    </span>
  );
}
