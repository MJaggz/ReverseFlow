export type EventStatus = 'DRAFT' | 'SCHEDULED' | 'CANCELLED' | 'COMPLETED';
export type SeatState = 'AVAILABLE' | 'HELD' | 'CONFIRMED';
export type ReservationStatus = 'HELD' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED';

export interface EventSummary {
  id: string;
  name: string;
  slug: string;
  startsAt: string;
  endsAt: string;
  status: EventStatus;
  venueId: string;
  venueName: string;
}

export interface EventDetail extends EventSummary {
  description: string | null;
  venue: { id: string; name: string; timezone: string; address: string | null };
}

export interface SeatAvailability {
  eventSeatId: string;
  seatId: string;
  section: string;
  rowLabel: string;
  seatNumber: number;
  mapX: number | null;
  mapY: number | null;
  state: SeatState;
}

export interface SeatAvailabilityResponse {
  eventId: string;
  seats: SeatAvailability[];
}

export interface ReservationItem {
  eventSeatId: string;
  seatId: string;
  section: string;
  rowLabel: string;
  seatNumber: number;
  priceMinor: number;
}

export interface Reservation {
  id: string;
  eventId: string;
  status: ReservationStatus;
  holdExpiresAt: string | null;
  confirmedAt: string | null;
  cancelledAt: string | null;
  confirmationReference: string | null;
  items: ReservationItem[];
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  userId: string;
  email: string;
}

export interface ApiErrorPayload {
  status?: number;
  code?: string;
  message?: string;
  fieldErrors?: Record<string, string>;
}

export interface Page<T> {
  content: T[];
  totalPages: number;
  totalElements: number;
  number: number;
  size: number;
}

export interface AvailabilityUpdate {
  eventId: string;
  changes: { eventSeatId: string; state: SeatState }[];
  occurredAt: string;
}
