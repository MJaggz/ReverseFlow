CREATE TABLE app_users (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL DEFAULT 'USER',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_app_users_email UNIQUE (email),
    CONSTRAINT ck_app_users_role CHECK (role IN ('USER', 'ADMIN'))
);

CREATE TABLE venues (
    id UUID PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    timezone VARCHAR(64) NOT NULL DEFAULT 'UTC',
    address VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE seats (
    id UUID PRIMARY KEY,
    venue_id UUID NOT NULL REFERENCES venues(id),
    section VARCHAR(64) NOT NULL,
    row_label VARCHAR(32) NOT NULL,
    seat_number INTEGER NOT NULL,
    map_x INTEGER,
    map_y INTEGER,
    CONSTRAINT uq_seats_venue_location UNIQUE (venue_id, section, row_label, seat_number),
    CONSTRAINT ck_seats_number_positive CHECK (seat_number > 0)
);

CREATE TABLE events (
    id UUID PRIMARY KEY,
    venue_id UUID NOT NULL REFERENCES venues(id),
    name VARCHAR(200) NOT NULL,
    slug VARCHAR(220) NOT NULL,
    description TEXT,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'SCHEDULED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_events_slug UNIQUE (slug),
    CONSTRAINT ck_events_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'CANCELLED', 'COMPLETED')),
    CONSTRAINT ck_events_time_order CHECK (ends_at > starts_at)
);

CREATE TABLE reservations (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id),
    event_id UUID NOT NULL REFERENCES events(id),
    status VARCHAR(32) NOT NULL,
    hold_expires_at TIMESTAMPTZ,
    confirmed_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    confirmation_reference VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reservations_confirmation_reference UNIQUE (confirmation_reference),
    CONSTRAINT ck_reservations_status CHECK (status IN ('HELD', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT ck_reservations_hold_expiry CHECK (
        (status = 'HELD' AND hold_expires_at IS NOT NULL)
        OR (status <> 'HELD')
    )
);

CREATE TABLE event_seats (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events(id),
    seat_id UUID NOT NULL REFERENCES seats(id),
    price_minor INTEGER NOT NULL,
    state VARCHAR(32) NOT NULL DEFAULT 'AVAILABLE',
    current_reservation_id UUID REFERENCES reservations(id),
    hold_expires_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_event_seats_event_seat UNIQUE (event_id, seat_id),
    CONSTRAINT ck_event_seats_price_nonnegative CHECK (price_minor >= 0),
    CONSTRAINT ck_event_seats_state CHECK (state IN ('AVAILABLE', 'HELD', 'CONFIRMED')),
    CONSTRAINT ck_event_seats_owner_state CHECK (
        (state = 'AVAILABLE' AND current_reservation_id IS NULL AND hold_expires_at IS NULL)
        OR (state = 'HELD' AND current_reservation_id IS NOT NULL AND hold_expires_at IS NOT NULL)
        OR (state = 'CONFIRMED' AND current_reservation_id IS NOT NULL AND hold_expires_at IS NULL)
    )
);

CREATE TABLE reservation_items (
    id UUID PRIMARY KEY,
    reservation_id UUID NOT NULL REFERENCES reservations(id) ON DELETE CASCADE,
    event_seat_id UUID NOT NULL REFERENCES event_seats(id),
    price_minor INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reservation_items_reservation_seat UNIQUE (reservation_id, event_seat_id),
    CONSTRAINT ck_reservation_items_price_nonnegative CHECK (price_minor >= 0)
);

CREATE TABLE idempotency_records (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id),
    idempotency_key VARCHAR(255) NOT NULL,
    request_hash VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL,
    response_code INTEGER,
    response_body TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_idempotency_records_user_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT ck_idempotency_records_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED'))
);

CREATE INDEX idx_events_venue_starts_at ON events (venue_id, starts_at);
CREATE INDEX idx_events_status_starts_at ON events (status, starts_at);
CREATE INDEX idx_seats_venue ON seats (venue_id);
CREATE INDEX idx_reservations_user_created_at ON reservations (user_id, created_at DESC);
CREATE INDEX idx_reservations_event_status ON reservations (event_id, status);
CREATE INDEX idx_event_seats_event_state ON event_seats (event_id, state);
CREATE INDEX idx_event_seats_current_reservation ON event_seats (current_reservation_id);
CREATE INDEX idx_reservation_items_event_seat ON reservation_items (event_seat_id);
CREATE INDEX idx_idempotency_records_expiry ON idempotency_records (expires_at);
