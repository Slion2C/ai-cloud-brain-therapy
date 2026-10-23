#!/usr/bin/env node
// dicom-to-png.mjs — DICOM (CT) -> windowed 8-bit greyscale PNG, Node built-ins only for
// parsing and PNG encoding (node:zlib + hand-written CRC32 / IHDR / IDAT / IEND).
//
// Transfer syntaxes:
//   1.2.840.10008.1.2       Implicit VR Little Endian        native parser
//   1.2.840.10008.1.2.1     Explicit VR Little Endian        native parser
//   1.2.840.10008.1.2.2     Explicit VR Big Endian (retired) native parser
//   1.2.840.10008.1.2.4.90  JPEG 2000 Lossless               encapsulated; decoded with the locally
//   1.2.840.10008.1.2.4.91  JPEG 2000                        installed @cornerstonejs/codec-openjpeg@1.2.4
//                                                            (OpenJPEG WASM; tools/node_modules, pinned)
// Other compressed syntaxes (JPEG, JPEG-LS, RLE, deflate) are reported and skipped.
// CQ500 zips are all JPEG 2000 Lossless, hence the one dependency.
//
// Output PNGs contain pixels only (no text, no tEXt chunks). Images are displayed in
// radiological convention (patient left on image right, anterior at top), flipping
// if ImageOrientationPatient requires it.
//
// Usage:
//   node dicom-to-png.mjs info    <file|dir>                 print key tags (per series summary for dirs)
//   node dicom-to-png.mjs list    <seriesDir>                list slices sorted inferior->superior
//   node dicom-to-png.mjs export  <seriesDir> --slice N[,M] --window brain[,subdural,bone] --out <prefix>
//                                   writes <prefix>-<N>-<window>.png ; N = index in the sorted list
//   node dicom-to-png.mjs file    <dicomFile> --window brain --out <file.png>
//   node dicom-to-png.mjs montage <seriesDir> --window brain --out <file.png> [--tile 160] [--cols 8]
//                                   contact sheet (row-major, index 0 top-left) for slice selection

import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

export const WINDOWS = {
  brain: { width: 80, level: 40 },
  subdural: { width: 200, level: 80 },
  bone: { width: 2000, level: 500 },
  stroke: { width: 40, level: 40 },
};

const TS = {
  '1.2.840.10008.1.2': { name: 'Implicit VR Little Endian', explicit: false, little: true },
  '1.2.840.10008.1.2.1': { name: 'Explicit VR Little Endian', explicit: true, little: true },
  '1.2.840.10008.1.2.2': { name: 'Explicit VR Big Endian', explicit: true, little: false },
};
const TS_COMPRESSED_NAMES = {
  '1.2.840.10008.1.2.1.99': 'Deflated Explicit VR Little Endian',
  '1.2.840.10008.1.2.4.50': 'JPEG Baseline',
  '1.2.840.10008.1.2.4.51': 'JPEG Extended',
  '1.2.840.10008.1.2.4.57': 'JPEG Lossless',
  '1.2.840.10008.1.2.4.70': 'JPEG Lossless SV1',
  '1.2.840.10008.1.2.4.80': 'JPEG-LS Lossless',
  '1.2.840.10008.1.2.4.81': 'JPEG-LS Near-lossless',
  '1.2.840.10008.1.2.4.90': 'JPEG 2000 Lossless',
  '1.2.840.10008.1.2.4.91': 'JPEG 2000',
  '1.2.840.10008.1.2.5': 'RLE Lossless',
};

