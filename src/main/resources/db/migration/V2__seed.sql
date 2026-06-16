-- Seed users and a self-monitoring service.
-- Passwords: admin123 (ADMIN), viewer123 (USER). Change them after the first login in production.

insert into app_users (username, password_hash, role, enabled) values
    ('admin',  '$2b$10$CqhNI/jNtgq1A5KtsrHtseIsHKMULlU9tks/LYr5rQUNnAcDI1tIm', 'ADMIN', true),
    ('viewer', '$2b$10$DoJb0.d7d.qzACX2Mi0Mieu3N3xVfpm3s41DeJWk56bfecapx5crK', 'USER',  true);

insert into monitored_services (name, description, health_url, timeout_millis, active) values
    ('ServiceWatch (self)', 'Самомониторинг приложения через Spring Boot Actuator',
     'http://localhost:8080/actuator/health', 3000, true);
