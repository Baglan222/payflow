"use client";

import { FormEvent, useEffect, useMemo, useState } from "react";

const API_URL = process.env.NEXT_PUBLIC_PAYFLOW_API_URL || "http://localhost:8080";

type AuthResponse = {
  accessToken: string;
  role: "CLIENT" | "ADMIN";
  userId: string;
};

type Account = {
  id: string;
  accountNumber: string;
  currency: "KZT" | "USD" | "EUR";
  status: string;
  balance: number;
  createdAt: string;
};

type Transfer = {
  id: string;
  sourceAccountId: string;
  sourceAccountNumber: string;
  destinationAccountId: string;
  destinationAccountNumber: string;
  amount: number;
  currency: "KZT" | "USD" | "EUR";
  description?: string;
  status: "COMPLETED" | "PENDING_REVIEW" | "REJECTED";
  riskReason?: string;
  createdAt: string;
};

type Dialog = "transfer" | "topup" | "account" | null;

const demoAccounts: Account[] = [
  {
    id: "8ce17692-7af8-40d3-9483-74a06b2f4821",
    accountNumber: "PF483920174620394821",
    currency: "KZT",
    status: "ACTIVE",
    balance: 1825500,
    createdAt: new Date().toISOString(),
  },
  {
    id: "19a59d0d-49d4-486e-ad5e-7a2603b93417",
    accountNumber: "PF174280965127603417",
    currency: "USD",
    status: "ACTIVE",
    balance: 1240.6,
    createdAt: new Date().toISOString(),
  },
];