// Tags we care about (group<<16 | element) -> keyword
const TAGS = {
  0x00020010: 'TransferSyntaxUID',
  0x00080008: 'ImageType',
  0x00080060: 'Modality',
  0x00080070: 'Manufacturer',
  0x0008103e: 'SeriesDescription',
  0x00081030: 'StudyDescription',
  0x00100010: 'PatientName',
  0x00100020: 'PatientID',
  0x00180010: 'ContrastBolusAgent',
  0x00180050: 'SliceThickness',
  0x00180060: 'KVP',
  0x00181210: 'ConvolutionKernel',
  0x00200011: 'SeriesNumber',
  0x00200013: 'InstanceNumber',
  0x00200032: 'ImagePositionPatient',
  0x00200037: 'ImageOrientationPatient',
  0x00201041: 'SliceLocation',
  0x00280004: 'PhotometricInterpretation',
  0x00280010: 'Rows',
  0x00280011: 'Columns',
  0x00280030: 'PixelSpacing',
  0x00280100: 'BitsAllocated',
  0x00280101: 'BitsStored',
  0x00280103: 'PixelRepresentation',
  0x00280301: 'BurnedInAnnotation',
  0x00281050: 'WindowCenter',
  0x00281051: 'WindowWidth',
  0x00281052: 'RescaleIntercept',
  0x00281053: 'RescaleSlope',
  0x7fe00010: 'PixelData',
};
const US_TAGS = new Set(['Rows', 'Columns', 'BitsAllocated', 'BitsStored', 'PixelRepresentation']);
// VRs that use a 2-byte reserved field + 4-byte length in explicit VR
const LONG_VR = new Set(['OB', 'OD', 'OF', 'OL', 'OV', 'OW', 'SQ', 'SV', 'UC', 'UN', 'UR', 'UT', 'UV']);
const UNDEF = 0xffffffff;

class Reader {
  constructor(buf, little) { this.b = buf; this.little = little; }
  u16(o) { return this.little ? this.b.readUInt16LE(o) : this.b.readUInt16BE(o); }
  u32(o) { return this.little ? this.b.readUInt32LE(o) : this.b.readUInt32BE(o); }
}

// Skip an undefined-length sequence or item content starting at `off`; returns offset after delimiter.
function skipUndefined(buf, off, rd, explicit, isSeq) {
  while (off + 8 <= buf.length) {
    const g = rd.u16(off), e = rd.u16(off + 2);
    if (g === 0xfffe) {
      const len = rd.u32(off + 4);
      off += 8;
      if (e === 0xe0dd) return off;            // sequence delimiter
      if (e === 0xe00d) return off;            // item delimiter
      if (e === 0xe000) {                      // item
        if (len === UNDEF) off = skipUndefined(buf, off, rd, explicit, false);
        else off += len;
        continue;
      }
      throw new Error(`Unexpected FFFE,${e.toString(16)} at ${off - 8}`);
    }
    if (isSeq) throw new Error(`Non-item element inside sequence at ${off}`);
    off = readElement(buf, off, rd, explicit, null).next;
  }
  return off;
}

function readElement(buf, off, rd, explicit, out) {
  const g = rd.u16(off), e = rd.u16(off + 2);
  const tag = ((g << 16) | e) >>> 0;
  let vr = null, len, hdr;
  if (explicit && g !== 0xfffe) {
    vr = buf.toString('latin1', off + 4, off + 6);
    if (LONG_VR.has(vr)) { len = rd.u32(off + 8); hdr = 12; }
    else { len = rd.u16(off + 6); hdr = 8; }
  } else { len = rd.u32(off + 4); hdr = 8; }
  const start = off + hdr;
  if (len === UNDEF) {
    if (tag === 0x7fe00010) {                  // encapsulated pixel data
      if (out) out.PixelData = { encapsulated: true, offset: start };
      return { next: buf.length };
    }
    return { next: skipUndefined(buf, start, rd, explicit, true) };
  }
  if (out && TAGS[tag]) {
    const key = TAGS[tag];
    if (key === 'PixelData') out.PixelData = { encapsulated: false, offset: start, length: len, vr };
    else if (US_TAGS.has(key)) out[key] = rd.u16(start);
    else out[key] = buf.toString('latin1', start, start + len).replace(/[\0 ]+$/, '').trim();
  }
  return { next: start + len };
}

