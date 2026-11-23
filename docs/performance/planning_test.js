// Requirement NFR "a schedule for 100 requests and 10 technicians is created in less than 30 seconds".
// Steps (all through the real REST API, so the time includes HTTP, security, database and the scheduling core):
//   1. the administrator creates 10 technicians that have all skills and work Mon-Fri 08:00-17:00 (skipped if they exist);
//   2. a customer creates 100 new requests;
//   3. the dispatcher calls "preview" and then "run" for exactly these 100 requests; the time of both calls is measured.
// Run it ONCE on a fresh database (docker compose down -v, then up -d).
import http from 'k6/http';
import { Trend } from 'k6/metrics';
import { BASE, PASSWORD, login, getJson, postJson, putJson, requestBody, mustBe } from './common.js';

const previewMs = new Trend('plan_preview_ms', true);
const runMs = new Trend('plan_run_ms', true);

export const options = {
  scenarios: { once: { executor: 'shared-iterations', vus: 1, iterations: 1, maxDuration: '10m' } },
  thresholds: { plan_run_ms: ['max<30000'], plan_preview_ms: ['max<30000'] },
  summaryTrendStats: ['avg', 'min', 'max'],
};

const TECHNICIANS = 10;
const REQUESTS = 100;

export default function () {
  const admin = login('admin@serviceflow.test');
  const dispatcher = login('dispatcher@serviceflow.test');
  const customer = login('customer@serviceflow.test');

  const skills = getJson(admin, '/api/skills');
  mustBe(skills, 200, 'skills');
  const skillList = skills.json().map((s) => ({ skillId: s.id, level: 3 }));
  const days = [1, 2, 3, 4, 5].map((d) => ({ weekday: d, startTime: '08:00:00', endTime: '17:00:00' }));

  // 1. technicians
  for (let i = 1; i <= TECHNICIANS; i++) {
    const email = `load-tech-${i}@serviceflow.test`;
    const created = postJson(admin, '/api/admin/users',
      { email: email, password: PASSWORD, fullName: `Load Technician ${i}`, role: 'TECHNICIAN' });
    let userId = null;
    if (created.status === 201) {
      userId = created.json('id');
    } else {
      continue; // already exists from an earlier run: its profile was created then
    }
    const lat = 55.90 + (i % 5) * 0.015;
    const lon = 23.28 + Math.floor(i / 5) * 0.04;
    mustBe(postJson(admin, '/api/technicians', { userId: userId, homeLatitude: lat, homeLongitude: lon }), 201, `technician ${i}`);
    mustBe(putJson(admin, `/api/technicians/${userId}/skills`, { skills: skillList }), 200, `skills ${i}`);
    mustBe(putJson(admin, `/api/technicians/${userId}/working-hours`, { days: days }), 200, `hours ${i}`);
  }
  const fleet = getJson(dispatcher, '/api/technicians');
  mustBe(fleet, 200, 'technicians list');
  const activeTechnicians = fleet.json().filter((t) => t.active && t.workingHours.length > 0).length;

  // 2. requests
  const types = getJson(customer, '/api/service-types');
  mustBe(types, 200, 'service types');
  const typeIds = types.json().map((t) => t.id);
  const ids = [];
  for (let n = 1; n <= REQUESTS; n++) {
    const r = postJson(customer, '/api/requests', requestBody(typeIds[n % typeIds.length], n));
    mustBe(r, 201, `request ${n}`);
    ids.push(r.json('id'));
  }

  // 3. planning
  const command = { horizonDays: 14, requestIds: ids };
  const p1 = postJson(dispatcher, '/api/planning/preview', command, 'plan');
  mustBe(p1, 200, 'preview');
  previewMs.add(p1.timings.duration);
  const p2 = postJson(dispatcher, '/api/planning/run', command, 'plan');
  mustBe(p2, 200, 'run');
  runMs.add(p2.timings.duration);

  console.log(`RESULT technicians with working hours: ${activeTechnicians}; requests: ${REQUESTS}`);
  console.log(`RESULT preview ${Math.round(p1.timings.duration)} ms, run ${Math.round(p2.timings.duration)} ms`);
  console.log(`RESULT run response (first 700 characters): ${String(p2.body).substring(0, 700)}`);
}
