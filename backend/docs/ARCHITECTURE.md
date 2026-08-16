# PayFlow architecture

## Главные решения

PayFlow построен как модульный монолит. Для портфолио это даёт хороший баланс: доменные границы заметны, приложение легко запускать, а перевод между двумя счетами выполняется в одной транзакции PostgreSQL без распределённого commit.

```mermaid
sequenceDiagram
    participant C as Client
    participant A as REST API
    participant S as TransferService
    participant P as PostgreSQL
    participant R as OutboxRelay
    participant K as Kafka

    C->>A: POST /transfers + Idempotency-Key
    A->>S: validated command
    S->>P: find existing key
    alt request was already processed
        P-->>S: original transfer
        S-->>C: same result
    else new request
        S->>P: lock accounts in UUID order
        S->>P: update balances + ledger + transfer + outbox
        P-->>S: commit
        S-->>C: transfer result
        R->>P: claim pending event
        R->>K: publish transfer event
        R->>P: mark published
    end
```

## Денежная консистентность

1. `TransferService#create` работает внутри одной транзакции.
2. Исходный и целевой счета блокируются pessimistic write lock в детерминированном порядке по UUID. Это предотвращает lost update и уменьшает вероятность взаимной блокировки встречных переводов.
3. Валюта запроса должна совпадать с валютой обоих счетов.
4. Перед списанием проверяются статус счёта и доступный остаток.
5. Обновление двух балансов, две ledger-записи, transfer и outbox-event коммитятся атомарно.
6. Ограничение БД `balance >= 0` остаётся последней линией защиты.

## Идемпотентность

Ключ уникален в пределах исходного счёта. Вместе с ним хранится SHA-256 hash существенных полей запроса. Повтор с тем же ключом и payload возвращает созданный ранее перевод; тот же ключ с другим payload получает `409 Conflict`.

## Risk review

Операция попадает в `PENDING_REVIEW`, когда достигает настроенного порога суммы или превышает velocity limit. До подтверждения деньги не перемещаются. Approve повторно блокирует счета, ещё раз проверяет баланс и затем создаёт ledger/outbox записи. Решение администратора попадает в audit trail.

## Transactional Outbox

Kafka не участвует в транзакции перевода. Событие сначала сохраняется в `outbox_events` рядом с бизнес-данными. Планировщик публикует pending-события и после успешного send отмечает их как `PUBLISHED`. Это устраняет окно, при котором деньги уже переведены, а событие потеряно из-за сбоя процесса.

В production-версии стоит добавить claim/lease для нескольких relay-инстансов, exponential backoff, dead-letter state и уникальный event ID на стороне consumer.

## Пакеты

| Package | Ответственность |
|---|---|
| `auth`, `security`, `user` | пользователи, JWT, роли |
| `account` | счета и тестовое пополнение |
| `transfer` | orchestration, risk review, история |
| `ledger` | неизменяемые проводки |
| `outbox` | надёжная публикация доменных событий |
| `audit` | действия, важные для расследований |
| `common`, `config` | ошибки, request ID, OpenAPI, bootstrap |

## Возможная эволюция

При росте системы notification consumer можно вынести первым: он уже общается через Kafka. Antifraud можно превратить в отдельный decision service с versioned rules. Денежный core лучше отделять позже, сохраняя строгую транзакционную границу вокруг account/ledger.