export function parseDicom(file) {
  const buf = fs.readFileSync(file);
  let off = 0;
  if (buf.length > 132 && buf.toString('latin1', 128, 132) === 'DICM') off = 132;
  const out = { file };
  const meta = new Reader(buf, true);
  // File meta group 0002 is always explicit VR little endian
  while (off + 8 <= buf.length && meta.u16(off) === 0x0002) {
    off = readElement(buf, off, meta, true, out).next;
  }
  const tsUid = out.TransferSyntaxUID || '1.2.840.10008.1.2';
  out.TransferSyntaxUID = tsUid;
  let ts = TS[tsUid];
  if (!ts) {
    out.compressed = true;
    out.TransferSyntaxName = TS_COMPRESSED_NAMES[tsUid] || 'unknown/compressed';
    // Deflate compresses the whole dataset; can't read tags without inflating. Report only.
    if (tsUid === '1.2.840.10008.1.2.1.99' || !TS_COMPRESSED_NAMES[tsUid]) return out;
    ts = { explicit: true, little: true }; // all encapsulated syntaxes use explicit VR LE datasets
  } else out.TransferSyntaxName = ts.name;
  const rd = new Reader(buf, ts.little);
  while (off + 8 <= buf.length) {
    const { next } = readElement(buf, off, rd, ts.explicit, out);
    if (out.PixelData) break;
    off = next;
  }
  if (out.PixelData?.encapsulated) {
    out.compressed = true;
    out.PixelData.fragments = readFragments(buf, out.PixelData.offset);
  }
  out._buf = buf;
  out._little = ts.little;
  return out;
}

// Encapsulated pixel data: item 0 = basic offset table, then fragments until FFFE,E0DD.
// Single-frame CT: concatenate all fragments into one codestream.
function readFragments(buf, off) {
  const frags = [];
  let first = true;
  while (off + 8 <= buf.length) {
    const g = buf.readUInt16LE(off), e = buf.readUInt16LE(off + 2), len = buf.readUInt32LE(off + 4);
    off += 8;
    if (g !== 0xfffe || e === 0xe0dd) break;
    if (e === 0xe000) { if (!first) frags.push(buf.subarray(off, off + len)); first = false; off += len; }
  }
  return frags;
}

// ---- JPEG 2000 decoder (lazy; loaded once by initCodecs()) ----
const J2K_TS = new Set(['1.2.840.10008.1.2.4.90', '1.2.840.10008.1.2.4.91']);
let j2kModule = null;
export async function initCodecs() {
  if (j2kModule) return;
  const { createRequire } = await import('node:module');
  const require = createRequire(import.meta.url);
  const factory = require('@cornerstonejs/codec-openjpeg/decodewasmjs');
  // Emscripten module: route OpenJPEG's [INFO] chatter away from stdout; keep real errors on stderr.
  j2kModule = await factory({ print: () => {}, printErr: (m) => { if (!/^\[INFO\]/.test(m)) console.error(m); } });
}
function decodeJ2K(d) {
  if (!j2kModule) throw new Error('JPEG 2000 decoder not initialised (call initCodecs())');
  const code = Buffer.concat(d.PixelData.fragments);
  const dec = new j2kModule.J2KDecoder();
  try {
    const enc = dec.getEncodedBuffer(code.length);
    enc.set(code);
    dec.decode();
    const fi = dec.getFrameInfo();
    if (fi.width !== d.Columns || fi.height !== d.Rows || fi.componentCount !== 1) {
      throw new Error(`J2K frame ${fi.width}x${fi.height}x${fi.componentCount} != DICOM ${d.Columns}x${d.Rows}`);
    }
    const out = dec.getDecodedBuffer();                 // view into WASM heap: copy before delete
    const bytes = new Uint8Array(out.length); bytes.set(out);
    return { bytes, bitsPerSample: fi.bitsPerSample, isSigned: fi.isSigned };
  } finally { dec.delete(); }
}

const nums = (s) => (s ? s.split('\\').map(Number) : null);

