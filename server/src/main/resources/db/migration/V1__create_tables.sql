create table endpoints (
    id                   bigint generated always as identity primary key,
    name                 text        not null,
    url                  text        not null,
    event_types          text[]      not null,
    secret               text        not null,
    enabled              boolean     not null default true,
    consecutive_failures int         not null default 0,
    paused_until         timestamptz,
    created_at           timestamptz not null default now()
);

create table events (
    id              bigint generated always as identity primary key,
    type            text        not null,
    payload         text        not null,
    idempotency_key text unique,
    created_at      timestamptz not null default now()
);

create index events_by_age on events (created_at);

-- One row for each endpoint an event goes to.
create table deliveries (
    id              bigint generated always as identity primary key,
    event_id        bigint      not null references events (id) on delete cascade,
    endpoint_id     bigint      not null references endpoints (id) on delete cascade,
    status          text        not null default 'WAITING'
        check (status in ('WAITING', 'QUEUED', 'SENDING', 'DELIVERED', 'FAILED')),
    attempts        int         not null default 0,
    -- Goes up each time the delivery is put on Kafka, so results from an older try can be recognized and ignored.
    dispatch_number int         not null default 0,
    next_attempt_at timestamptz not null default now(),
    -- While QUEUED or SENDING: when to assume the worker has died and put the delivery back.
    lease_until     timestamptz,
    created_at      timestamptz not null default now(),
    completed_at    timestamptz,
    unique (event_id, endpoint_id)
);

create index deliveries_due on deliveries (endpoint_id, next_attempt_at, id) where status = 'WAITING';
create index deliveries_in_progress on deliveries (endpoint_id, lease_until) where status in ('QUEUED', 'SENDING');
create index deliveries_failed on deliveries (endpoint_id, id) where status = 'FAILED';
create index deliveries_recently_delivered on deliveries (completed_at) where status = 'DELIVERED';

create table attempts (
    id            bigint generated always as identity primary key,
    delivery_id   bigint      not null references deliveries (id) on delete cascade,
    status_code   int,
    error         text,
    response_body text,
    duration_ms   int         not null,
    attempted_at  timestamptz not null default now()
);

create index attempts_by_delivery on attempts (delivery_id, id);
