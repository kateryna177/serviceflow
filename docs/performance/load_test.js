// Load test for requirement NFR "95% of page requests are answered in less than 2 s with 50 concurrent users".
// 50 virtual users work at the same time for about 3 minutes:
//   35 customers   - open the service list, the list of their requests, sometimes create a request
//   10 dispatchers - open the request queue, the day's visits and the KPI page
//    5 technicians - open "My day" and poll the unread notifications
// plus one login per second (BCrypt is the most expensive operation of the backend).
import http from 'k6/http';
import { sleep } from 'k6';
import { BASE, login, getJson, postJson, requestBody, isoDate, mustBe } from './common.js';
import { check } from 'k6';

export const options = {
  scenarios: {
    customers:   { executor: 'ramping-vus', exec: 'customer',   startVUs: 0, stages: [{ duration: '30s', target: 35 }, { duration: '2m', target: 35 }, { duration: '10s', target: 0 }] },
    dispatchers: { executor: 'ramping-vus', exec: 'dispatcher', startVUs: 0, stages: [{ duration: '30s', target: 10 }, { duration: '2m', target: 10 }, { duration: '10s', target: 0 }] },
    technicians: { executor: 'ramping-vus', exec: 'technician', startVUs: 0, stages: [{ duration: '30s', target: 5 },  { duration: '2m', target: 5 },  { duration: '10s', target: 0 }] },
    logins:      { executor: 'constant-arrival-rate', exec: 'loginOnly', rate: 1, timeUnit: '1s', duration: '2m40s', preAllocatedVUs: 3, maxVUs: 10 },
  },
  thresholds: {
    'http_req_duration{kind:page}':  ['p(95)<2000'],
    'http_req_duration{kind:write}': ['p(95)<2000'],
    'http_req_duration{kind:login}': ['p(95)<2000'],
    http_req_failed: ['rate<0.01'],
    checks: ['rate>0.99'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'max'],
};

export function setup() {
  const customer = login('customer@serviceflow.test');
  const dispatcher = login('dispatcher@serviceflow.test');
  const technician = login('technician@serviceflow.test');
  const types = getJson(customer, '/api/service-types');
  mustBe(types, 200, 'service types');
  return { customer, dispatcher, technician, serviceTypeId: types.json()[0].id };
}

export function customer(data) {
  const r1 = getJson(data.customer, '/api/service-types');
  const r2 = getJson(data.customer, '/api/requests/mine');
  check(r1, { 'service types 200': (r) => r.status === 200 });
  check(r2, { 'my requests 200': (r) => r.status === 200 });
  if (__ITER % 8 === 0) {
    const r3 = postJson(data.customer, '/api/requests', requestBody(data.serviceTypeId, __VU * 1000 + __ITER));
    check(r3, { 'create request 201': (r) => r.status === 201 });
  }
  sleep(1 + Math.random() * 2); // the user reads the page for 1-3 seconds
}

export function dispatcher(data) {
  const r1 = getJson(data.dispatcher, '/api/requests?status=NEW&status=UNSCHEDULED');
  const r2 = getJson(data.dispatcher, `/api/appointments?date=${isoDate(0)}`);
  const r3 = getJson(data.dispatcher, '/api/kpi');
  check(r1, { 'queue 200': (r) => r.status === 200 });
  check(r2, { 'day visits 200': (r) => r.status === 200 });
  check(r3, { 'kpi 200': (r) => r.status === 200 });
  sleep(2 + Math.random() * 3);
}

export function technician(data) {
  const r1 = getJson(data.technician, '/api/my-work');
  const r2 = getJson(data.technician, '/api/notifications/unread-count');
  check(r1, { 'my work 200': (r) => r.status === 200 });
  check(r2, { 'unread count 200': (r) => r.status === 200 });
  sleep(2 + Math.random() * 3);
}

export function loginOnly() {
  const r = http.post(`${BASE}/api/auth/login`,
    JSON.stringify({ email: 'customer@serviceflow.test', password: __ENV.PASSWORD || 'Password123!' }),
    { headers: { 'Content-Type': 'application/json' }, tags: { kind: 'login' } });
  check(r, { 'login 200': (x) => x.status === 200 });
}
