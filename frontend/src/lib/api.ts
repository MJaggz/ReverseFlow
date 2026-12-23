import type {
  ApiErrorPayload, AuthResponse, EventDetail, EventSummary, Page, Reservation,
  SeatAvailabilityResponse,
} from '../types';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api/v1';

export class ApiClientError extends Error {
  status: number;
  code: string;
  fieldErrors: Record<string, string>;

  constructor(payload: ApiErrorPayload, status: number) {
    super(payload.message ?? 'Something went wrong. Please try again.');
    this.name = 'ApiClientError';
    this.status = payload.status ?? status;
    this.code = payload.code ?? 'REQUEST_FAILED';
    this.fieldErrors = payload.fieldErrors ?? {};
  }
}

let accessToken: string | null = localStorage.getItem('reserveflow.accessToken');

export function setAccessToken(token: string | null) {
  accessToken = token;
  if (token) localStorage.setItem('reserveflow.accessToken', token);
  else localStorage.removeItem('reserveflow.accessToken');
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers);
  headers.set('Content-Type', 'application/json');
  if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`);
  const response = await fetch(`${API_BASE_URL}${path}`, { ...options, headers });
  if (!response.ok) {
    let payload: ApiErrorPayload = {};
    try { payload = await response.json() as ApiErrorPayload; } catch { /* empty response */ }
    if (response.status === 401) setAccessToken(null);
    throw new ApiClientError(payload, response.status);
  }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

export const api = {
  register: (email: string, password: string) => request<AuthResponse>('/auth/register', {
    method: 'POST', body: JSON.stringify({ email, password }),
  }),
  login: (email: string, password: string) => request<AuthResponse>('/auth/login', {
    method: 'POST', body: JSON.stringify({ email, password }),
  }),
  listEvents: (page = 0, size = 20) => request<Page<EventSummary>>(`/events?page=${page}&size=${size}`),
  getEvent: (eventId: string) => request<EventDetail>(`/events/${eventId}`),
  getSeats: (eventId: string) => request<SeatAvailabilityResponse>(`/events/${eventId}/seats`),
  createHold: (eventId: string, eventSeatIds: string[]) => request<Reservation>(`/events/${eventId}/holds`, {
    method: 'POST', headers: { 'Idempotency-Key': crypto.randomUUID() },
    body: JSON.stringify({ eventSeatIds }),
  }),
  getReservation: (id: string) => request<Reservation>(`/reservations/${id}`),
  confirm: (id: string) => request<Reservation>(`/holds/${id}/confirm`, { method: 'POST' }),
  cancel: (id: string) => request<Reservation>(`/reservations/${id}/cancel`, { method: 'POST' }),
  history: () => request<Reservation[]>('/reservations'),
};

export function websocketUrl() {
  return import.meta.env.VITE_WS_URL ?? 'ws://localhost:8080/ws';
}
