-- ServiceWatch initial schema (PostgreSQL)

create table app_users (
    id            bigserial primary key,
    username      varchar(64)  not null unique,
    password_hash varchar(100) not null,
    role          varchar(16)  not null,
    enabled       boolean      not null default true,
    created_at    timestamp with time zone not null default now()
);

create table monitored_services (
    id            bigserial primary key,
    name          varchar(120)  not null,
    description   varchar(1000),
    health_url    varchar(1000) not null,
    timeout_millis integer      not null default 3000,
    active        boolean       not null default true,
    created_at    timestamp with time zone not null default now(),
    updated_at    timestamp with time zone not null default now()
);

create unique index ux_monitored_services_name_lower on monitored_services (lower(name));

create table health_checks (
    id              bigserial primary key,
    service_id      bigint       not null references monitored_services (id) on delete cascade,
    checked_at      timestamp with time zone not null,
    status          varchar(8)   not null,
    http_status     integer,
    response_time_ms bigint      not null default 0,
    failure_type    varchar(32)  not null,
    message         varchar(1000),
    raw_response    varchar(4000)
);

create index idx_health_checks_service_checked on health_checks (service_id, checked_at);
create index idx_health_checks_checked_at on health_checks (checked_at);

create table incidents (
    id               bigserial primary key,
    service_id       bigint      not null references monitored_services (id) on delete cascade,
    started_at       timestamp with time zone not null,
    ended_at         timestamp with time zone,
    duration_seconds bigint,
    failure_type     varchar(32) not null,
    last_error       varchar(1000),
    resolved         boolean     not null default false
);

create index idx_incidents_service_started on incidents (service_id, started_at);
create index idx_incidents_service_ended on incidents (service_id, ended_at);
