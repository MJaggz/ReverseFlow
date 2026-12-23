import { useEffect, useState } from 'react';

export function useCountdown(expiresAt: string | null) {
  const [remaining, setRemaining] = useState(() => expiresAt ? Math.max(0, new Date(expiresAt).getTime() - Date.now()) : 0);
  useEffect(() => {
    if (!expiresAt) return undefined;
    const update = () => setRemaining(Math.max(0, new Date(expiresAt).getTime() - Date.now()));
    update();
    const timer = window.setInterval(update, 1000);
    return () => window.clearInterval(timer);
  }, [expiresAt]);
  const minutes = Math.floor(remaining / 60000);
  const seconds = Math.floor((remaining % 60000) / 1000).toString().padStart(2, '0');
  return { remaining, label: `${minutes}:${seconds}`, expired: remaining === 0 };
}
