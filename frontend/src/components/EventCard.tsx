import type { EventSummary } from '../types';

export function EventCard({ event, onOpen }: { event: EventSummary; onOpen: () => void }) {
  const date = new Date(event.startsAt);
  return <article className="event-card">
    <div className="event-art"><span>{date.toLocaleDateString('en-US', { month: 'short' }).toUpperCase()}</span><strong>{date.getDate()}</strong><small>{date.toLocaleDateString('en-US', { weekday: 'long' })}</small></div>
    <div className="event-card-body"><div className="eyebrow">{event.status}</div><h3>{event.name}</h3><p className="muted">{event.venueName}</p><p className="muted">{date.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit' })}</p><button className="button secondary full" onClick={onOpen}>View event <span>→</span></button></div>
  </article>;
}
