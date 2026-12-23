INSERT INTO venues (id, name, timezone, address) VALUES
    ('10000000-0000-0000-0000-000000000001', 'Harbor Arts Center', 'America/New_York', '18 Harbor Street'),
    ('10000000-0000-0000-0000-000000000002', 'Northside Arena', 'America/Chicago', '440 North Avenue');

INSERT INTO seats (id, venue_id, section, row_label, seat_number, map_x, map_y)
SELECT
    ('20000000-0000-0000-0000-' || LPAD((ROW_NUMBER() OVER (ORDER BY v.id, s.section, s.row_number, s.seat_number))::text, 12, '0'))::uuid,
    v.id,
    s.section,
    'Row ' || s.row_number,
    s.seat_number,
    s.seat_number,
    s.row_number
FROM venues v
CROSS JOIN (
    VALUES
        ('Orchestra', 1, 1), ('Orchestra', 1, 2), ('Orchestra', 1, 3), ('Orchestra', 1, 4),
        ('Orchestra', 2, 1), ('Orchestra', 2, 2), ('Orchestra', 2, 3), ('Orchestra', 2, 4),
        ('Orchestra', 3, 1), ('Orchestra', 3, 2), ('Orchestra', 3, 3), ('Orchestra', 3, 4),
        ('Balcony', 1, 1), ('Balcony', 1, 2), ('Balcony', 1, 3), ('Balcony', 1, 4),
        ('Balcony', 2, 1), ('Balcony', 2, 2), ('Balcony', 2, 3), ('Balcony', 2, 4)
) AS s(section, row_number, seat_number);

INSERT INTO events (id, venue_id, name, slug, description, starts_at, ends_at, status) VALUES
    ('30000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001',
     'Spring Jazz Evening', 'spring-jazz-evening', 'A three-piece ensemble in an intimate concert setting.',
     '2027-04-16T19:30:00-04:00', '2027-04-16T22:00:00-04:00', 'SCHEDULED'),
    ('30000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001',
     'Indie Film Showcase', 'indie-film-showcase', 'Independent short films followed by a director Q&A.',
     '2027-05-08T18:00:00-04:00', '2027-05-08T21:30:00-04:00', 'SCHEDULED'),
    ('30000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000002',
     'City Basketball Classic', 'city-basketball-classic', 'A weekend double-header featuring local university teams.',
     '2027-06-12T14:00:00-05:00', '2027-06-12T19:00:00-05:00', 'SCHEDULED');

INSERT INTO event_seats (id, event_id, seat_id, price_minor)
SELECT
    ('40000000-0000-0000-0000-' || LPAD((ROW_NUMBER() OVER (ORDER BY e.id, s.id))::text, 12, '0'))::uuid,
    e.id,
    s.id,
    CASE WHEN s.section = 'Orchestra' THEN 8500 ELSE 4500 END
FROM events e
JOIN seats s ON s.venue_id = e.venue_id;
