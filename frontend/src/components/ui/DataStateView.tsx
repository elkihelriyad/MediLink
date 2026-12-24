import { AlertCircle, Inbox } from 'lucide-react';

interface DataStateViewProps {
  loading?: boolean;
  error?: string | null;
  empty?: boolean;
  emptyTitle?: string;
  emptyDescription?: string;
  actionLabel?: string;
  onAction?: () => void;
  onRetry?: () => void;
  skeletonRows?: number;
}

export function DataStateView({
  loading,
  error,
  empty,
  emptyTitle = 'Aucune donnée enregistrée',
  emptyDescription = 'Les éléments apparaîtront ici dès leur création.',
  actionLabel,
  onAction,
  onRetry,
  skeletonRows = 3,
}: DataStateViewProps) {
  if (loading) {
    return (
      <div className="space-y-3 py-4" role="status" aria-label="Chargement en cours">
        {Array.from({ length: skeletonRows }).map((_, idx) => (
          <div key={idx} className="h-14 w-full animate-pulse rounded-control bg-mist" />
        ))}
      </div>
    );
  }

  if (error) {
    return (
      <div
        role="alert"
        className="rounded-card border border-status-danger bg-status-danger-bg p-5 text-status-danger"
      >
        <div className="flex items-start gap-3">
          <AlertCircle className="mt-0.5 h-5 w-5 shrink-0" strokeWidth={1.75} />
          <div className="min-w-0 flex-1">
            <p className="font-semibold">Impossible de charger les informations</p>
            <p className="mt-1 text-sm">{error}</p>
            {onRetry && (
              <button
                type="button"
                onClick={onRetry}
                className="mt-3 rounded-control bg-paper px-3.5 py-1.5 text-sm font-medium text-ink transition-colors duration-150 hover:bg-mist"
              >
                Réessayer
              </button>
            )}
          </div>
        </div>
      </div>
    );
  }

  if (empty) {
    return (
      <div className="rounded-card bg-mist p-8 text-center">
        <Inbox className="mx-auto h-7 w-7 text-muted" strokeWidth={1.75} />
        <p className="mt-3 font-medium text-ink">{emptyTitle}</p>
        <p className="mx-auto mt-1 max-w-md text-sm text-muted">{emptyDescription}</p>
        {actionLabel && onAction && (
          <button
            type="button"
            onClick={onAction}
            className="mt-4 inline-flex items-center rounded-control bg-cobalt px-4 py-2 text-sm font-medium text-paper transition-colors duration-150 hover:bg-deep"
          >
            {actionLabel}
          </button>
        )}
      </div>
    );
  }

  return null;
}
