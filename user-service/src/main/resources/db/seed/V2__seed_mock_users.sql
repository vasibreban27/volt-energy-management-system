
-- Clean existing users
TRUNCATE TABLE users;

-- Seed mock users
INSERT INTO users (
    id,
    username,
    first_name,
    last_name,
    email,
    role
)
VALUES
-- Administrators
(
    '10000000-0000-4000-8000-000000000001',
    'admin1',
    'Alexandru',
    'Popescu',
    'alexandru.popescu@example.com',
    'ADMIN'
),
(
    '10000000-0000-4000-8000-000000000002',
    'admin2',
    'Maria',
    'Ionescu',
    'maria.ionescu@example.com',
    'ADMIN'
),

-- Clients
(
    '10000000-0000-4000-8000-000000000003',
    'client1',
    'Andrei',
    'Pop',
    'andrei.pop@example.com',
    'CLIENT'
),
(
    '10000000-0000-4000-8000-000000000004',
    'client2',
    'Ioana',
    'Muresan',
    'ioana.muresan@example.com',
    'CLIENT'
),
(
    '10000000-0000-4000-8000-000000000005',
    'client3',
    'Mihai',
    'Rusu',
    'mihai.rusu@example.com',
    'CLIENT'
),
(
    '10000000-0000-4000-8000-000000000006',
    'client4',
    'Elena',
    'Dumitrescu',
    'elena.dumitrescu@example.com',
    'CLIENT'
),
(
    '10000000-0000-4000-8000-000000000007',
    'client5',
    'Radu',
    'Marinescu',
    'radu.marinescu@example.com',
    'CLIENT'
),
(
    '10000000-0000-4000-8000-000000000008',
    'client6',
    'Ana',
    'Stan',
    'ana.stan@example.com',
    'CLIENT'
);