// Returns Float32Array of Hounsfield units (after rescale), plus dims.
export function getHU(d) {
  if (d.compressed && !J2K_TS.has(d.TransferSyntaxUID)) throw new Error(`Compressed pixel data (${d.TransferSyntaxUID} ${d.TransferSyntaxName}) not supported`);
  if (!d.PixelData) throw new Error('No PixelData');
  const rows = d.Rows, cols = d.Columns, n = rows * cols;
  const bits = d.BitsAllocated, stored = d.BitsStored || bits, signed = d.PixelRepresentation === 1;
  const slope = d.RescaleSlope !== undefined && d.RescaleSlope !== '' ? Number(d.RescaleSlope) : 1;
  const icpt = d.RescaleIntercept !== undefined && d.RescaleIntercept !== '' ? Number(d.RescaleIntercept) : 0;
  const hu = new Float32Array(n);
  let b = d._buf, o = d.PixelData.offset, little = d._little;
  if (d.compressed) {
    const j = decodeJ2K(d);
    b = Buffer.from(j.bytes.buffer, j.bytes.byteOffset, j.bytes.length); o = 0; little = true;
    if (b.length < n * (bits / 8)) throw new Error(`decoded ${b.length} bytes < expected ${n * (bits / 8)}`);
  }
  if (bits === 16) {
    const mask = stored < 16 ? (1 << stored) - 1 : 0xffff;
    const signBit = 1 << (stored - 1);
    for (let i = 0; i < n; i++) {
      let v = little ? b.readUInt16LE(o + 2 * i) : b.readUInt16BE(o + 2 * i);
      v &= mask;
      if (signed && (v & signBit)) v -= 1 << stored;
      hu[i] = v * slope + icpt;
    }
  } else if (bits === 8) {
    for (let i = 0; i < n; i++) { let v = b[o + i]; if (signed && v > 127) v -= 256; hu[i] = v * slope + icpt; }
  } else throw new Error(`BitsAllocated ${bits} not supported`);
  return { hu, rows, cols, slope, icpt };
}

// Decide flips so display is radiological: image right = patient left (+x in LPS), image down = posterior (+y).
export function orientation(d) {
  const iop = nums(d.ImageOrientationPatient);
  if (!iop || iop.length !== 6) return { flipH: false, flipV: false, note: 'no ImageOrientationPatient; displayed as stored' };
  const [rx, ry, rz, cx, cy, cz] = iop;
  const flipH = rx < 0, flipV = cy < 0;
  const axial = Math.abs(rz) < 0.5 && Math.abs(cz) < 0.5;
  const tilt = (Math.acos(Math.min(1, Math.abs(cy))) * 180) / Math.PI;
  const note = `IOP=[${iop.map((v) => +v.toFixed(3)).join(',')}] ${axial ? 'axial' : 'NON-AXIAL'}; ` +
    `columns increase toward patient ${rx >= 0 ? 'LEFT' : 'RIGHT'}, rows toward ${cy >= 0 ? 'POSTERIOR' : 'ANTERIOR'}` +
    `${tilt > 0.5 ? `; gantry tilt ~${tilt.toFixed(1)} deg` : ''}` +
    `${flipH || flipV ? `; flipped ${flipH ? 'H' : ''}${flipV ? 'V' : ''} for radiological display` : '; no flip needed (radiological)'}`;
  return { flipH, flipV, note };
}

export function windowTo8bit({ hu, rows, cols }, win, { flipH = false, flipV = false, invert = false } = {}) {
  const lo = win.level - win.width / 2, scale = 255 / win.width;
  const px = new Uint8Array(rows * cols);
  for (let y = 0; y < rows; y++) {
    const sy = flipV ? rows - 1 - y : y;
    for (let x = 0; x < cols; x++) {
      const sx = flipH ? cols - 1 - x : x;
      let v = Math.round((hu[sy * cols + sx] - lo) * scale);
      v = v < 0 ? 0 : v > 255 ? 255 : v;
      px[y * cols + x] = invert ? 255 - v : v;
    }
  }
  return px;
}

