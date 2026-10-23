/**
 * Renders a PTB-XL 500 Hz record (WFDB format 16) as a standard 12-lead ECG image:
 * 3×4 layout of 2.5 s per lead plus a 10 s lead II rhythm strip, 25 mm/s, 10 mm/mV, with a calibration pulse.
 * The image carries no patient data: only lead names, speed and gain.
 *
 * Usage: node tools/render-ecg.mjs assets/ptbxl/records500/00000/00057_hr out/ecg-00057.png
 * Needs Google Chrome (headless screenshot of an SVG page).
 */
import { readFileSync, writeFileSync, mkdirSync, rmSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { dirname, resolve } from 'node:path'
import { tmpdir } from 'node:os'
import { pathToFileURL } from 'node:url'

const CHROME = process.env.CHROME ?? 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PX = 6 // pixels per millimetre

export function readRecord(base) {
  const hea = readFileSync(`${base}.hea`, 'utf8').trim().split(/\r?\n/)
  const [, nSig, fs, nSamp] = hea[0].split(/\s+/).map(Number)
  const sigs = hea.slice(1, 1 + nSig).map(l => {
    const p = l.split(/\s+/)
    if (p[1] !== '16') throw new Error(`只支持 format 16：${p[1]}`)
    return { gain: parseFloat(p[2]), baseline: Number(p[4] ?? 0), name: p[8] }
  })
  const buf = readFileSync(`${base}.dat`)
  const leads = {}
  sigs.forEach((s, j) => {
    const a = new Float32Array(nSamp)
    for (let i = 0; i < nSamp; i++) a[i] = (buf.readInt16LE((i * nSig + j) * 2) - s.baseline) / s.gain
    leads[s.name.toUpperCase()] = a
  })
  return { fs, nSamp, leads }
}

/** Baseline of one drawn segment: a single constant (the median), so ST-segment shape is untouched. */
function median(a, from, to) {
  const v = Array.from(a.subarray(from, to)).sort((x, y) => x - y)
  return v[Math.floor(v.length / 2)] ?? 0
}

export function svg(rec) {
  const mm = v => v * PX
  const W = 250 + 20, rowH = 32, rows = 4, H = rows * rowH + 12 // mm
  const layout = [['I', 'AVR', 'V1', 'V4'], ['II', 'AVL', 'V2', 'V5'], ['III', 'AVF', 'V3', 'V6']]
  const label = { AVR: 'aVR', AVL: 'aVL', AVF: 'aVF' }
  const parts = []
  // grid
  for (let x = 0; x <= W; x++) parts.push(`<line x1="${mm(x)}" y1="0" x2="${mm(x)}" y2="${mm(H)}" stroke="${x % 5 ? '#f6c9c9' : '#e88f8f'}" stroke-width="${x % 5 ? 0.6 : 1.1}"/>`)
  for (let y = 0; y <= H; y++) parts.push(`<line x1="0" y1="${mm(y)}" x2="${mm(W)}" y2="${mm(y)}" stroke="${y % 5 ? '#f6c9c9' : '#e88f8f'}" stroke-width="${y % 5 ? 0.6 : 1.1}"/>`)
  const x0 = 12 // mm, after calibration pulse
  const trace = (a, from, to, ox, oy) => {
    // Some records end with a short offset jump; the last 0.12 s is left blank rather than drawn.
    to = Math.min(to, rec.nSamp - Math.round(rec.fs * 0.12))
    const pts = [], base = median(a, from, to)
    for (let i = from; i < to; i++) pts.push(`${(mm(ox + (i - from) / rec.fs * 25)).toFixed(1)},${(mm(oy - (a[i] - base) * 10)).toFixed(1)}`)
    return `<polyline fill="none" stroke="#111" stroke-width="1.6" stroke-linejoin="round" points="${pts.join(' ')}"/>`
  }
  const cal = oy => `<polyline fill="none" stroke="#111" stroke-width="1.6" points="${mm(3)},${mm(oy)} ${mm(5)},${mm(oy)} ${mm(5)},${mm(oy - 10)} ${mm(10)},${mm(oy - 10)} ${mm(10)},${mm(oy)} ${mm(11)},${mm(oy)}"/>`
  const seg = Math.round(rec.fs * 2.5)
  const clean = rec.leads
  // Lead name on a white tag so a tall QRS cannot hide it.
  const tag = (x, y, text) => `<rect x="${mm(x)}" y="${mm(y - 3.4)}" width="${mm(text.length * 2.4 + 1.2)}" height="${mm(4.4)}" fill="#fff" fill-opacity="0.85"/><text x="${mm(x + 0.6)}" y="${mm(y)}" font-family="Arial" font-size="${mm(3.6)}" fill="#111">${text}</text>`
  layout.forEach((row, r) => {
    const oy = 6 + rowH * r + rowH / 2 + 4
    parts.push(cal(oy))
    row.forEach((lead, c) => {
      const ox = x0 + c * 62.5
      parts.push(trace(clean[lead], c * seg, (c + 1) * seg, ox, oy))
      parts.push(tag(ox + 1, oy - 11, label[lead] ?? lead))
      if (c) parts.push(`<line x1="${mm(ox)}" y1="${mm(oy - 3)}" x2="${mm(ox)}" y2="${mm(oy + 3)}" stroke="#111" stroke-width="1.6"/>`)
    })
  })
  const oyR = 6 + rowH * 3 + rowH / 2 + 4
  parts.push(cal(oyR), trace(clean.II, 0, Math.min(rec.nSamp, rec.fs * 10), x0, oyR))
  parts.push(tag(x0 + 1, oyR - 11, 'II'))
  parts.push(`<text x="${mm(W - 2)}" y="${mm(H - 2)}" text-anchor="end" font-family="Arial" font-size="${mm(3.2)}" fill="#333">25 mm/s   10 mm/mV</text>`)
  return { w: mm(W), h: mm(H), body: `<svg xmlns="http://www.w3.org/2000/svg" width="${mm(W)}" height="${mm(H)}" viewBox="0 0 ${mm(W)} ${mm(H)}"><rect width="100%" height="100%" fill="#fff"/>${parts.join('')}</svg>` }
}

export function render(base, out) {
  const s = svg(readRecord(base))
  const dir = `${tmpdir()}/ecg-render-${process.pid}`
  mkdirSync(dir, { recursive: true })
  const html = `${dir}/page.html`
  writeFileSync(html, `<!doctype html><html><body style="margin:0">${s.body}</body></html>`)
  mkdirSync(dirname(resolve(out)), { recursive: true })
  execFileSync(CHROME, ['--headless=new', '--hide-scrollbars', '--no-first-run', `--user-data-dir=${dir}/profile`, `--window-size=${s.w},${s.h}`, `--screenshot=${resolve(out)}`, pathToFileURL(html).href], { stdio: 'ignore' })
  rmSync(dir, { recursive: true, force: true })
  return { width: s.w, height: s.h }
}

if (process.argv[1] && resolve(process.argv[1]).endsWith('render-ecg.mjs')) {
  const [base, out] = process.argv.slice(2)
  if (!base || !out) { console.log('用法：node tools/render-ecg.mjs <记录路径不含扩展名> <输出.png>'); process.exit(1) }
  console.log(render(base, out))
}
