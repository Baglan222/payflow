# PayFlow

Учебный backend платёжного сервиса на Java 21 и Spring Boot. Проект показывает не только CRUD, а задачи, которые встречаются в банковской разработке: атомарное списание и зачисление, защита от повторного платежа, аудит, ручная проверка рискованных операций и надёжная публикация событий.

> Это портфолио-проект, не связанный с Halyk Bank и не предназначенный для обработки реальных денег.

## Что реализовано

- регистрация и вход по JWT, роли `CLIENT` и `ADMIN`;
- счета в `KZT`, `USD` и `EUR`, баланс с точностью `NUMERIC(19,2)`;
- денежный перевод в одной транзакции с детерминированной блокировкой счетов;
- обязательный `Idempotency-Key`: повтор запроса не списывает деньги второй раз;
- двойная запись в неизменяемый ledger (`DEBIT` и `CREDIT`);
- простые antifraud-правила: лимит суммы и частота операций;
- очередь ручной проверки с approve/reject для администратора;
- Transactional Outbox и опциональная публикация событий в Kafka;
- audit trail, request ID, Problem Details, валидация входных данных;
- Flyway-миграции, PostgreSQL, Docker Compose;
- Actuator, Prometheus и готовый Grafana dashboard;
- Swagger UI, Postman collection, интеграционные тесты и CI.

## Архитектура

```mermaid
flowchart LR
    Client["Client / Postman"] --> API["Spring Boot REST API"]
    API --> Security["JWT + RBAC"]
    API --> Transfer["Transfer service"]
    Transfer --> Fraud["Risk rules"]
    Transfer --> DB[("PostgreSQL")]
    DB --> Ledger["Ledger entries"]
    DB --> Outbox["Outbox events"]
    Outbox --> Kafka["Kafka"]
    API --> Metrics["Actuator / Prometheus"]
    Metrics --> Grafana["Grafana"]
```

Это модульный монолит: границы доменов видны в пакетах `auth`, `account`, `transfer`, `ledger`, `outbox` и `audit`, но критическая денежная операция остаётся в одной ACID-транзакции. Подробнее: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Быстрый запуск

Нужен только Docker Desktop с Docker Compose.

```bash
cp .env.example .env
docker compose up --build
```

После запуска:

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/api-docs>
- health check: <http://localhost:8080/actuator/health>
- Kafka: `localhost:29092`

Наблюдаемость запускается отдельным профилем:

```bash
docker compose --profile observability up --build
```

- Prometheus: <http://localhost:9090>
- Grafana: <http://localhost:3000> (`admin` / значение `GRAFANA_ADMIN_PASSWORD`)

## Локальный запуск без Docker для приложения

Поднимите PostgreSQL и Kafka из Compose, затем запустите приложение:

```bash
docker compose up -d postgres kafka
./mvnw spring-boot:run
```

Kafka по умолчанию выключена при запуске вне Compose. Чтобы включить relay, задайте `PAYFLOW_KAFKA_ENABLED=true`.

## Демонстрационный сценарий

Импортируйте [postman/PayFlow.postman_collection.json](postman/PayFlow.postman_collection.json) и выполняйте запросы по порядку:

1. зарегистрируйте Alice и создайте ей счёт;
2. пополните счёт sandbox-деньгами;
3. зарегистрируйте Bob и создайте его счёт;
4. выполните перевод с уникальным `Idempotency-Key`;
5. повторите тот же запрос — вернётся исходный перевод без нового списания;
6. отправьте `1 000 000 KZT` — перевод получит статус `PENDING_REVIEW`;
7. войдите под demo-admin и подтвердите операцию.

Demo-admin создаётся только если заданы `ADMIN_EMAIL` и `ADMIN_PASSWORD`. Sandbox top-up существует исключительно для демонстрации.

## Основные API

| Method | Endpoint | Назначение |
|---|---|---|
| `POST` | `/api/v1/auth/register` | регистрация и JWT |
| `POST` | `/api/v1/auth/login` | вход |
| `POST` | `/api/v1/accounts` | открыть счёт |
| `GET` | `/api/v1/accounts` | свои счета |
| `POST` | `/api/v1/sandbox/accounts/{id}/top-up` | тестовое пополнение |
| `POST` | `/api/v1/transfers` | идемпотентный перевод |
| `GET` | `/api/v1/transfers` | история переводов |
| `GET` | `/api/v1/admin/transfers/pending` | очередь проверки |
| `POST` | `/api/v1/admin/transfers/{id}/approve` | подтвердить перевод |
| `POST` | `/api/v1/admin/transfers/{id}/reject` | отклонить перевод |

Для защищённых запросов нужен `Authorization: Bearer <token>`. Для создания перевода также обязателен заголовок `Idempotency-Key` длиной 8–100 символов.

## Тесты

```bash
./mvnw clean verify
```

Покрыты регистрация/JWT, авторизация, успешный перевод, баланс ledger, повтор запроса, конфликт payload при одинаковом ключе и ручное подтверждение крупной операции. Тест схемы PostgreSQL через Testcontainers автоматически пропускается, если Docker недоступен. Отчёт JaCoCo появляется в `target/site/jacoco/index.html`.

Небольшой k6-сценарий находится в `load-tests/transfers.js`:

```bash
k6 run -e VUS=5 -e DURATION=20s load-tests/transfers.js
```

## Стек

Java 21, Spring Boot 3, Spring Security, Spring Data JPA, PostgreSQL, Flyway, Kafka, Testcontainers, H2, Micrometer, Prometheus, Grafana, OpenAPI, Docker Compose, GitHub Actions.

## Что обсудить на собеседовании

- почему сумма хранится как `BigDecimal` / `NUMERIC`, а не `double`;
- как уникальный ключ и hash запроса защищают от двойного списания;
- зачем счета блокируются в одинаковом порядке и как это снижает риск deadlock;
- почему ledger пишется вместе с балансами в одной транзакции;
- какую проблему решает Transactional Outbox;
- как вынести antifraud и notifications в отдельные сервисы при росте нагрузки.

## Ограничения demo-версии

- нет реальной интеграции с процессингом, KYC и платёжными системами;
- переводы только между счетами одной валюты;
- risk engine намеренно простой и конфигурируемый;
- секреты в Compose предназначены только для локальной разработки.

Проект распространяется по лицензии [MIT](LICENSE).
