INSERT INTO events (id, name, starts_at, location, capacity, reserved_count)
VALUES
    (
        '00000000-0000-0000-0000-000000000001',
        'Workshop de Arquitetura de Software',
        TIMESTAMPTZ '2026-08-15 09:00:00 America/Sao_Paulo',
        'Online',
        3,
        0
    ),
    (
        '00000000-0000-0000-0000-000000000002',
        'Meetup de Java & Spring',
        TIMESTAMPTZ '2026-08-22 09:00:00 America/Sao_Paulo',
        'São Paulo/SP',
        50,
        0
    ),
    (
        '00000000-0000-0000-0000-000000000003',
        'Imersão em Sistemas Distribuídos',
        TIMESTAMPTZ '2026-09-05 09:00:00 America/Sao_Paulo',
        'Florianópolis/SC',
        1,
        0
    );
