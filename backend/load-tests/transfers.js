import http from 'k6/http';
import { check, sleep } from 'k6';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';

export const options = {
  scenarios: {
    transfers: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 5),
      duration: __ENV.DURATION || '20s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
  },
};

function jsonPost(path, body, token, extraHeaders = {}) {
  return http.post(`${baseUrl}${path}`, JSON.stringify(body), {
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...extraHeaders,
    },
  });
}

export function setup() {
  const run = Date.now();
  const password = 'StrongPass1!';
  const sender = jsonPost('/api/v1/auth/register', {
    email: `load.sender.${run}@demo.local`, password, fullName: 'Load Sender',
  }).json();
  const receiver = jsonPost('/api/v1/auth/register', {
    email: `load.receiver.${run}@demo.local`, password, fullName: 'Load Receiver',
  }).json();

  const source = jsonPost('/api/v1/accounts', { currency: 'KZT' }, sender.accessToken).json();
  const destination = jsonPost('/api/v1/accounts', { currency: 'KZT' }, receiver.accessToken).json();
  jsonPost(`/api/v1/sandbox/accounts/${source.id}/top-up`, { amount: 5000000 }, sender.accessToken);

  return { token: sender.accessToken, sourceId: source.id, destinationId: destination.id };
}

export default function (data) {
  const response = jsonPost('/api/v1/transfers', {
    sourceAccountId: data.sourceId,
    destinationAccountId: data.destinationId,
    amount: 1,
    currency: 'KZT',
    description: 'k6 portfolio load test',
  }, data.token, { 'Idempotency-Key': `k6-${__VU}-${__ITER}-${Date.now()}` });

  check(response, {
    'transfer is accepted': (r) => r.status === 201,
    'valid transfer state': (r) => ['COMPLETED', 'PENDING_REVIEW'].includes(r.json('status')),
  });
  sleep(0.1);
}
