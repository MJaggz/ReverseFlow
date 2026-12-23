import type { ReactNode } from 'react';
import { useAuth } from '../hooks/useAuth';

export function AppShell({ children, route, navigate }: { children: ReactNode; route: string; navigate: (path: string) => void }) {
  const auth = useAuth();
  return <div className="app-root">
    <header className="topbar"><div className="container nav-row">
      <button className="brand" onClick={() => navigate('#/')} aria-label="ReserveFlow home"><span className="brand-mark">R</span><span>Reserve<span className="brand-accent">Flow</span></span></button>
      <nav className="nav-links" aria-label="Primary navigation">
        <button className={route === 'events' ? 'nav-link active' : 'nav-link'} onClick={() => navigate('#/')}>Discover</button>
        {auth.isAuthenticated && <><button className={route === 'reservations' ? 'nav-link active' : 'nav-link'} onClick={() => navigate('#/reservations')}>My reservations</button><button className={route === 'analytics' ? 'nav-link active' : 'nav-link'} onClick={() => navigate('#/analytics')}>Analytics</button></>}
      </nav>
      <div className="nav-actions">{auth.isAuthenticated ? <><span className="user-chip">{auth.email}</span><button className="button ghost small" onClick={auth.signOut}>Sign out</button></> : <button className="button primary small" onClick={() => navigate('#/auth')}>Sign in</button>}</div>
    </div></header>
    <main>{children}</main>
    <footer className="footer"><div className="container footer-row"><span>ReserveFlow</span><span>Reliable reservations, thoughtfully engineered.</span></div></footer>
  </div>;
}
