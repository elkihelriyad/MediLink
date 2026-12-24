
interface MediLinkLogoProps {
  variant?: 'dark-ink' | 'light-ink';
  compact?: boolean;
}

export function MediLinkLogo({ variant = 'dark-ink', compact = false }: MediLinkLogoProps) {
  const isLight = variant === 'light-ink';
  return (
    <span className="inline-flex items-center gap-2.5 select-none">
      <img
        src={isLight ? '/medilink-footer.svg' : '/medilink-icon.svg'}
        width="34"
        height="34"
        alt=""
        className="shrink-0 object-contain"
      />
      {!compact && (
        <span
          className={`font-display text-xl font-bold tracking-tight ${
            isLight ? 'text-paper' : 'text-ink'
          }`}
        >
          MediLink
        </span>
      )}
    </span>
  );
}
