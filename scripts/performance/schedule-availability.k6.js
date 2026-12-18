import http from 'k6/http';
import { check } from 'k6';
import { Rate } from 'k6/metrics';

// Asia/Shanghai is UTC+8 and does not observe DST. k6's Goja runtime may not
// implement Intl.DateTimeFormat time zones, so this file does not use Intl.
// Set VISIT_DATE (YYYY-MM-DD) to pin the day. The default is tomorrow in UTC+8.
function pad2(value) {
  return value < 10 ? '0' + value : String(value);
}

function tomorrowShanghai(now) {
  const shifted = new Date(now.getTime() + 8 * 60 * 60 * 1000);
  const next = new Date(Date.UTC(
    shifted.getUTCFullYear(),
    shifted.getUTCMonth(),
    shifted.getUTCDate() + 1,
  ));
  return next.getUTCFullYear() + '-' + pad2(next.getUTCMonth() + 1) + '-' + pad2(next.getUTCDate());
}

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const departmentId = __ENV.DEPARTMENT_ID || '9101';
const visitDate = __ENV.VISIT_DATE || tomorrowShanghai(new Date());
const allowEmpty = __ENV.ALLOW_EMPTY === '1';
const vus = Number(__ENV.VUS || 10);
const duration = __ENV.DURATION || '30s';

// Fraction of iterations whose HTTP status, Result.code, or data check failed.
// http_req_failed stays a transport metric and is not this rate.
const businessErrorRate = new Rate('business_error_rate');

export const options = {
  scenarios: {
    availableSchedules: {
      executor: 'constant-vus',
      vus,
      duration,
    },
  },
  thresholds: {
    business_error_rate: ['rate==0'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(50)', 'p(90)', 'p(95)', 'p(99)'],
};

function businessOk(response) {
  return check(response, {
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

export default function () {
  const headers = {};
  if (__ENV.AUTH_TOKEN) headers.Authorization = `Bearer ${__ENV.AUTH_TOKEN}`;
  const response = http.get(
    `${baseUrl}/api/registration/schedules?departmentId=${departmentId}&visitDate=${visitDate}`,
    { headers, tags: { name: 'availableSchedules' } },
  );
  businessErrorRate.add(!businessOk(response));
}

export function handleSummary(data) {
  const durationStats = data.metrics.http_req_duration
    ? data.metrics.http_req_duration.values
    : {};
  const business = data.metrics.business_error_rate
    ? data.metrics.business_error_rate.values
    : {};
  const httpFailed = data.metrics.http_req_failed
    ? data.metrics.http_req_failed.values
    : {};
  const summary = {
    url: `${baseUrl}/api/registration/schedules`,
    vus,
    duration,
    visitDate,
    avgMs: durationStats.avg,
    p50Ms: durationStats.med,
    p95Ms: durationStats['p(95)'],
    p99Ms: durationStats['p(99)'],
    count: data.metrics.http_reqs ? data.metrics.http_reqs.values.count : null,
    errorRate: business.rate,
    httpReqFailedRate: httpFailed.rate,
  };
  return { stdout: JSON.stringify(summary, null, 2) + '\n' };
}
