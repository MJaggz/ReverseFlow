import { useEffect, useState } from 'react';
import { api, ApiClientError } from '../lib/api';
import type { EventSummary } from '../types';
import { EventCard } from '../components/EventCard';
import { EmptyState, ErrorState, LoadingState } from '../components/Feedback';

export function DiscoveryPage({ navigate }: { navigate: (path: string) => void }) {
  const [events, setEvents] = useState<EventSummary[]>([]); const [loading, setLoading] = useState(true); const [error, setError] = useState('');
  const load = () => { setLoading(true); setError(''); api.listEvents().then(result => setEvents(result.content)).catch((err: unknown) => setError(err instanceof ApiClientError ? err.message : 'Events could not be loaded.')).finally(() => setLoading(false)); };
  useEffect(load, []);
  return <div className="container page-shell">
    <section className="hero"><div><p className="eyebrow">Live inventory, less uncertainty</p><h1>Make plans worth holding onto.</h1><p className="hero-copy">Discover standout events, choose your exact seats, and reserve with confidence.</p><div className="hero-pills"><span>● PostgreSQL-backed inventory</span><span>● Real-time seat updates</span></div></div><div className="hero-orbit"><span className="orbit-ring ring-one" /><span className="orbit-ring ring-two" /><span className="orbit-core">RF</span></div></section>
    <section className="section-heading"><div><p className="eyebrow">Curated for you</p><h2>Upcoming events</h2></div><span className="result-count">{events.length} events</span></section>
    {loading ? <LoadingState label="Finding events" /> : error ? <ErrorState message={error} onRetry={load} /> : events.length === 0 ? <EmptyState title="Nothing on the calendar yet" message="Check back soon for newly scheduled events." /> : <div className="event-grid">{events.map(event => <EventCard key={event.id} event={event} onOpen={() => navigate(`#/events/${event.id}`)} />)}</div>}
  </div>;
}