// ---- Minimal PNG encoder (8-bit greyscale, colour type 0) ----
const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; t[n] = c >>> 0; }
  return t;
})();
function crc32(buf) { let c = 0xffffffff; for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; }
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type, 'latin1'), data]);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}
export function encodePNG(px, width, height) {
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0); ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; ihdr[9] = 0; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0; // depth 8, greyscale, deflate, filter 0, no interlace
  const raw = Buffer.alloc((width + 1) * height);
  for (let y = 0; y < height; y++) { raw[y * (width + 1)] = 0; Buffer.from(px.buffer, px.byteOffset + y * width, width).copy(raw, y * (width + 1) + 1); }
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0)),
  ]);
}

// ---- Series helpers ----
export function loadSeries(dir) {
  const files = fs.readdirSync(dir).map((f) => path.join(dir, f)).filter((f) => fs.statSync(f).isFile());
  const slices = [];
  for (const f of files) {
    try { const d = parseDicom(f); if (d.PixelData || d.compressed) slices.push(d); } catch (e) { console.error(`skip ${f}: ${e.message}`); }
  }
  const z = (d) => { const p = nums(d.ImagePositionPatient); return p ? p[2] : Number(d.SliceLocation ?? d.InstanceNumber ?? 0); };
  slices.sort((a, b) => z(a) - z(b)); // inferior -> superior
  slices.forEach((d, i) => { d.index = i; d.z = z(d); });
  return slices;
}

function tagSummary(d) {
  const present = (v) => (v === undefined ? 'absent' : v === '' ? 'present-empty' : 'present-nonempty');
  return {
    TransferSyntax: `${d.TransferSyntaxUID} (${d.TransferSyntaxName})`,
    compressed: !!d.compressed,
    Modality: d.Modality, SeriesDescription: d.SeriesDescription, ImageType: d.ImageType,
    SliceThickness: d.SliceThickness, ConvolutionKernel: d.ConvolutionKernel, ContrastBolusAgent: d.ContrastBolusAgent,
    Manufacturer: d.Manufacturer, Rows: d.Rows, Columns: d.Columns, PixelSpacing: d.PixelSpacing,
    BitsAllocated: d.BitsAllocated, BitsStored: d.BitsStored, PixelRepresentation: d.PixelRepresentation,
    RescaleSlope: d.RescaleSlope, RescaleIntercept: d.RescaleIntercept, Photometric: d.PhotometricInterpretation,
    BurnedInAnnotation: d.BurnedInAnnotation ?? 'absent',
    PatientName: present(d.PatientName), PatientID: present(d.PatientID),
    PatientNameValue_ifAnonymisedToken: d.PatientName && /^CQ500/i.test(d.PatientName) ? d.PatientName : undefined,
  };
}

function parseArgs(argv) {
  const a = { _: [] };
  for (let i = 0; i < argv.length; i++) {
    if (argv[i].startsWith('--')) a[argv[i].slice(2)] = argv[i + 1] && !argv[i + 1].startsWith('--') ? argv[++i] : true;
    else a._.push(argv[i]);
  }
  return a;
}
const winList = (s) => String(s || 'brain').split(',').map((w) => { if (!WINDOWS[w]) throw new Error(`unknown window ${w}`); return [w, WINDOWS[w]]; });

function writeSlice(d, wname, win, outFile) {
  const img = getHU(d);
  const o = orientation(d);
  const px = windowTo8bit(img, win, o);
  if (d.PhotometricInterpretation === 'MONOCHROME1') for (let i = 0; i < px.length; i++) px[i] = 255 - px[i];
  fs.mkdirSync(path.dirname(outFile), { recursive: true });
  fs.writeFileSync(outFile, encodePNG(px, img.cols, img.rows));
  console.log(`wrote ${outFile}  [${img.cols}x${img.rows}, ${wname} W${win.width}/L${win.level}, slope=${img.slope} icpt=${img.icpt}, z=${d.z}, ${o.note}]`);
}

