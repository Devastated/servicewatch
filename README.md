# ServiceWatch

**ServiceWatch** — приложение на Java/Spring Boot для периодического мониторинга доступности сервисов, совместимого с форматом Spring Boot Actuator Health (`{"status":"UP"}` / `{"status":"DOWN"}`). Система хранит историю проверок, автоматически формирует периоды недоступности и рассчитывает процент доступности за произвольный интервал.

Проект выполнен в рамках учебной практики по профессиональному модулю **ПМ.11 «Разработка, администрирование и защита баз данных»** (08.12.2026 – 14.12.2026).

## Возможности

- **Авторизация и роли.** Пользователи хранятся в базе данных, пароли — в виде BCrypt-хэшей. Аутентификация выполняется по JWT. Роли: `ADMIN` (управление сервисами) и `USER` (просмотр статистики).
- **API конфигурирования.** Администратор добавляет, изменяет, отключает и удаляет сервисы, указывая URL health-эндпоинта и таймаут проверки.
- **Периодический сбор метрик.** Spring Scheduler запускает проверки по cron-выражению (по умолчанию — каждую минуту). Проверки выполняются параллельно в пуле потоков.
- **Формат Spring Boot Actuator Health.** Поддерживается стандартный ответ `{"status":"UP"}`, а также `DOWN`, `OUT_OF_SERVICE`, `UNKNOWN`. Разбирается корневое поле `status`.
- **Классификация проблем доступности.** Отдельно фиксируются таймаут, отказ в соединении, DNS-ошибка, сетевая ошибка, HTTP 4xx/5xx, некорректный JSON, неизвестный статус и другие причины. Все они попадают в историю и общую статистику.
- **Периоды недоступности.** Первая неуспешная проверка открывает инцидент, первая успешная — закрывает его. Периоды хранятся в БД и доступны через API.
- **Процент доступности.** Рассчитывается за заданный интервал с учётом пересечения инцидентов, незакрытых инцидентов и времени существования сервиса в системе.
- **JSON API и Swagger UI.** Все ответы — JSON; интерактивная документация доступна по `/swagger-ui.html`.
- **Веб-интерфейс.** Встроенная SPA-панель для входа, просмотра статусов, управления сервисами, периодов простоя и журнала проверок.
- **Собственный health-эндпоинт.** `/actuator/health` приложения также отдаёт статус в формате Actuator и может мониториться самим ServiceWatch.

## Стек

| Компонент | Технология |
|---|---|
| Язык | Java 21 |
| Фреймворк | Spring Boot 3.4 |
| Безопасность | Spring Security, JWT (jjwt), BCrypt |
| Доступ к данным | Spring Data JPA, Hibernate |
| СУБД | PostgreSQL 16 |
| Миграции | Flyway |
| Планировщик | Spring `@Scheduled` (cron) |
| Документация | springdoc-openapi / Swagger UI |
| Тесты | JUnit 5, Mockito, MockMvc, H2 |
| Развёртывание | Docker, Docker Compose, GitHub Actions |

## Быстрый запуск через Docker Compose

Требования: Docker Desktop / Docker Engine с плагином Compose.

```bash
cd servicewatch
cp .env.example .env       # при необходимости измените пароли и JWT_SECRET
docker compose up --build -d
```

Приложение будет доступно по адресу **http://localhost:8080**.

Проверка:

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

Остановка:

```bash
docker compose down          # без удаления данных
docker compose down -v       # вместе с томом PostgreSQL
```

Учётные записи создаются миграцией Flyway:

| Логин | Пароль | Роль |
|---|---|---|
| `admin` | `admin123` | ADMIN |
| `viewer` | `viewer123` | USER |

> **Важно:** смените пароли и `JWT_SECRET` перед публикацией в production.

## Локальный запуск без Docker

Требования: JDK 21, Maven 3.9+, PostgreSQL 14+.

1. Создайте базу данных и пользователя:

```sql
CREATE DATABASE servicewatch;
CREATE USER servicewatch WITH PASSWORD 'servicewatch';
GRANT ALL PRIVILEGES ON DATABASE servicewatch TO servicewatch;
```

2. Задайте переменные окружения (или измените значения по умолчанию в `src/main/resources/application.yml`):

```bash
export DB_URL=jdbc:postgresql://localhost:5432/servicewatch
export DB_USER=servicewatch
export DB_PASSWORD=servicewatch
export JWT_SECRET="$(openssl rand -base64 64)"
```

