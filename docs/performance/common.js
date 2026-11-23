// Shared helpers for the ServiceFlow k6 scripts.
import http from 'k6/http';
import { check, fail } from 'k6';

export const BASE = __ENV.BASE_URL || 'http://host.docker.internal:8081';
export const PASSWORD = __ENV.PASSWORD || 'Password123!';
const JSON_HEADERS = { 'Content-Type': 'application/json' };

export function login(email, password) {
  const res = http.post(`${BASE}/api/auth/login`,
    JSON.stringify({ email: email, password: password || PASSWORD }), { headers: JSON_HEADERS, tags: { kind: 'login' } });
  if (res.status !== 200) {
    fail(`login failed for ${email}: HTTP ${res.status} ${res.body}`);
  }
  return res.json('token');
}

export function auth(token, kind) {
  return { headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, tags: { kind: kind || 'page' } };
}

export function getJson(token, path, kind) {
  return http.get(`${BASE}${path}`, auth(token, kind));
}

export function postJson(token, path, body, kind) {
  return http.post(`${BASE}${path}`, body === undefined ? null : JSON.stringify(body), auth(token, kind || 'write'));
}

export function putJson(token, path, body, kind) {
  return http.put(`${BASE}${path}`, JSON.stringify(body), auth(token, kind || 'write'));
}

export function requestBody(serviceTypeId, n, urgency) {
  // Addresses are scattered around Šiauliai so that travel times differ.
  const lat = 55.93 + ((n * 37) % 100) / 1000;
  const lon = 23.31 + ((n * 53) % 100) / 700;
  return {
    serviceTypeId: serviceTypeId,
    description: `k6 load test request ${n}`,
    addressLine: `Test street ${n % 90 + 1}`,
    city: 'Šiauliai',
    latitude: lat,
    longitude: lon,
    urgency: urgency || (n % 10 === 0 ? 'URGENT' : 'NORMAL'),
  };
}

export function isoDate(offsetDays) {
  const d = new Date(Date.now() + offsetDays * 86400000);
  return d.toISOString().substring(0, 10);
}

export function mustBe(res, status, what) {
  const ok = check(res, { [`${what}: HTTP ${status}`]: (r) => r.status === status });
  if (!ok) {
    fail(`${what} failed: HTTP ${res.status} ${String(res.body).substring(0, 300)}`);
  }
}
