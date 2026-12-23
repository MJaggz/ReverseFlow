import { useEffect, useState } from 'react';
import { AuthProvider } from './hooks/useAuth';
import { AppShell } from './components/AppShell';
import { DiscoveryPage } from './pages/DiscoveryPage';
import { AuthPage } from './pages/AuthPage';
import { EventDetailsPage } from './pages/EventDetailsPage';
import { ConfirmationPage } from './pages/ConfirmationPage';
import { ReservationsPage } from './pages/ReservationsPage';
import { AnalyticsPage } from './pages/AnalyticsPage';

function routeFromHash() {
  const parts = window.location.hash.replace(/^#\/?/, '').split('/').filter(Boolean);
  return { name: parts[0] ?? 'events', id: parts[1] };
}

function RoutedApp() {
  const [route, setRoute] = useState(routeFromHash);
  useEffect(() => { const update = () => setRoute(routeFromHash()); window.addEventListener('hashchange', update); return () => window.removeEventListener('hashchange', update); }, []);
  const navigate = (path: string) => { window.location.hash = path; };
  const page = route.name === 'auth' ? <AuthPage navigate={navigate} />
    : route.name === 'events' && route.id ? <EventDetailsPage eventId={route.id} navigate={navigate} />
      : route.name === 'confirmation' && route.id ? <ConfirmationPage reservationId={route.id} navigate={navigate} />
        : route.name === 'reservations' ? <ReservationsPage navigate={navigate} />
          : route.name === 'analytics' ? <AnalyticsPage navigate={navigate} />
            : <DiscoveryPage navigate={navigate} />;
  return <AppShell route={route.name} navigate={navigate}>{page}</AppShell>;
}

export default function App() { return <AuthProvider><RoutedApp /></AuthProvider>; }