Windows PowerShell:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/servicewatch"
$env:DB_USER="servicewatch"
$env:DB_PASSWORD="servicewatch"
$env:JWT_SECRET="<base64-секрет>"
```

3. Запустите приложение:

```bash
mvn spring-boot:run
```

Схема БД создаётся автоматически миграциями Flyway при старте.

## Переменные окружения

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `SERVER_PORT` | `8080` | Порт приложения |
| `DB_URL` | `jdbc:postgresql://localhost:5432/servicewatch` | JDBC URL PostgreSQL |
| `DB_USER` | `servicewatch` | Пользователь БД |
| `DB_PASSWORD` | `servicewatch` | Пароль БД |
| `JWT_SECRET` | демонстрационный секрет | Base64-ключ подписи JWT (≥ 32 байт) |
| `JWT_EXPIRATION_SECONDS` | `3600` | Время жизни токена |
| `MONITORING_CRON` | `0 */1 * * * *` | Cron-выражение сбора метрик (6 полей) |
| `MONITORING_ENABLED` | `true` | Включает/выключает планировщик |
| `MONITORING_PARALLELISM` | `4` | Число параллельных проверок |
| `MONITORING_CONNECT_TIMEOUT_MS` | `3000` | Таймаут установки соединения |
| `MONITORING_MAX_RESPONSE_BYTES` | `65536` | Ограничение размера ответа health-эндпоинта |
| `MONITORING_RETENTION_DAYS` | `30` | Срок хранения истории проверок |

Примеры cron:

- `0 */1 * * * *` — каждую минуту;
- `0 */5 * * * *` — каждые 5 минут;
- `0 0 * * * *` — каждый час;
- `0 0 3 * * *` — ежедневно в 03:00.

Cron в Spring содержит **6 полей**: секунда, минута, час, день месяца, месяц, день недели.

## API

Базовый префикс: `/api/v1`. Все защищённые запросы требуют заголовок:

```
Authorization: Bearer <accessToken>
```

### Авторизация

```http
POST /api/v1/auth/login
Content-Type: application/json

{
  "username": "admin",
  "password": "admin123"
}
```

Ответ:

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "username": "admin",
  "role": "ADMIN"
}
```

Текущий пользователь:

```http
GET /api/v1/auth/me
Authorization: Bearer <token>
```

### Управление сервисами (ADMIN)

```http
POST /api/v1/admin/services
Authorization: Bearer <admin-token>
Content-Type: application/json

