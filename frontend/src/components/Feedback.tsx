export function LoadingState({ label = 'Loading' }: { label?: string }) {
  return <div className="state-panel" role="status"><span className="spinner" /> {label}…</div>;
}

export function EmptyState({ title, message }: { title: string; message: string }) {
  return <div className="state-panel empty-state"><span className="empty-icon">◌</span><h3>{title}</h3><p>{message}</p></div>;
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return <div className="state-panel error-panel" role="alert"><strong>We hit a snag.</strong><p>{message}</p>{onRetry && <button className="button secondary" onClick={onRetry}>Try again</button>}</div>;
}
