#!/usr/bin/env node
/**
 * Dependency-free load probe for GET /api/registration/schedules.
 *
 * Environment:
 *   BASE_URL        default http://localhost:8080
 *   DEPARTMENT_ID   default 9101 (synthetic fixture department)
 *   VISIT_DATE      default tomorrow in Asia/Shanghai, YYYY-MM-DD
 *   ALLOW_EMPTY     set to 1 to accept an empty data array (past dates return [])
 *   VUS             default 10
 *   DURATION        default 30s (also 500ms, 1m)
 *   STAGES          optional comma list, for example 10,30,50,100
 *   WARMUP          requests before measurement, default 20
 *   AUTH_TOKEN      optional Bearer token; required when the gateway enforces login
 *   OUT_FILE        optional path for the JSON report
 *
 *   node scripts/performance/schedule-availability.mjs --self-test
 */

import { performance } from 'node:perf_hooks';
import { writeFile } from 'node:fs/promises';

const args = new Set(process.argv.slice(2));

function percentile(sorted, p) {
  if (sorted.length === 0) return null;
  const rank = (p / 100) * (sorted.length - 1);
  const low = Math.floor(rank);
  const high = Math.ceil(rank);
  if (low === high) return sorted[low];
  return sorted[low] + (sorted[high] - sorted[low]) * (rank - low);
}

function parseDuration(value) {
  const match = /^(\d+(?:\.\d+)?)(ms|s|m)$/.exec(String(value).trim());
  if (!match) throw new Error(`bad duration: ${value}`);
  const amount = Number(match[1]);
  if (match[2] === 'ms') return amount;
  if (match[2] === 's') return amount * 1000;
  return amount * 60 * 1000;
}

function tomorrowShanghai(now = new Date()) {
  const today = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(now);
  const [year, month, day] = today.split('-').map(Number);
  const next = new Date(Date.UTC(year, month - 1, day + 1));
  const nextMonth = String(next.getUTCMonth() + 1).padStart(2, '0');
  const nextDay = String(next.getUTCDate()).padStart(2, '0');
  return `${next.getUTCFullYear()}-${nextMonth}-${nextDay}`;
}

function summarize(samples, errors, attempts, elapsedMs, meta) {
  const sorted = [...samples].sort((a, b) => a - b);
  const sum = samples.reduce((total, value) => total + value, 0);
  return {
    ...meta,
    attempts,
    completed: samples.length,
    errors,
    errorRate: attempts === 0 ? null : errors / attempts,
    elapsedMs: Math.round(elapsedMs),
    qps: elapsedMs === 0 ? null : Number((attempts / (elapsedMs / 1000)).toFixed(2)),
    avgMs: samples.length === 0 ? null : Number((sum / samples.length).toFixed(2)),
    p50Ms: percentile(sorted, 50),
    p95Ms: percentile(sorted, 95),
    p99Ms: percentile(sorted, 99),
    minMs: sorted[0] ?? null,
    maxMs: sorted[sorted.length - 1] ?? null,
  };
}

async function requestOnce(url, headers) {
  const response = await fetch(url, { headers });
  const text = await response.text();
  let code = null;
  let dataLength = null;
  try {
    const parsed = JSON.parse(text);
    code = parsed.code;
    dataLength = Array.isArray(parsed.data) ? parsed.data.length : null;
  } catch {
    code = null;
  }
  return { status: response.status, code, dataLength, bytes: text.length };
}

function isBusinessOk(result, allowEmpty) {
  return result.status === 200
    && result.code === 200
    && (allowEmpty || (result.dataLength ?? 0) > 0);
}

