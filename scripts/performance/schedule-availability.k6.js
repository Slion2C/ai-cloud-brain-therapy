import http from 'k6/http';
import { check } from 'k6';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const departmentId = __ENV.DEPARTMENT_ID || '9101';
function tomorrowShanghai() {
  const today = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(new Date());
  const [year, month, day] = today.split('-').map(Number);
  const next = new Date(Date.UTC(year, month - 1, day + 1));
  const nextMonth = String(next.getUTCMonth() + 1).padStart(2, '0');
  const nextDay = String(next.getUTCDate()).padStart(2, '0');
  return `${next.getUTCFullYear()}-${nextMonth}-${nextDay}`;
}

const visitDate = __ENV.VISIT_DATE || tomorrowShanghai();
const allowEmpty = __ENV.ALLOW_EMPTY === '1';
const vus = Number(__ENV.VUS || 10);
const duration = __ENV.DURATION || '30s';

export const options = {
  scenarios: {
    availableSchedules: {
      executor: 'constant-vus',
      vus,
      duration,
    },
  },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(50)', 'p(90)', 'p(95)', 'p(99)'],
};

export default function () {
  const headers = {};
  if (__ENV.AUTH_TOKEN) headers.Authorization = `Bearer ${__ENV.AUTH_TOKEN}`;
  const response = http.get(
    `${baseUrl}/api/registration/schedules?departmentId=${departmentId}&visitDate=${visitDate}`,
    { headers, tags: { name: 'availableSchedules' } },
  );
  check(response, {
    'status is 200': (item) => item.status === 200,
    'business code is 200': (item) => {
      try {
        return JSON.parse(item.body).code === 200;
      } catch (error) {
        return false;
      }
    },
    'data is non-empty unless ALLOW_EMPTY=1': (item) => {
      if (allowEmpty) return true;
      try {
        const data = JSON.parse(item.body).data;
        return Array.isArray(data) && data.length > 0;
      } catch (error) {
        return false;
      }
    },
  });
}

export function handleSummary(data) {
  const durationStats = data.metrics.http_req_duration.values;
  const summary = {
    url: `${baseUrl}/api/registration/schedules`,
    vus,
    duration,
    avgMs: durationStats.avg,
    p50Ms: durationStats.med,
    p95Ms: durationStats['p(95)'],
    p99Ms: durationStats['p(99)'],
    count: data.metrics.http_reqs.values.count,
    errorRate: data.metrics.http_req_failed.values.rate,
  };
  return { stdout: JSON.stringify(summary, null, 2) + '\n' };
}
