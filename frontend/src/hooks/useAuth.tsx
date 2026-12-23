/* eslint-disable react-refresh/only-export-components */
import { createContext, useContext, useMemo, useState, type ReactNode } from 'react';
import { api, setAccessToken } from '../lib/api';

interface AuthContextValue {
  email: string | null;
  userId: string | null;
  isAuthenticated: boolean;
  signIn: (email: string, password: string, register?: boolean) => Promise<void>;
  signOut: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [email, setEmail] = useState(localStorage.getItem('reserveflow.email'));
  const [userId, setUserId] = useState(localStorage.getItem('reserveflow.userId'));

  const value = useMemo<AuthContextValue>(() => ({
    email, userId, isAuthenticated: Boolean(email && userId),
    async signIn(nextEmail, password, register = false) {
      const result = register ? await api.register(nextEmail, password) : await api.login(nextEmail, password);
      setAccessToken(result.accessToken);
      localStorage.setItem('reserveflow.email', result.email);
      localStorage.setItem('reserveflow.userId', result.userId);
      setEmail(result.email); setUserId(result.userId);
    },
    signOut() {
      setAccessToken(null); localStorage.removeItem('reserveflow.email'); localStorage.removeItem('reserveflow.userId');
      setEmail(null); setUserId(null);
    },
  }), [email, userId]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider');
  return context;
}
