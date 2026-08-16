# PayFlow

Portfolio-проект платёжного сервиса: банковский backend на Java 21 / Spring Boot и отдельный пользовательский интерфейс на React.

![PayFlow preview](frontend/public/og.png)

> Учебный проект, не связанный с Halyk Bank и не предназначенный для обработки реальных денег.

## Структура

- [`backend/`](backend/) — REST API, PostgreSQL, JWT, переводы, ledger, antifraud, audit, outbox, Kafka, Swagger и тесты.
- [`frontend/`](frontend/) — понятный UI со счетами, пополнением, переводами, историей, админской проверкой и демо-режимом.

## Быстрый запуск

### 1. Backend

Нужен Docker Desktop:

```powershell
cd backend
Copy-Item .env.example .env
docker compose up --build
```

Swagger: <http://localhost:8080/swagger-ui/index.html>

### 2. Frontend

В отдельном окне PowerShell нужны Node.js 22.13+ и pnpm:

```powershell
cd frontend
pnpm install
pnpm dev
```

UI: <http://localhost:3000>

Если backend не запущен, нажмите **«Открыть демо без регистрации»**.

## Что демонстрирует проект

- атомарные денежные переводы и двойную запись в ledger;
- защиту от повторного списания через `Idempotency-Key`;
- JWT-аутентификацию и роли `CLIENT` / `ADMIN`;
- ручную проверку рискованных операций;
- Transactional Outbox, Kafka и audit trail;
- разделение backend API и пользовательского frontend;
- интеграционные тесты, CI, метрики Prometheus и Grafana.

Подробности находятся в [`backend/README.md`](backend/README.md) и [`frontend/README.md`](frontend/README.md).