async function runStage({ url, headers, vus, durationMs, warmup, allowEmpty }) {
  for (let i = 0; i < warmup; i += 1) {
    try {
      await requestOnce(url, headers);
    } catch {
      // Warmup failures are reported only by the measured stage.
    }
  }
  const started = performance.now();
  const deadline = started + durationMs;
  const samples = [];
  let errors = 0;
  let attempts = 0;
  async function worker() {
    while (performance.now() < deadline) {
      attempts += 1;
      const t0 = performance.now();
      try {
        const result = await requestOnce(url, headers);
        samples.push(performance.now() - t0);
        if (!isBusinessOk(result, allowEmpty)) errors += 1;
      } catch {
        samples.push(performance.now() - t0);
        errors += 1;
      }
    }
  }
  await Promise.all(Array.from({ length: vus }, () => worker()));
  return summarize(samples, errors, attempts, performance.now() - started, {
    url,
    vus,
    durationMs,
    warmup,
    allowEmpty,
  });
}

function selfTest() {
  const sorted = Array.from({ length: 100 }, (_, index) => index + 1);
  const p50 = percentile(sorted, 50);
  const p95 = percentile(sorted, 95);
  const p99 = percentile(sorted, 99);
  const failures = [];
  if (Math.abs(p50 - 50.5) > 0.001) failures.push(`p50 ${p50}`);
  if (Math.abs(p95 - 95.05) > 0.001) failures.push(`p95 ${p95}`);
  if (Math.abs(p99 - 99.01) > 0.001) failures.push(`p99 ${p99}`);
  if (parseDuration('30s') !== 30000) failures.push('30s');
  if (parseDuration('500ms') !== 500) failures.push('500ms');
  if (parseDuration('1m') !== 60000) failures.push('1m');
  if (tomorrowShanghai(new Date('2026-12-18T15:30:00Z')) !== '2026-12-19') {
    failures.push(`before shanghai midnight ${tomorrowShanghai(new Date('2026-12-18T15:30:00Z'))}`);
  }
  if (tomorrowShanghai(new Date('2026-12-18T16:30:00Z')) !== '2026-12-20') {
    failures.push(`after shanghai midnight ${tomorrowShanghai(new Date('2026-12-18T16:30:00Z'))}`);
  }
  if (!isBusinessOk({ status: 200, code: 200, dataLength: 0 }, false)) {
    // empty data is a failure unless allowEmpty
  } else {
    failures.push('empty data accepted');
  }
  if (!isBusinessOk({ status: 200, code: 200, dataLength: 2 }, false)) failures.push('nonempty rejected');
  if (isBusinessOk({ status: 200, code: 500, dataLength: 2 }, false)) failures.push('business 500 accepted');
  const report = summarize([10, 20, 30], 1, 4, 1000, { label: 'self-test' });
  if (report.errorRate !== 0.25 || report.qps !== 4 || report.p50Ms !== 20) {
    failures.push(`summary ${JSON.stringify(report)}`);
  }
  if (failures.length > 0) {
    console.error(failures.join('\n'));
    process.exit(1);
  }
  console.log(JSON.stringify({ ok: true, p50, p95, p99 }, null, 2));
}

if (args.has('--self-test')) {
  selfTest();
} else {
  const baseUrl = (process.env.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
  const departmentId = process.env.DEPARTMENT_ID || '9101';
  const visitDate = process.env.VISIT_DATE || tomorrowShanghai();
  const allowEmpty = process.env.ALLOW_EMPTY === '1';
  const duration = process.env.DURATION || '30s';
  const warmup = Number(process.env.WARMUP || 20);
  const stages = (process.env.STAGES || process.env.VUS || '10')
    .split(',')
    .map((value) => Number(value.trim()))
    .filter((value) => Number.isFinite(value) && value > 0);
  const headers = {};
  if (process.env.AUTH_TOKEN) headers.authorization = `Bearer ${process.env.AUTH_TOKEN}`;
  const url = `${baseUrl}/api/registration/schedules?departmentId=${encodeURIComponent(departmentId)}&visitDate=${encodeURIComponent(visitDate)}`;
  const results = [];
  for (const vus of stages) {
    results.push(await runStage({
      url,
      headers,
      vus,
      durationMs: parseDuration(duration),
      warmup,
      allowEmpty,
    }));
  }
  const body = JSON.stringify(results.length === 1 ? results[0] : results, null, 2);
  if (process.env.OUT_FILE) await writeFile(process.env.OUT_FILE, body + '\n', 'utf8');
  console.log(body);
}
