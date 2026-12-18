
-- Clean existing devices
TRUNCATE TABLE devices;

-- Seed mock devices
INSERT INTO devices (
    id,
    name,
    description,
    address,
    max_consumption,
    user_id
)
VALUES
    (
        '20000000-0000-4000-8000-000000000001',
        'Smart Electricity Meter',
        'Smart meter for monitoring household electricity consumption',
        'Cluj-Napoca, Str. Exemplu 10',
        5.500,
        '10000000-0000-4000-8000-000000000003'
    ),
    (
        '20000000-0000-4000-8000-000000000002',
        'Air Conditioner',
        'Smart air conditioning unit with energy monitoring',
        'Cluj-Napoca, Str. Exemplu 12',
        2.500,
        '10000000-0000-4000-8000-000000000004'
    ),
    (
        '20000000-0000-4000-8000-000000000003',
        'Electric Boiler',
        'Electric water heating system',
        'Cluj-Napoca, Str. Exemplu 14',
        3.000,
        '10000000-0000-4000-8000-000000000005'
    ),
    (
        '20000000-0000-4000-8000-000000000004',
        'Heat Pump',
        'Residential heat pump for heating and cooling',
        'Cluj-Napoca, Str. Exemplu 16',
        6.000,
        '10000000-0000-4000-8000-000000000006'
    ),
    (
        '20000000-0000-4000-8000-000000000005',
        'Smart Refrigerator',
        'Refrigerator with electricity consumption tracking',
        'Cluj-Napoca, Str. Exemplu 18',
        1.200,
        '10000000-0000-4000-8000-000000000007'
    ),
    (
        '20000000-0000-4000-8000-000000000006',
        'EV Charging Station',
        'Home electric vehicle charging station',
        'Cluj-Napoca, Str. Exemplu 20',
        11.000,
        '10000000-0000-4000-8000-000000000008'
    ),

-- Unassigned devices
    (
        '20000000-0000-4000-8000-000000000007',
        'Smart Washing Machine',
        'Washing machine with smart energy monitoring',
        'Cluj-Napoca, Str. Exemplu 22',
        2.200,
        NULL
    ),
    (
        '20000000-0000-4000-8000-000000000008',
        'Solar Inverter',
        'Solar energy conversion and monitoring device',
        'Cluj-Napoca, Str. Exemplu 24',
        8.000,
        NULL
    );
