import type { AvailabilityUpdate } from '../types';
import { websocketUrl } from './api';

export function subscribeToAvailability(eventId: string, onUpdate: (update: AvailabilityUpdate) => void) {
  let socket: WebSocket | null = null;
  let stopped = false;
  let retry: number | undefined;
  const subscriptionId = `seat-${eventId}`;

  const connect = () => {
    socket = new WebSocket(websocketUrl());
    socket.onopen = () => {
      socket?.send('CONNECT\naccept-version:1.2\nhost:localhost\n\n\0');
    };
    socket.onmessage = (event) => {
      const frame = String(event.data);
      if (frame.startsWith('CONNECTED')) {
        socket?.send(`SUBSCRIBE\nid:${subscriptionId}\ndestination:/topic/events/${eventId}/availability\nack:auto\n\n\0`);
      } else if (frame.startsWith('MESSAGE')) {
        const body = frame.split('\n\n')[1]?.replace('\0', '');
        if (body) {
          try { onUpdate(JSON.parse(body) as AvailabilityUpdate); } catch { /* ignore malformed notification */ }
        }
      }
    };
    socket.onclose = () => {
      if (!stopped) retry = window.setTimeout(connect, 1500);
    };
  };
  connect();
  return () => {
    stopped = true;
    if (retry) window.clearTimeout(retry);
    socket?.close();
  };
}
