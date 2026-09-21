// Run from the repository root: node docs/design/patient-imaging-archive-prototype.test.mjs
// Uses the workstation's existing happy-dom dependency. No browser or network required.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { Window } from '../../frontend/doctor-workstation/node_modules/happy-dom/lib/index.js';

const html = await readFile(new URL('./patient-imaging-archive-prototype.html', import.meta.url), 'utf8');
const script = await readFile(new URL('./patient-imaging-archive-prototype.js', import.meta.url), 'utf8');
const window = new Window({ settings: { enableJavaScriptEvaluation: true, disableCSSFileLoading: true, disableJavaScriptFileLoading: true } });
const errors = [];
window.addEventListener('error', e => errors.push(e.message));
window.document.write(html.replace(/<script[^>]*src=[^>]*><\/script>/g, ''));
const timers = [];
window.setTimeout = fn => { timers.push(fn); return timers.length; };
window.clearTimeout = () => {};
window.eval(script);
const $ = selector => { const el = window.document.querySelector(selector); assert.ok(el, `Missing ${selector}`); return el; };
const click = selector => $(selector).click();
const change = (selector, value) => { const el = $(selector); if (el.type === 'checkbox') el.checked = value; else el.value = value; el.dispatchEvent(new window.Event('change', { bubbles: true })); };
const input = (selector, value) => { const el = $(selector); el.value = value; el.dispatchEvent(new window.Event('input', { bubbles: true })); };
const scenario = value => change('#scenario', value);
const flush = () => { while (timers.length) timers.shift()(); };
const text = () => $('#app').textContent;
let groups = 0;
function check(label, fn) { fn(); assert.deepEqual(errors, [], label); groups++; console.log(`PASS ${label}`); }

