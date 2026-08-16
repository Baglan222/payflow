# PayFlow UI

Отдельный понятный интерфейс для backend-проекта PayFlow. Swagger продолжает работать отдельно как техническая документация API.

## Что есть в UI

- регистрация и вход по JWT;
- счета в KZT, USD и EUR;
- тестовое пополнение;
- идемпотентные переводы;
- история операций;
- approve/reject для администратора;
- демо-режим без backend для быстрой презентации.

## Запуск

Нужны Node.js 22.13+ и pnpm.

```powershell
pnpm install
pnpm dev
```

Откройте <http://localhost:3000>. Backend по умолчанию ожидается на <http://localhost:8080>, а Swagger — на <http://localhost:8080/swagger-ui/index.html>.

Если API работает на другом адресе, создайте `.env.local`:

```env
NEXT_PUBLIC_PAYFLOW_API_URL=http://localhost:8080
```

## Проверка

```powershell
pnpm build
pnpm test
```

JWT хранится только в `sessionStorage` и удаляется при закрытии вкладки.
