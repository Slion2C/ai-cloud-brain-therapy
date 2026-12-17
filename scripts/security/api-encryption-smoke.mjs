#!/usr/bin/env node
/**
 * AES-256-GCM encrypted API envelope smoke / verification script.
 *
 * Wire format matches ApiCryptoService (Java): Base64(12-byte IV || ciphertext || 16-byte GCM tag),
 * key = SHA-256(API_ENCRYPTION_SECRET). Responses include X-Content-MD5 for integrity verification.
 *
 * Usage:
 *   node scripts/security/api-encryption-smoke.mjs --self-test
 *   API_BASE=http://localhost:8080 API_ENCRYPTION_SECRET=... \
 *     node scripts/security/api-encryption-smoke.mjs /api/patient/login '{"username":"u","password":"p"}'
 */
import crypto from 'node:crypto';

const HEADER = 'X-Api-Encrypted';
const ALGORITHM = 'AES-GCM';
const INTEGRITY_HEADER = 'X-Content-MD5';

function deriveKey(secret) {
  if (!secret || !secret.trim()) throw new Error('API_ENCRYPTION_SECRET is required');
  return crypto.createHash('sha256').update(secret, 'utf8').digest();
}

function encryptPayload(secret, plaintext) {
  const key = deriveKey(secret);
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const ciphertext = Buffer.concat([cipher.update(plaintext, 'utf8'), cipher.final()]);
  const tag = cipher.getAuthTag();
  return Buffer.concat([iv, ciphertext, tag]).toString('base64');
}

function decryptPayload(secret, encoded) {
  const key = deriveKey(secret);
  const all = Buffer.from(encoded.trim(), 'base64');
  if (all.length <= 28) throw new Error('encrypted payload is too short');
  const iv = all.subarray(0, 12);
  const tag = all.subarray(all.length - 16);
  const ciphertext = all.subarray(12, all.length - 16);
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAuthTag(tag);
  return Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString('utf8');
}

function md5Hex(text) {
  return crypto.createHash('md5').update(text, 'utf8').digest('hex');
}

function selfTest() {
  const secret = 'self-test-api-secret';
  const plain = '{"username":"patient001","password":"S3cret!"}';
  const encrypted = encryptPayload(secret, plain);
  if (decryptPayload(secret, encrypted) !== plain) throw new Error('roundtrip failed');
  let tamperRejected = false;
  try {
    decryptPayload(secret, encrypted.slice(0, -4) + 'AAAA');
  } catch {
    tamperRejected = true;
  }
  if (!tamperRejected) throw new Error('tampered ciphertext was accepted');
  const digest = md5Hex(plain);
  if (digest !== 'ba8f258d953be7600ace53f019ee5b88') {
    throw new Error('md5 mismatch');
  }
  console.log(JSON.stringify({ selfTest: 'ok', tamperRejected, md5: digest }));
}

async function sendEncryptedRequest(baseUrl, secret, path, plaintextBody) {
  const encryptedRequest = encryptPayload(secret, plaintextBody);
  const response = await fetch(`${baseUrl.replace(/\/$/, '')}${path}`, {
    method: 'POST',
    headers: {
      'Content-Type': 'text/plain;charset=UTF-8',
      Accept: 'text/plain',
      [HEADER]: ALGORITHM,
    },
    body: encryptedRequest,
  });
  const responseText = await response.text();
  if (response.headers.get(HEADER) !== ALGORITHM) {
    throw new Error(`response is not encrypted (status=${response.status}): ${responseText.slice(0, 200)}`);
  }
  const plaintextResponse = decryptPayload(secret, responseText);
  const expectedMd5 = response.headers.get(INTEGRITY_HEADER);
  const actualMd5 = md5Hex(plaintextResponse);
  if (!expectedMd5 || expectedMd5.toLowerCase() !== actualMd5) {
    throw new Error(`${INTEGRITY_HEADER} mismatch: expected=${expectedMd5} actual=${actualMd5}`);
  }
  console.log(JSON.stringify({
    status: response.status,
    encryptedRequest: true,
    encryptedResponse: true,
    integrityVerified: true,
    response: plaintextResponse,
  }, null, 2));
  return { status: response.status, plaintextResponse };
}

const args = process.argv.slice(2);
if (args.includes('--self-test')) {
  selfTest();
} else {
  const secret = process.env.API_ENCRYPTION_SECRET;
  const baseUrl = process.env.API_BASE || 'http://localhost:8080';
  const path = args[0] || '/api/patient/login';
  const body = args[1] || '{}';
  if (!secret) {
    console.error('Set API_ENCRYPTION_SECRET (same value as auth-service API_ENCRYPTION_SECRET)');
    process.exit(1);
  }
  sendEncryptedRequest(baseUrl, secret, path, body).catch((error) => {
    console.error(error.message);
    process.exit(1);
  });
}

export { encryptPayload, decryptPayload, md5Hex };