try {
  check('Same-name patients remain separate, and empty/search states work', () => {
    input('#patient-search', '林示例');
    assert.equal(window.document.querySelectorAll('.patient').length, 2);
    click('[data-action="patient"][data-id="DEMO-003"]');
    assert.match(text(), /尚无历史影像/);
    assert.equal(window.document.querySelectorAll('.exam-card').length, 0);
    input('#patient-search', 'DEMO-002');
    assert.equal(window.document.querySelectorAll('.patient').length, 1);
    click('[data-action="patient"][data-id="DEMO-002"]');
    assert.match(text(), /胸部 CT/);
    assert.doesNotMatch($('.timeline').textContent, /头颅/);
    scenario('none');
    assert.match(text(), /选择一位患者/);
  });
  check('Different exam profiles cannot form a pair; filters expand the history range', () => {
    scenario('normal');
    click('[data-action="set-baseline"][data-id="US-0905"]');
    assert.equal($('[data-action="compare"]').disabled, true);
    change('#days-filter', 'ALL');
    assert.equal(window.document.querySelectorAll('.exam-card').length, 6);
    change('#profile-filter', 'ECG_12LEAD');
    assert.equal(window.document.querySelectorAll('.exam-card').length, 1);
  });
  check('Generate requires doctor verification; archived reports stay read-only', () => {
    scenario('normal');click('[data-action="compare"]');
    assert.equal($('[data-action="generate"]').disabled, true);
    change('#match-confirm', true);click('[data-action="generate"]');
    assert.ok($('.spinner'));
    assert.match(text(), /正在生成前后对比/);
    flush();
    assert.match($('.ai-head').textContent, /待医生核对/);
    click('[data-action="confirm-ai"]');
    assert.equal($('[data-action="apply-ai"]').disabled, true);
    click('[data-action="tab-report"]');
    assert.equal(window.document.querySelectorAll('.report-page').length, 2);
    assert.equal(window.document.querySelectorAll('.report-page textarea').length, 0);
  });
  check('Preview changes preserve confirmation; selected sources invalidate it', () => {
    scenario('confirmed');
    change('[data-control="page"][data-side="current"]', '3');
    click('[data-action="zoom-in"][data-side="current"]');
    change('[data-control="attachment"][data-side="current"]', '1');
    assert.equal($('[data-action="apply-ai"]').disabled, false);
    click('[data-action="evidence"]');
    assert.equal($('[data-control="page"][data-side="current"]').value, '1');
    $('.selection-box').open = true;
    change('[data-control="source"][data-side="current"][value="3"]', true);
    assert.equal($('.selection-box').open, true);
    assert.match($('.ai-head').textContent, /已过期/);
    assert.equal($('[data-action="generate"]').disabled, true);
    assert.equal(window.document.querySelector('[data-action="apply-ai"]'), null);
  });
  check('Edited or empty AI content must be reviewed; result pagination works', () => {
    scenario('confirmed');
    input('#item-text', '');click('[data-action="confirm-ai"]');
    assert.equal($('[data-action="apply-ai"]').disabled, true);
    input('#item-text', '医生核对后的演示摘要');
    click('[data-action="next-item"]');
    assert.match($('.result-meta').textContent, /大小变化/);
    click('[data-action="prev-item"]');
    assert.equal($('#item-text').value, '医生核对后的演示摘要');
    click('[data-action="confirm-ai"]');
    assert.equal($('[data-action="apply-ai"]').disabled, false);
  });
  check('Recording round trip preserves manual content and only explicitly appends', () => {
    scenario('record');input('#record-report', '医生手工内容：请保留此段。');
    input('#record-findings', '医生补充所见');
    assert.equal($('#record-confirm').checked, false);
    click('[data-action="record-history"]');
    click('[data-action="choose-history"][data-id="CT-0810"]');
    change('#match-confirm', true);
    assert.equal($('[data-action="generate"]').disabled, true);
    change('#findings-confirm', true);click('[data-action="generate"]');flush();
    assert.equal($('[data-action="apply-ai"]').disabled, true);
    change('[data-control="page"][data-side="current"]', '4');
    click('[data-action="zoom-in"][data-side="current"]');
    click('[data-action="back"]');
    assert.equal($('#record-report').value, '医生手工内容：请保留此段。');
    click('[data-action="record-history"]');click('[data-action="choose-history"][data-id="CT-0810"]');
    // A revisit must retain the selected range, preview, and pending results.
    assert.match($('.ai-head').textContent, /待医生核对/);
    assert.equal($('[data-control="page"][data-side="current"]').value, '4');
    assert.match($('.comparison-grid').textContent, /125%/);
    click('[data-action="confirm-ai"]');click('[data-action="apply-ai"]');
    assert.ok($('#record-report').value.startsWith('医生手工内容：请保留此段。'));
    assert.match($('#record-report').value, /前后对比摘要 · 医生已确认/);
    input('#record-findings', '重新核对后的所见');
    assert.match($('.record-form .subtle-note').textContent, /此前采用的对比段待复核/);
    assert.ok($('#record-report').value.startsWith('医生手工内容：请保留此段。'));
  });
  check('Unknown metadata and mismatched organs cannot be bypassed by checkboxes', () => {
    for (const value of ['unknown', 'incompatible']) {
      scenario(value);change('#match-confirm', true);change('#date-confirm', true);change('#findings-confirm', true);
      assert.equal($('[data-action="generate"]').disabled, true);
      assert.equal(window.document.querySelectorAll('.canvas').length, 2);
    }
  });
  check('All selected pages stay visible over the cap; reducing scope enables review', () => {
    scenario('limit');assert.match($('.selection-box').textContent, /28 \/ 24/);
    assert.equal($('[data-action="generate"]').disabled, true);
    for (const page of [23,24,25,26]) change(`[data-control="source"][data-side="current"][value="${page}"]`, false);
    change('#match-confirm', true);
    assert.equal($('[data-action="generate"]').disabled, false);
    change('[data-control="source"][data-side="baseline"][value="1"]', false);
    change('[data-control="source"][data-side="baseline"][value="2"]', false);
    change('#match-confirm', true);
    assert.equal($('[data-action="generate"]').disabled, true);
  });
  check('Failed and cancelled jobs never produce a successful medical fallback', () => {
    scenario('failure');click('[data-action="generate"]');flush();
    assert.match($('.ai-head').textContent, /生成失败/);
    assert.equal(window.document.querySelector('#item-text'), null);
    scenario('partial');click('[data-action="generate"]');click('[data-action="cancel-ai"]');flush();
    assert.match($('.ai-head').textContent, /待启动/);
    assert.equal(window.document.querySelector('#item-text'), null);
    click('[data-action="generate"]');
    change('[data-control="source"][data-side="current"][value="3"]', true);flush();
    assert.match($('.ai-head').textContent, /已过期/);
  });
  check('ECG calibration, reversed chronology, and every demo scenario render', () => {
    scenario('ecg');assert.match(text(), /振幅不可直接比较/);
    click('[data-action="generate"]');flush();
    assert.match($('.result-meta').textContent, /设备打印/);
    click('[data-action="next-item"]');assert.match($('#item-text').value, /增益不一致/);
    scenario('partial');click('[data-action="swap"]');change('#match-confirm', true);change('#date-confirm', true);
    assert.equal($('[data-action="generate"]').disabled, true);
    const values = Array.from($('#scenario').options, o => o.value);
    for (const value of values) { scenario(value);assert.ok(text().length > 30); }
  });
  console.log(`Completed ${groups} interaction groups. DOM checks do not verify visual rendering.`);
} finally {
  await window.happyDOM.close();
}