function montage(slices, win, outFile, tile = 160, cols = 8) {
  const usable = slices.filter((d) => !d.compressed || J2K_TS.has(d.TransferSyntaxUID));
  const rowsN = Math.ceil(usable.length / cols);
  const W = cols * tile, H = rowsN * tile, out = new Uint8Array(W * H);
  usable.forEach((d, k) => {
    const img = getHU(d), o = orientation(d), px = windowTo8bit(img, win, o);
    const ox = (k % cols) * tile, oy = Math.floor(k / cols) * tile;
    for (let y = 0; y < tile; y++) for (let x = 0; x < tile; x++) {
      const sx = Math.floor((x * img.cols) / tile), sy = Math.floor((y * img.rows) / tile);
      out[(oy + y) * W + ox + x] = px[sy * img.cols + sx];
    }
    // 1-px separator lines between tiles (no text)
    for (let i = 0; i < tile; i++) { out[(oy + i) * W + ox] = 128; out[oy * W + ox + i] = 128; }
  });
  fs.writeFileSync(outFile, encodePNG(out, W, H));
  console.log(`montage ${outFile}: ${usable.length} slices, ${cols} per row, index 0 = top-left (inferior)`);
}

async function main() {
  const a = parseArgs(process.argv.slice(2));
  await initCodecs();
  const [cmd, target] = a._;
  if (!cmd || !target) { console.log(fs.readFileSync(fileURLToPath(import.meta.url)).toString().split('\n').slice(1, 22).join('\n')); process.exit(1); }
  if (cmd === 'info') {
    if (fs.statSync(target).isDirectory()) {
      const s = loadSeries(target);
      console.log(JSON.stringify({ dir: target, slices: s.length, zRange: [s[0]?.z, s.at(-1)?.z],
        compressedSlices: s.filter((d) => d.compressed).length, undecodableSlices: s.filter((d) => d.compressed && !J2K_TS.has(d.TransferSyntaxUID)).length, orientation: s[0] && orientation(s[0]).note, first: s[0] && tagSummary(s[0]) }, null, 2));
    } else { const d = parseDicom(target); console.log(JSON.stringify({ ...tagSummary(d), orientation: orientation(d).note }, null, 2)); }
  } else if (cmd === 'list') {
    for (const d of loadSeries(target)) console.log(`${String(d.index).padStart(3)}  z=${d.z.toFixed(1).padStart(7)}  inst=${d.InstanceNumber}  ${path.basename(d.file)}${d.compressed ? '  COMPRESSED ' + d.TransferSyntaxUID : ''}`);
  } else if (cmd === 'export') {
    const s = loadSeries(target);
    const idx = String(a.slice).split(',').map(Number);
    for (const i of idx) {
      const d = s[i]; if (!d) throw new Error(`slice ${i} out of range (0..${s.length - 1})`);
      if (d.compressed && !J2K_TS.has(d.TransferSyntaxUID)) { console.error(`slice ${i}: compressed transfer syntax ${d.TransferSyntaxUID} (${d.TransferSyntaxName}); skipped`); continue; }
      for (const [w, win] of winList(a.window)) writeSlice(d, w, win, `${a.out}-${i}-${w}.png`);
    }
  } else if (cmd === 'file') {
    const d = parseDicom(target); d.z = nums(d.ImagePositionPatient)?.[2];
    if (d.compressed && !J2K_TS.has(d.TransferSyntaxUID)) { console.error(`compressed transfer syntax ${d.TransferSyntaxUID} (${d.TransferSyntaxName})`); process.exit(2); }
    const [[w, win]] = winList(a.window); writeSlice(d, w, win, a.out);
  } else if (cmd === 'montage') {
    const [[, win]] = winList(a.window);
    montage(loadSeries(target), win, a.out, Number(a.tile || 160), Number(a.cols || 8));
  } else { console.error(`unknown command ${cmd}`); process.exit(1); }
}

if (process.argv[1] && path.resolve(process.argv[1]) === path.resolve(fileURLToPath(import.meta.url))) {
  main().catch((e) => { console.error(e.message); process.exit(1); });
}
