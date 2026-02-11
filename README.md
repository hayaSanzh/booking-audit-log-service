# 📋 Audit Log Service

[![Java](https://img.shields.io/badge/Java-17-orange.svg)](https://openjdk.org/projects/jdk/17/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.2-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15-blue.svg)](https://www.postgresql.org/)
[![RabbitMQ](https://img.shields.io/badge/RabbitMQ-3.12-orange.svg)](https://www.rabbitmq.com/)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Централизованный микросервис для сбора, хранения и поиска аудит-событий в формате **append-only**.

## 📚 Содержание

- [Назначение](#-назначение)
- [Архитектура](#-архитектура)
- [Технологии](#-технологии)
- [Быстрый старт](#-быстрый-старт)
- [API Reference](#-api-reference)
- [Проверка работы](#-проверка-работы)
- [Тестирование](#-тестирование)
- [Конфигурация](#-конфигурация)
- [Структура проекта](#-структура-проекта)

---

## 🎯 Назначение

- **Приём событий** из RabbitMQ от других микросервисов
- **Идемпотентность** — дубликаты по `eventId` автоматически отбрасываются
- **Append-only** — события нельзя редактировать или удалять через API
- **REST API** — поиск, фильтрация, экспорт в CSV (read-only)
- **Надёжная доставка** — retry с экспоненциальным backoff + DLQ

---

## 🏗️ Архитектура

```
┌─────────────────┐     ┌─────────────────────────────────────────────────────┐
│  Booking        │     │              Audit Log Service                       │
│  Service        │     │  ┌─────────────────────────────────────────────────┐ │
│                 │     │  │           RabbitMQ Consumer                     │ │
│  ┌───────────┐  │     │  │  ┌─────────┐   ┌─────────┐   ┌──────────────┐  │ │
│  │ Publisher │──┼──┐  │  │  │ Validate│──▶│  Parse  │──▶│     Save     │  │ │
│  └───────────┘  │  │  │  │  └────┬────┘   └─────────┘   └──────────────┘  │ │
└─────────────────┘  │  │  │       │                                         │ │
                     │  │  │       ▼ (error)                                 │ │
┌─────────────────┐  │  │  │  ┌─────────┐   ┌─────────┐                      │ │
│  Notification   │  │  │  │  │  Retry  │──▶│   DLQ   │                      │ │
│  Service        │  │  │  │  └─────────┘   └─────────┘                      │ │
│                 │  │  │  └─────────────────────────────────────────────────┘ │
│  ┌───────────┐  │  │  │                                                      │
│  │ Publisher │──┼──┤  │  ┌─────────────────────────────────────────────────┐ │
│  └───────────┘  │  │  │  │              REST API (Read-Only)               │ │
└─────────────────┘  │  │  │  ┌─────────┐   ┌─────────┐   ┌──────────────┐  │ │
                     │  │  │  │  Search │   │Get by ID│   │ Export CSV   │  │ │
                     │  │  │  └─────────┘   └─────────┘   └──────────────┘  │ │
                     │  │  └─────────────────────────────────────────────────┘ │
                     │  │                                                      │
                     ▼  │  ┌─────────────────────────────────────────────────┐ │
              ┌──────────┐ │              PostgreSQL                          │ │
              │ RabbitMQ │ │  ┌──────────────────────────────────────────┐   │ │
              │          │ │  │           audit_events                   │   │ │
              │ Exchange │ │  │  - id (PK)                               │   │ │
              │   ▼      │ │  │  - event_id (UUID, UNIQUE)               │   │ │
              │  Queue   │ │  │  - action, entity_type, entity_id        │   │ │
              └──────────┘ │  │  - actor_*, payload (JSONB)              │   │ │
                     │     │  │  - created_at, occurred_at               │   │ │
                     └─────┤  └──────────────────────────────────────────┘   │ │
                           └─────────────────────────────────────────────────┘ │
                           └───────────────────────────────────────────────────┘
```

### Обработка ошибок

| Тип ошибки | Стратегия | Пример |
|------------|-----------|--------|
| **Validation Error** | → DLQ сразу | Невалидный JSON, отсутствующие поля |
| **Technical Error** | → Retry (5 попыток) | БД недоступна, сетевые ошибки |
| **Max Retries** | → DLQ | После 5 неудачных попыток |

### Retry Backoff

```
Попытка 1: мгновенно
Попытка 2: 1 сек
Попытка 3: 5 сек
Попытка 4: 30 сек
Попытка 5: 60 сек
→ DLQ
```

---

## 🛠️ Технологии

| Компонент | Технология | Версия |
|-----------|------------|--------|
| Runtime | Java | 17 |
| Framework | Spring Boot | 3.2.2 |
| Messaging | Spring AMQP + RabbitMQ | 3.12 |
| Database | PostgreSQL + Flyway | 15 |
| API Docs | OpenAPI / Swagger | 2.3.0 |
| Security | API-Key Authentication | - |
| Testing | JUnit 5 + Testcontainers | 1.20.4 |
| Container | Docker & Docker Compose | - |

---

## 🚀 Быстрый старт

### Требования

- Docker & Docker Compose
- Java 17+ (для локальной разработки)
- Maven 3.9+ (для локальной разработки)

### Один командный запуск

```bash
# Клонировать репозиторий
git clone https://github.com/your-username/audit-log-service.git
cd audit-log-service

# Запустить всё
docker-compose up -d

# Проверить статус
curl http://localhost:8082/actuator/health
```

### Локальная разработка

```bash
# 1. Запуск инфраструктуры
docker-compose up -d audit-db audit-rabbitmq

# 2. Запуск приложения
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# 3. Открыть Swagger UI
open http://localhost:8082/swagger-ui.html
```

---

## 📖 API Reference

### Endpoints

| Method | Endpoint | Описание |
|--------|----------|----------|
| `GET` | `/api/v1/audit-events` | Поиск с фильтрами и пагинацией |
| `GET` | `/api/v1/audit-events/{id}` | Получить по ID (database) |
| `GET` | `/api/v1/audit-events/by-event-id/{eventId}` | Получить по eventId (UUID) |
| `GET` | `/api/v1/audit-events/export` | Экспорт в CSV |
| `GET` | `/api/v1/health` | Health check |
| `GET` | `/actuator/health` | Actuator health |
| `GET` | `/swagger-ui.html` | Swagger UI |

### Аутентификация

Все `/api/v1/audit-events/**` защищены API-key:

```bash
# Без ключа → 401 Unauthorized
curl http://localhost:8082/api/v1/audit-events

# С ключом → 200 OK
curl -H "X-API-Key: audit-service-dev-key-2026" \
     http://localhost:8082/api/v1/audit-events
```

### Примеры запросов

```bash
# Поиск по типу сущности
curl -H "X-API-Key: audit-service-dev-key-2026" \
     "http://localhost:8082/api/v1/audit-events?entityType=Booking"

# Поиск по диапазону дат
curl -H "X-API-Key: audit-service-dev-key-2026" \
     "http://localhost:8082/api/v1/audit-events?dateFrom=2026-02-01T00:00:00Z&dateTo=2026-02-28T23:59:59Z"

# Экспорт в CSV
curl -H "X-API-Key: audit-service-dev-key-2026" \
     "http://localhost:8082/api/v1/audit-events/export?service=booking-service" \
     -o audit-events.csv
```

### Формат события

```json
{
  "eventId": "550e8400-e29b-41d4-a716-446655440000",
  "eventType": "AUDIT_EVENT",
  "occurredAt": "2026-02-07T10:30:00Z",
  "service": "booking-service",
  "action": "BOOKING_CREATED",
  "entity": {
    "type": "Booking",
    "id": "BK-001"
  },
  "actor": {
    "userId": "user-123",
    "email": "user@example.com",
    "role": "ADMIN"
  },
  "correlationId": "corr-456",
  "request": {
    "ip": "192.168.1.1",
    "userAgent": "Mozilla/5.0"
  },
  "data": {
    "before": null,
    "after": {"status": "CONFIRMED"}
  }
}
```

---

## 🔍 Проверка работы

### 1. Отправка события через RabbitMQ

```bash
# Через RabbitMQ Management API
curl -X POST "http://localhost:15673/api/exchanges/%2F/audit.events.x/publish" \
  -u guest:guest \
  -H "Content-Type: application/json" \
  -d '{
    "properties": {"content_type": "application/json"},
    "routing_key": "audit.booking.created",
    "payload": "{\"eventId\":\"'$(uuidgen)'\",\"eventType\":\"AUDIT_EVENT\",\"occurredAt\":\"'$(date -u +%Y-%m-%dT%H:%M:%SZ)'\",\"service\":\"booking-service\",\"action\":\"BOOKING_CREATED\",\"entity\":{\"type\":\"Booking\",\"id\":\"BK-TEST-001\"}}",
    "payload_encoding": "string"
  }'
```

### 2. Проверка сохранения

```bash
curl -H "X-API-Key: audit-service-dev-key-2026" \
     "http://localhost:8082/api/v1/audit-events?entityId=BK-TEST-001" | jq
```

### 3. Проверка DLQ (Dead Letter Queue)

```bash
# Отправить невалидное событие
curl -X POST "http://localhost:15673/api/exchanges/%2F/audit.events.x/publish" \
  -u guest:guest \
  -H "Content-Type: application/json" \
  -d '{
    "properties": {"content_type": "application/json"},
    "routing_key": "audit.test.invalid",
    "payload": "{\"invalid\": \"missing required fields\"}",
    "payload_encoding": "string"
  }'

# Проверить DLQ (через Management UI или API)
curl -s "http://localhost:15673/api/queues/%2F/audit.events.dlq" -u guest:guest | jq '.messages'
```

### 4. Проверка Retry механизма

```bash
# Остановить БД
docker-compose stop audit-db

# Отправить событие (будет retry)
# ... отправить событие ...

# Посмотреть логи (попытки retry)
docker-compose logs -f audit-log-service

# Запустить БД обратно
docker-compose start audit-db
# Событие обработается при следующей попытке
```

---

## 🧪 Тестирование

### Запуск всех тестов

```bash
# Unit тесты
./mvnw test

# Интеграционные тесты (с Testcontainers)
./mvnw verify

# Все тесты с отчётом
./mvnw verify -Dmaven.test.failure.ignore=false
```

### Покрытие тестов

| Категория | Тесты |
|-----------|-------|
| Unit: Parsing/Validation | `AuditEventConsumerUnitTest` |
| Integration: Consumer + DB | `AuditEventConsumerIntegrationTest` |
| Integration: REST API | `AuditEventControllerIntegrationTest` |
| Integration: Security | `ApiKeyAuthenticationFilterIntegrationTest` |
| Service Layer | `AuditEventServiceTest` |

### Тестовая инфраструктура

Интеграционные тесты используют **Testcontainers**:
- PostgreSQL 15 (alpine)
- RabbitMQ 3.12 (management-alpine)

Контейнеры автоматически запускаются и останавливаются.

---

## ⚙️ Конфигурация

### Переменные окружения

| Variable | Default | Description |
|----------|---------|-------------|
| `SERVER_PORT` | 8082 | Порт сервиса |
| `DB_URL` | `jdbc:postgresql://localhost:5434/audit_db` | JDBC URL |
| `DB_USERNAME` | audit | Пользователь БД |
| `DB_PASSWORD` | audit123 | Пароль БД |
| `RABBIT_HOST` | localhost | RabbitMQ host |
| `RABBIT_PORT` | 5672 | RabbitMQ AMQP port |
| `AUDIT_MAX_ATTEMPTS` | 5 | Макс. попыток retry |
| `AUDIT_SECURITY_ENABLED` | true | Включить API-key auth |
| `AUDIT_API_KEY` | audit-service-dev-key-2026 | API ключ |

### Профили

| Профиль | Описание |
|---------|----------|
| `dev` | Локальная разработка (порт 8082) |
| `test` | Тестирование (Testcontainers) |
| `prod` | Production (настройки из ENV) |

---

## 📁 Структура проекта

```
audit-log-service/
├── src/
│   ├── main/
│   │   ├── java/com/audit/
│   │   │   ├── config/           # RabbitMQ, OpenAPI, Security configs
│   │   │   ├── consumer/         # RabbitMQ message consumer
│   │   │   ├── controller/       # REST controllers
│   │   │   ├── dto/              # Data Transfer Objects
│   │   │   ├── entity/           # JPA entities
│   │   │   ├── exception/        # Custom exceptions & handlers
│   │   │   ├── mapper/           # Entity ↔ DTO mappers
│   │   │   ├── rabbitmq/         # Retry service, DLQ logic
│   │   │   ├── repository/       # JPA repositories
│   │   │   ├── security/         # API-key filter
│   │   │   ├── service/          # Business logic
│   │   │   ├── specification/    # JPA Specifications for filtering
│   │   │   └── util/             # Utilities (masking, etc.)
│   │   └── resources/
│   │       ├── db/migration/     # Flyway migrations
│   │       ├── application.yml   # Base config
│   │       ├── application-dev.yml
│   │       ├── application-test.yml
│   │       └── application-prod.yml
│   └── test/
│       └── java/com/audit/
│           ├── consumer/         # Consumer tests
│           ├── controller/       # Controller tests
│           ├── security/         # Security tests
│           └── service/          # Service tests
├── docker-compose.yml
├── Dockerfile
├── pom.xml
└── README.md
```

---

## 📋 Спринты разработки

- [x] **Sprint 0**: Каркас проекта, docker-compose, health endpoint
- [x] **Sprint 1**: PostgreSQL + Flyway миграции
- [x] **Sprint 2**: RabbitMQ consumer, базовый парсинг
- [x] **Sprint 3**: Идемпотентность (unique eventId)
- [x] **Sprint 4**: Retry + DLQ pattern
- [x] **Sprint 5**: REST API с фильтрами и пагинацией
- [x] **Sprint 6**: API-key аутентификация
- [x] **Sprint 7**: Тесты, README, CSV export

---

## 📝 Лицензия

MIT License - см. [LICENSE](LICENSE)

---

## 👤 Автор

**Sanzhar**

---

*Создано как демонстрационный проект для портфолио*