{
  "name": "Payment API",
  "description": "Платёжный сервис",
  "healthUrl": "https://payments.example.com/actuator/health",
  "timeoutMillis": 3000,
  "active": true
}
```

| Метод | Путь | Назначение |
|---|---|---|
| `GET` | `/api/v1/admin/services` | Список сервисов |
| `GET` | `/api/v1/admin/services/{id}` | Один сервис |
| `POST` | `/api/v1/admin/services` | Добавить сервис |
| `PUT` | `/api/v1/admin/services/{id}` | Изменить сервис |
| `PATCH` | `/api/v1/admin/services/{id}/active?active=false` | Включить/выключить проверки |
| `POST` | `/api/v1/admin/services/{id}/check` | Выполнить проверку вручную |
| `DELETE` | `/api/v1/admin/services/{id}` | Удалить сервис и его историю |

### Мониторинг и статистика

| Метод | Путь | Назначение |
|---|---|---|
| `GET` | `/api/v1/services` | Сервисы с текущим статусом |
| `GET` | `/api/v1/services/{id}` | Один сервис |
| `GET` | `/api/v1/services/{id}/availability?from=...&to=...` | Процент доступности |
| `GET` | `/api/v1/services/{id}/downtimes?from=...&to=...` | Периоды недоступности |
| `GET` | `/api/v1/services/{id}/checks?from=...&to=...&limit=100` | История проверок |
| `GET` | `/api/v1/availability?from=...&to=...` | Сводка по всем сервисам |

Параметры `from` и `to` — ISO-8601 Instant, например `2026-12-08T00:00:00Z`. Если параметры не переданы, используется последние 24 часа. Максимальный период — 366 дней.

Пример расчёта доступности:

```http
GET /api/v1/services/1/availability?from=2026-12-08T00:00:00Z&to=2026-12-14T00:00:00Z
Authorization: Bearer <token>
```

```json
{
  "serviceId": 1,
  "serviceName": "Payment API",
  "from": "2026-12-08T00:00:00Z",
  "to": "2026-12-14T00:00:00Z",
  "monitoredFrom": "2026-12-08T00:00:00Z",
  "monitoredTo": "2026-12-14T00:00:00Z",
  "totalSeconds": 518400,
  "downtimeSeconds": 120,
  "availabilityPercent": 99.98,
  "downtimePeriodsCount": 1,
  "currentStatus": "UP",
  "lastCheckedAt": "2026-12-14T11:59:00Z"
}
```

Пример периодов недоступности:

```json
[
  {
    "serviceId": 1,
    "startedAt": "2026-12-11T10:15:00Z",
    "endedAt": "2026-12-11T10:17:00Z",
    "durationSeconds": 120,
    "ongoing": false,
    "failureType": "TIMEOUT",
    "lastError": "Превышен таймаут 3000 мс"
  }
]
```

### Классификация причин недоступности

| `failureType` | Причина |
|---|---|
| `STATUS_DOWN` | Сервис вернул `{"status":"DOWN"}` |
| `STATUS_OUT_OF_SERVICE` | Сервис вернул `OUT_OF_SERVICE` |
| `STATUS_UNKNOWN` | Сервис вернул `UNKNOWN` |
| `INVALID_STATUS` | Неизвестное значение поля `status` |
| `INVALID_RESPONSE` | Пустой или некорректный JSON, нет поля `status` |
| `HTTP_ERROR` | Health-эндпоинт вернул 4xx/5xx |
| `TIMEOUT` | Превышен таймаут проверки |
| `CONNECTION_REFUSED` | Соединение отклонено |
| `CONNECTION_ERROR` | Иная ошибка установки соединения |
| `DNS_ERROR` | Не удалось разрешить имя хоста |
| `NETWORK_ERROR` | Сетевая ошибка |
| `INVALID_URL` | Некорректный URL в конфигурации |
| `INTERRUPTED` | Проверка прервана |
| `INTERNAL_ERROR` | Внутренняя ошибка проверки |

Все типы ошибок сохраняются в `health_checks`, а также отражаются в открытом инциденте (`incidents.last_error`), поэтому видны в статистике.

## Swagger UI и OpenAPI

- Swagger UI: **http://localhost:8080/swagger-ui.html**
- OpenAPI JSON: **http://localhost:8080/v3/api-docs**
- Health приложения: **http://localhost:8080/actuator/health**

Для авторизации в Swagger UI нажмите **Authorize** и вставьте JWT-токен, полученный через `/api/v1/auth/login`.

## Тесты

```bash
mvn test
```

Покрыты:

- разбор ответов Actuator Health (`UP`, `DOWN`, `OUT_OF_SERVICE`, `UNKNOWN`, некорректный JSON);
- классификация таймаута, HTTP-ошибки, отказа в соединении, некорректного URL;
- расчёт доступности, объединение пересекающихся интервалов, обрезка периода;
- открытие и закрытие инцидентов;
- интеграционные тесты авторизации, ролей, CRUD сервисов и API статистики.

В тестах используется H2 в режиме совместимости с PostgreSQL, production-схема создаётся Flyway.

## Структура проекта

```
servicewatch/
├── src/main/java/ru/ngueu/servicewatch/
│   ├── config/          конфигурация Spring, JWT, планировщика, OpenAPI
│   ├── domain/          сущности JPA и перечисления
│   ├── dto/             входящие и исходящие JSON-модели
│   ├── monitoring/      health-проба, классификация ошибок, планировщик
│   ├── repository/      Spring Data JPA репозитории
│   ├── security/        JWT-фильтр, UserDetailsService, обработчики ошибок
│   ├── service/         бизнес-логика, расчёт доступности
│   └── web/             REST-контроллеры и обработчик исключений
├── src/main/resources/
│   ├── db/migration/    Flyway-миграции (схема и тестовые пользователи)
│   ├── static/          встроенная SPA-панель
│   └── application.yml  конфигурация
├── src/test/            модульные и интеграционные тесты
├── Dockerfile
├── docker-compose.yml
├── .env.example
└── pom.xml
```

## Схема данных

- `app_users` — пользователи, BCrypt-хэши паролей, роли, признак активности.
- `monitored_services` — конфигурация сервисов: имя, описание, URL, таймаут, активность.
- `health_checks` — результаты каждой проверки: время, статус, HTTP-код, время ответа, тип ошибки, сообщение.
- `incidents` — периоды недоступности: начало, окончание, длительность, причина, последняя ошибка.

Индексы: `(service_id, checked_at)` для истории, `(service_id, started_at)` и `(service_id, ended_at)` для расчёта инцидентов.

## Развёртывание и эксплуатация

- Приложение stateless (JWT), может быть запущено в нескольких экземплярах за балансировщиком. Планировщик в этом случае следует вынести в отдельный экземпляр или включить блокировку (ShedLock) — в текущей версии предполагается один экземпляр планировщика.
- История проверок очищается ежедневно в 03:00 по `MONITORING_RETENTION_DAYS`.
- Для production обязательно задайте собственный `JWT_SECRET`, сложные пароли БД и включите HTTPS на уровне reverse-proxy (Nginx/Traefik).
- Health-эндпоинт приложения `/actuator/health` открыт без авторизации, чтобы его можно было мониторить. Остальные actuator-эндпоинты требуют аутентификации.
- Логи приложения: `docker compose logs -f app`.

## Публикация в GitHub

```bash
git init
git add .
git commit -m "ServiceWatch: мониторинг доступности сервисов"
git branch -M main
git remote add origin https://github.com/<username>/servicewatch.git
git push -u origin main
```

В репозитории уже настроен workflow `.github/workflows/ci.yml`: при push и pull request выполняются `mvn verify` и сборка Docker-образа.

## Ограничения и направления развития

- Уведомления (email, Telegram, webhook) при открытии инцидента.
- ShedLock для безопасного запуска планировщика в нескольких экземплярах.
- Экспорт метрик в Prometheus через Micrometer.
- Поддержка дополнительных форматов health-ответов и аутентификации на стороне проверяемого сервиса.
- Разграничение доступа к отдельным сервисам для разных пользователей.