const demoTransfers: Transfer[] = [
  {
    id: "demo-1",
    sourceAccountId: demoAccounts[0].id,
    sourceAccountNumber: demoAccounts[0].accountNumber,
    destinationAccountId: "receiver-1",
    destinationAccountNumber: "PF981204710362778015",
    amount: 24500,
    currency: "KZT",
    description: "Перевод Айдане",
    status: "COMPLETED",
    createdAt: new Date(Date.now() - 35 * 60 * 1000).toISOString(),
  },
  {
    id: "demo-2",
    sourceAccountId: "sender-2",
    sourceAccountNumber: "PF111111111111111111",
    destinationAccountId: demoAccounts[0].id,
    destinationAccountNumber: demoAccounts[0].accountNumber,
    amount: 150000,
    currency: "KZT",
    description: "Пополнение счёта",
    status: "COMPLETED",
    createdAt: new Date(Date.now() - 4 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "demo-3",
    sourceAccountId: demoAccounts[0].id,
    sourceAccountNumber: demoAccounts[0].accountNumber,
    destinationAccountId: "receiver-3",
    destinationAccountNumber: "PF364028510620114822",
    amount: 38000,
    currency: "KZT",
    description: "Оплата обучения",
    status: "COMPLETED",
    createdAt: new Date(Date.now() - 26 * 60 * 60 * 1000).toISOString(),
  },
];

async function request<T>(path: string, options: RequestInit = {}, token?: string): Promise<T> {
  const response = await fetch(`${API_URL}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers || {}),
    },
  });
  if (!response.ok) {
    const problem = await response.json().catch(() => null);
    throw new Error(problem?.detail || problem?.message || `Ошибка сервера: ${response.status}`);
  }
  return response.json();
}

function money(amount: number, currency: string) {
  const symbol: Record<string, string> = { KZT: "₸", USD: "$", EUR: "€" };
  return `${new Intl.NumberFormat("ru-RU", { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(Number(amount))} ${symbol[currency] || currency}`;
}

function shortAccount(accountNumber: string) {
  return `PF•• ${accountNumber.slice(-4)}`;
}

function activityDate(value: string) {
  const date = new Date(value);
  const today = new Date();
  const prefix = date.toDateString() === today.toDateString()
    ? "Сегодня"
    : new Intl.DateTimeFormat("ru-RU", { day: "numeric", month: "long" }).format(date);
  return `${prefix}, ${new Intl.DateTimeFormat("ru-RU", { hour: "2-digit", minute: "2-digit" }).format(date)}`;
}

export default function Home() {
  const [token, setToken] = useState("");
  const [role, setRole] = useState<"CLIENT" | "ADMIN">("CLIENT");
  const [fullName, setFullName] = useState("Баглан");
  const [demo, setDemo] = useState(false);
  const [authView, setAuthView] = useState<"login" | "register">("login");
  const [authForm, setAuthForm] = useState({ email: "", password: "", fullName: "" });
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [transfers, setTransfers] = useState<Transfer[]>([]);
  const [pending, setPending] = useState<Transfer[]>([]);
  const [selectedAccountId, setSelectedAccountId] = useState("");
  const [dialog, setDialog] = useState<Dialog>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [toast, setToast] = useState("");
  const [balanceVisible, setBalanceVisible] = useState(true);
  const [transferForm, setTransferForm] = useState({ destinationAccountId: "", amount: "", description: "" });
  const [topupAmount, setTopupAmount] = useState("");
  const [newCurrency, setNewCurrency] = useState<"KZT" | "USD" | "EUR">("KZT");

  const signedIn = demo || Boolean(token);
  const selectedAccount = accounts.find((account) => account.id === selectedAccountId) || accounts[0];

  const visibleTransfers = useMemo(() => transfers.filter((transfer) =>
    !selectedAccount || transfer.sourceAccountId === selectedAccount.id || transfer.destinationAccountId === selectedAccount.id
  ), [selectedAccount, transfers]);

  useEffect(() => {
    const savedToken = sessionStorage.getItem("payflow.token");
    const savedRole = sessionStorage.getItem("payflow.role") as "CLIENT" | "ADMIN" | null;
    const savedName = sessionStorage.getItem("payflow.name");
    if (!savedToken) return;
    const restoreSession = window.setTimeout(() => {
      setToken(savedToken);
      setRole(savedRole || "CLIENT");
      setFullName(savedName || "Клиент");
      void loadDashboard(savedToken, savedRole || "CLIENT");
    }, 0);
    return () => window.clearTimeout(restoreSession);
  }, []);

  useEffect(() => {
    if (!toast) return;
    const timeout = window.setTimeout(() => setToast(""), 3200);
    return () => window.clearTimeout(timeout);
  }, [toast]);

  async function loadDashboard(activeToken: string, activeRole: "CLIENT" | "ADMIN") {
    try {
      setBusy(true);
      setError("");
      const [accountData, transferData] = await Promise.all([
        request<Account[]>("/api/v1/accounts", {}, activeToken),
        request<{ content: Transfer[] }>("/api/v1/transfers?size=20", {}, activeToken),
      ]);
      setAccounts(accountData.map((account) => ({ ...account, balance: Number(account.balance) })));
      setTransfers(transferData.content.map((transfer) => ({ ...transfer, amount: Number(transfer.amount) })));
      setSelectedAccountId((current) => current || accountData[0]?.id || "");
      if (activeRole === "ADMIN") {
        const reviewData = await request<Transfer[]>("/api/v1/admin/transfers/pending", {}, activeToken);
        setPending(reviewData);
      }
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Не удалось получить данные");
    } finally {
      setBusy(false);
    }
  }

  async function submitAuth(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      const path = authView === "login" ? "/api/v1/auth/login" : "/api/v1/auth/register";
      const payload = authView === "login"
        ? { email: authForm.email, password: authForm.password }
        : authForm;
      const auth = await request<AuthResponse>(path, { method: "POST", body: JSON.stringify(payload) });
      const name = authView === "register" ? authForm.fullName : authForm.email.split("@")[0];
      sessionStorage.setItem("payflow.token", auth.accessToken);
      sessionStorage.setItem("payflow.role", auth.role);
      sessionStorage.setItem("payflow.name", name);
      setToken(auth.accessToken);
      setRole(auth.role);
      setFullName(name);
      await loadDashboard(auth.accessToken, auth.role);
    } catch (authError) {
      setError(authError instanceof Error ? authError.message : "Не удалось войти");
    } finally {
      setBusy(false);
    }
  }

  function enterDemo() {
    setDemo(true);
    setFullName("Баглан");
    setAccounts(demoAccounts);
    setTransfers(demoTransfers);
    setSelectedAccountId(demoAccounts[0].id);
    setError("");
  }

  function signOut() {
    sessionStorage.removeItem("payflow.token");
    sessionStorage.removeItem("payflow.role");
    sessionStorage.removeItem("payflow.name");
    setToken("");
    setDemo(false);
    setAccounts([]);
    setTransfers([]);
    setPending([]);
    setDialog(null);
  }

  async function createAccount(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      if (demo) {
        const created: Account = {
          id: crypto.randomUUID(),
          accountNumber: `PF${Array.from({ length: 18 }, () => Math.floor(Math.random() * 10)).join("")}`,
          currency: newCurrency,
          status: "ACTIVE",
          balance: 0,
          createdAt: new Date().toISOString(),
        };
        setAccounts((current) => [...current, created]);
        setSelectedAccountId(created.id);
      } else {
        const created = await request<Account>("/api/v1/accounts", {
          method: "POST",
          body: JSON.stringify({ currency: newCurrency }),
        }, token);
        setAccounts((current) => [...current, { ...created, balance: Number(created.balance) }]);
        setSelectedAccountId(created.id);
      }
      setDialog(null);
      setToast(`Счёт в ${newCurrency} открыт`);
    } catch (accountError) {
      setError(accountError instanceof Error ? accountError.message : "Не удалось открыть счёт");
    } finally {
      setBusy(false);
    }
  }

  async function topUp(event: FormEvent) {
    event.preventDefault();
    if (!selectedAccount) return;
    const amount = Number(topupAmount);
    if (!amount || amount <= 0) return setError("Введите сумму пополнения");
    setBusy(true);
    setError("");
    try {
      if (demo) {
        setAccounts((current) => current.map((account) => account.id === selectedAccount.id
          ? { ...account, balance: Number(account.balance) + amount }
          : account));
      } else {
        const updated = await request<Account>(`/api/v1/sandbox/accounts/${selectedAccount.id}/top-up`, {
          method: "POST",
          body: JSON.stringify({ amount }),
        }, token);
        setAccounts((current) => current.map((account) => account.id === updated.id
          ? { ...updated, balance: Number(updated.balance) }
          : account));
      }
      setTopupAmount("");
      setDialog(null);
      setToast(`Счёт пополнен на ${money(amount, selectedAccount.currency)}`);
    } catch (topupError) {
      setError(topupError instanceof Error ? topupError.message : "Не удалось пополнить счёт");
    } finally {
      setBusy(false);
    }
  }

  async function createTransfer(event: FormEvent) {
    event.preventDefault();
    if (!selectedAccount) return;
    const amount = Number(transferForm.amount);
    if (!transferForm.destinationAccountId.trim() || !amount || amount <= 0) {
      return setError("Укажите счёт получателя и сумму");
    }
    setBusy(true);
    setError("");
    try {
      let created: Transfer;
      if (demo) {
        if (amount > Number(selectedAccount.balance)) throw new Error("Недостаточно средств на счёте");
        created = {
          id: crypto.randomUUID(),
          sourceAccountId: selectedAccount.id,
          sourceAccountNumber: selectedAccount.accountNumber,
          destinationAccountId: transferForm.destinationAccountId.trim(),
          destinationAccountNumber: "PF000000000000000000",
          amount,
          currency: selectedAccount.currency,
          description: transferForm.description || "Перевод",
          status: amount >= 1000000 ? "PENDING_REVIEW" : "COMPLETED",
          createdAt: new Date().toISOString(),
        };
        if (created.status === "COMPLETED") {
          setAccounts((current) => current.map((account) => account.id === selectedAccount.id
            ? { ...account, balance: Number(account.balance) - amount }
            : account));
        }
      } else {
        created = await request<Transfer>("/api/v1/transfers", {
          method: "POST",
          headers: { "Idempotency-Key": crypto.randomUUID() },
          body: JSON.stringify({
            sourceAccountId: selectedAccount.id,
            destinationAccountId: transferForm.destinationAccountId.trim(),
            amount,
            currency: selectedAccount.currency,
            description: transferForm.description || undefined,
          }),
        }, token);
        await loadDashboard(token, role);
      }
      setTransfers((current) => demo ? [created, ...current] : current);
      setTransferForm({ destinationAccountId: "", amount: "", description: "" });
      setDialog(null);
      setToast(created.status === "PENDING_REVIEW" ? "Перевод отправлен на проверку" : "Перевод выполнен");
    } catch (transferError) {
      setError(transferError instanceof Error ? transferError.message : "Не удалось выполнить перевод");
    } finally {
      setBusy(false);
    }
  }

  async function reviewTransfer(transferId: string, action: "approve" | "reject") {
    setBusy(true);
    setError("");
    try {
      await request<Transfer>(`/api/v1/admin/transfers/${transferId}/${action}`, {
        method: "POST",
        ...(action === "reject" ? { body: JSON.stringify({ reason: "Отклонено администратором" }) } : {}),
      }, token);
      await loadDashboard(token, role);
      setToast(action === "approve" ? "Перевод подтверждён" : "Перевод отклонён");
    } catch (reviewError) {
      setError(reviewError instanceof Error ? reviewError.message : "Не удалось обработать перевод");
    } finally {
      setBusy(false);
    }
  }

  async function copyAccountId() {
    if (!selectedAccount) return;
    await navigator.clipboard.writeText(selectedAccount.id);
    setToast("ID счёта скопирован");
  }

  if (!signedIn) {
    return (
      <main className="auth-page">
        <section className="auth-story">
          <div className="brand light-brand"><span className="brand-mark">PF</span><span>PayFlow</span></div>
          <div className="story-copy">
            <p className="eyebrow lime-text">Цифровой кошелёк</p>
            <h1>Деньги движутся.<br />Вы всё контролируете.</h1>
            <p>Счета, переводы и история операций — в одном понятном интерфейсе.</p>
          </div>
          <div className="trust-row"><span>✓ JWT-защита</span><span>✓ Идемпотентные переводы</span><span>✓ Audit trail</span></div>
        </section>

        <section className="auth-panel">
          <div className="mobile-brand"><span className="brand-mark">PF</span><strong>PayFlow</strong></div>
          <div className="auth-card">
            <p className="eyebrow">Добро пожаловать</p>
            <h2>{authView === "login" ? "Войти в PayFlow" : "Создать профиль"}</h2>
            <p className="auth-hint">Используйте свой аккаунт или откройте безопасный демо-режим.</p>

            <div className="auth-tabs" role="tablist">
              <button className={authView === "login" ? "active" : ""} onClick={() => setAuthView("login")}>Вход</button>
              <button className={authView === "register" ? "active" : ""} onClick={() => setAuthView("register")}>Регистрация</button>
            </div>

            <form className="auth-form" onSubmit={submitAuth}>
              {authView === "register" && (
                <label>Имя и фамилия<input required minLength={2} value={authForm.fullName} onChange={(event) => setAuthForm({ ...authForm, fullName: event.target.value })} placeholder="Баглан Алиев" /></label>
              )}
              <label>Email<input required type="email" value={authForm.email} onChange={(event) => setAuthForm({ ...authForm, email: event.target.value })} placeholder="name@example.com" /></label>
              <label>Пароль<input required minLength={8} type="password" value={authForm.password} onChange={(event) => setAuthForm({ ...authForm, password: event.target.value })} placeholder="Не менее 8 символов" /></label>
              {error && <p className="error-message" role="alert">{error}</p>}
              <button className="auth-submit" disabled={busy}>{busy ? "Подождите…" : authView === "login" ? "Войти" : "Зарегистрироваться"}<span>→</span></button>
            </form>

            <div className="or"><span>или</span></div>
            <button className="demo-button" onClick={enterDemo}>Открыть демо без регистрации</button>
            <p className="privacy-note">Демо работает без подключения к backend и не сохраняет данные.</p>
          </div>
        </section>
      </main>
    );
  }

  return (
    <main className="app-shell">
      <aside className="sidebar">
        <div className="brand"><span className="brand-mark">PF</span><span>PayFlow</span></div>
        <nav className="main-nav" aria-label="Основная навигация">
          <a className="nav-item active" href="#overview"><span>⌂</span>Главная</a>
          <a className="nav-item" href="#accounts"><span>▣</span>Счета</a>
          <a className="nav-item" href="#transfer"><span>↗</span>Переводы</a>
          <a className="nav-item" href="#activity"><span>≡</span>История</a>
          {role === "ADMIN" && <a className="nav-item" href="#review"><span>◇</span>Проверка</a>}
        </nav>
        <div className="sidebar-foot">
          <a className="api-link" href={`${API_URL}/swagger-ui.html`} target="_blank" rel="noreferrer"><span>API</span>Swagger</a>
          <button className="profile-chip profile-button" onClick={signOut} title="Выйти">
            <span className="avatar">{fullName.slice(0, 2).toUpperCase()}</span>
            <span><strong>{fullName}</strong><small>{demo ? "Демо · выйти" : `${role} · выйти`}</small></span>
          </button>
        </div>
      </aside>

      <section className="workspace" id="overview">
        <header className="topbar">
          <div>
            <p className="eyebrow">{new Intl.DateTimeFormat("ru-RU", { weekday: "long", day: "numeric", month: "long" }).format(new Date())}</p>
            <h1>Добрый день, {fullName.split(" ")[0]}</h1>
          </div>
          <div className="topbar-actions">
            {demo && <span className="demo-pill">Демо-режим</span>}
            <span className="status"><i /> {error ? "Нужна проверка" : "Система работает"}</span>
            <button className="icon-button" aria-label="Обновить" disabled={demo || busy} onClick={() => void loadDashboard(token, role)}>↻</button>
          </div>
        </header>

        {error && <div className="global-error" role="alert"><span>!</span><p>{error}</p><button onClick={() => setError("")}>×</button></div>}

        {accounts.length === 0 && !busy ? (
          <section className="empty-state">
            <span className="empty-icon">PF</span>
            <p className="eyebrow">Первый шаг</p>
            <h2>Откройте свой первый счёт</h2>
            <p>Выберите валюту — счёт появится сразу и будет готов к тестовому пополнению.</p>
            <button className="primary-action dark-text" onClick={() => setDialog("account")}>Открыть счёт</button>
          </section>
        ) : (
          <div className="dashboard-grid">
            <section className="balance-card" id="accounts">
              <div className="balance-head">
                <select aria-label="Выбрать счёт" value={selectedAccount?.id || ""} onChange={(event) => setSelectedAccountId(event.target.value)}>
                  {accounts.map((account) => <option key={account.id} value={account.id}>{account.currency} · {shortAccount(account.accountNumber)}</option>)}
                </select>
                <button aria-label={balanceVisible ? "Скрыть баланс" : "Показать баланс"} onClick={() => setBalanceVisible((current) => !current)}>◉</button>
              </div>
              <strong className="balance">{balanceVisible && selectedAccount ? money(selectedAccount.balance, selectedAccount.currency) : "••••••"}</strong>
              <div className="account-number">
                <span>{selectedAccount?.currency} · Активный счёт</span>
                <button onClick={() => void copyAccountId()}>{selectedAccount ? shortAccount(selectedAccount.accountNumber) : ""} · копировать ID</button>
              </div>
              <div className="balance-actions">
                <button className="primary-action" onClick={() => setDialog("transfer")}><span>↗</span>Перевести</button>
                <button className="secondary-action" onClick={() => setDialog("topup")}><span>＋</span>Пополнить</button>
                <button className="secondary-action compact-action" onClick={() => setDialog("account")}>Новый счёт</button>
              </div>
            </section>

            <section className="quick-transfer" id="transfer">
              <div className="section-heading">
                <div><p className="eyebrow">Быстрая операция</p><h2>Новый перевод</h2></div>
                <span className="secure-badge">Защищено</span>
              </div>
              <button className="recipient-field" onClick={() => setDialog("transfer")}>
                <span className="field-icon">PF</span><span><small>Получатель</small>Введите ID счёта</span><b>→</b>
              </button>
              <div className="quick-info"><span>Лимит sandbox</span><strong>до 5 000 000 ₸</strong></div>
              <button className="continue-button full-button" onClick={() => setDialog("transfer")}>Продолжить <span>→</span></button>
            </section>

            <section className="activity-card" id="activity">
              <div className="section-heading">
                <div><p className="eyebrow">Последние операции</p><h2>История</h2></div>
                <span className="operation-count">{visibleTransfers.length} операций</span>
              </div>
              <div className="activity-list">
                {visibleTransfers.length === 0 && <p className="list-empty">Операций пока нет. Выполните первый перевод.</p>}
                {visibleTransfers.slice(0, 6).map((item) => {
                  const incoming = item.destinationAccountId === selectedAccount?.id;
                  return (
                    <article className="activity-item" key={item.id}>
                      <span className={`activity-icon ${incoming ? "in" : "out"}`}>{incoming ? "↓" : "↗"}</span>
                      <span className="activity-copy"><strong>{item.description || (incoming ? "Входящий перевод" : "Перевод")}</strong><small>{activityDate(item.createdAt)} · {item.status === "PENDING_REVIEW" ? "На проверке" : item.status === "REJECTED" ? "Отклонён" : "Выполнен"}</small></span>
                      <strong className={incoming ? "positive" : ""}>{incoming ? "+ " : "− "}{money(item.amount, item.currency)}</strong>
                    </article>
                  );
                })}
              </div>
            </section>

            <aside className="insight-card">
              <span className="insight-icon">✓</span>
              <p className="eyebrow">Безопасность</p>
              <h2>Всё под контролем</h2>
              <p>JWT-сессия активна. Повторные запросы защищены ключом идемпотентности, крупные операции проходят проверку.</p>
              <a className="text-button" href={`${API_URL}/swagger-ui.html`} target="_blank" rel="noreferrer">Открыть API →</a>
            </aside>

            {role === "ADMIN" && (
              <section className="review-card" id="review">
                <div className="section-heading"><div><p className="eyebrow">Роль администратора</p><h2>Ожидают проверки</h2></div><span className="operation-count">{pending.length}</span></div>
                {pending.length === 0 && <p className="list-empty">Новых операций для проверки нет.</p>}
                {pending.map((item) => (
                  <article className="review-item" key={item.id}>
                    <div><strong>{money(item.amount, item.currency)}</strong><small>{item.sourceAccountNumber} → {item.destinationAccountNumber}</small></div>
                    <div className="review-actions"><button disabled={busy} onClick={() => void reviewTransfer(item.id, "reject")}>Отклонить</button><button disabled={busy} onClick={() => void reviewTransfer(item.id, "approve")}>Подтвердить</button></div>
                  </article>
                ))}
              </section>
            )}
          </div>
        )}
      </section>

      {dialog && (
        <div className="modal-backdrop" role="presentation" onMouseDown={(event) => event.target === event.currentTarget && setDialog(null)}>
          <section className="modal" role="dialog" aria-modal="true" aria-labelledby="dialog-title">
            <button className="modal-close" aria-label="Закрыть" onClick={() => setDialog(null)}>×</button>
            {dialog === "transfer" && (
              <form onSubmit={createTransfer}>
                <p className="eyebrow">Защищённая операция</p><h2 id="dialog-title">Новый перевод</h2>
                <p className="modal-hint">Средства будут отправлены с {selectedAccount ? shortAccount(selectedAccount.accountNumber) : "выбранного счёта"}.</p>
                <label>ID счёта получателя<input required value={transferForm.destinationAccountId} onChange={(event) => setTransferForm({ ...transferForm, destinationAccountId: event.target.value })} placeholder="UUID счёта получателя" /></label>
                <label>Сумма<div className="currency-input"><input required type="number" min="0.01" step="0.01" value={transferForm.amount} onChange={(event) => setTransferForm({ ...transferForm, amount: event.target.value })} placeholder="0.00" /><span>{selectedAccount?.currency}</span></div></label>
                <label>Назначение<input maxLength={140} value={transferForm.description} onChange={(event) => setTransferForm({ ...transferForm, description: event.target.value })} placeholder="Например, возврат долга" /></label>
                <button className="auth-submit" disabled={busy}>{busy ? "Выполняем…" : "Перевести"}<span>→</span></button>
              </form>
            )}
            {dialog === "topup" && (
              <form onSubmit={topUp}>
                <p className="eyebrow">Sandbox</p><h2 id="dialog-title">Пополнить счёт</h2>
                <p className="modal-hint">Тестовое пополнение доступно только в демонстрационной среде.</p>
                <label>Сумма<div className="currency-input"><input required type="number" min="0.01" step="0.01" value={topupAmount} onChange={(event) => setTopupAmount(event.target.value)} placeholder="0.00" /><span>{selectedAccount?.currency}</span></div></label>
                <button className="auth-submit" disabled={busy}>{busy ? "Пополняем…" : "Пополнить"}<span>＋</span></button>
              </form>
            )}
            {dialog === "account" && (
              <form onSubmit={createAccount}>
                <p className="eyebrow">Новый продукт</p><h2 id="dialog-title">Открыть счёт</h2>
                <p className="modal-hint">Выберите валюту. Обмен между разными валютами в demo-версии отключён.</p>
                <label>Валюта<select value={newCurrency} onChange={(event) => setNewCurrency(event.target.value as "KZT" | "USD" | "EUR")}><option value="KZT">KZT — Казахстанский тенге</option><option value="USD">USD — Доллар США</option><option value="EUR">EUR — Евро</option></select></label>
                <button className="auth-submit" disabled={busy}>{busy ? "Открываем…" : "Открыть счёт"}<span>→</span></button>
              </form>
            )}
          </section>
        </div>
      )}

      {toast && <div className="toast" role="status"><span>✓</span>{toast}</div>}
    </main>
  );
}
