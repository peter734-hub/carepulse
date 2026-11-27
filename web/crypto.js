/**
 * CarePulse Web E2EE Crypto Manager
 * Byte-for-byte compatible with Android E2eeCryptoManager.kt:
 * - Master Key: 32 random bytes (AES-256)
 * - Payload encryption: 12-byte random IV + AES-256-GCM (128-bit tag) -> Base64(iv || ciphertext)
 * - Key wrapping: PBKDF2-HMAC-SHA256 (100,000 iterations, 16-byte salt, 256-bit) + AES-256-GCM
 */

const PBKDF2_ITERATIONS = 100000;
const GCM_IV_LENGTH = 12;

export function bytesToBase64(bytes) {
  let binary = "";
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunkSize));
  }
  return btoa(binary);
}

export function base64ToBytes(base64) {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

export function generateRandomMasterKey() {
  const key = new Uint8Array(32);
  crypto.getRandomValues(key);
  return key;
}

export function generateSalt() {
  const salt = new Uint8Array(16);
  crypto.getRandomValues(salt);
  return salt;
}

export function generateRecoveryCode() {
  const arr = new Uint32Array(2);
  crypto.getRandomValues(arr);
  const part1 = String(1000 + (arr[0] % 9000));
  const part2 = String(1000 + (arr[1] % 9000));
  return `CP-${part1}-${part2}`;
}

async function importAesKey(rawBytes, usages) {
  return crypto.subtle.importKey(
    "raw",
    rawBytes,
    { name: "AES-GCM", length: 256 },
    false,
    usages
  );
}

async function deriveWrappingKey(secret, saltBytes) {
  const enc = new TextEncoder();
  const baseKey = await crypto.subtle.importKey(
    "raw",
    enc.encode(secret.trim()),
    "PBKDF2",
    false,
    ["deriveKey"]
  );
  return crypto.subtle.deriveKey(
    {
      name: "PBKDF2",
      salt: saltBytes,
      iterations: PBKDF2_ITERATIONS,
      hash: "SHA-256"
    },
    baseKey,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"]
  );
}

export async function encryptText(plainText, masterKeyBytes) {
  const iv = new Uint8Array(GCM_IV_LENGTH);
  crypto.getRandomValues(iv);
  const key = await importAesKey(masterKeyBytes, ["encrypt"]);
  const plainBytes = new TextEncoder().encode(plainText);
  const cipherBuffer = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, tagLength: 128 },
    key,
    plainBytes
  );
  const cipherBytes = new Uint8Array(cipherBuffer);
  const combined = new Uint8Array(iv.length + cipherBytes.length);
  combined.set(iv, 0);
  combined.set(cipherBytes, iv.length);
  return bytesToBase64(combined);
}

export async function decryptText(encodedPayload, masterKeyBytes) {
  try {
    const combined = base64ToBytes(encodedPayload);
    if (combined.length <= GCM_IV_LENGTH) return null;
    const iv = combined.subarray(0, GCM_IV_LENGTH);
    const cipherBytes = combined.subarray(GCM_IV_LENGTH);
    const key = await importAesKey(masterKeyBytes, ["decrypt"]);
    const plainBuffer = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv, tagLength: 128 },
      key,
      cipherBytes
    );
    return new TextDecoder().decode(plainBuffer);
  } catch {
    return null;
  }
}

export async function wrapMasterKeyWithSecret(masterKeyBytes, secret, saltBytes) {
  const wrappingKey = await deriveWrappingKey(secret, saltBytes);
  const iv = new Uint8Array(GCM_IV_LENGTH);
  crypto.getRandomValues(iv);
  const wrappedBuffer = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, tagLength: 128 },
    wrappingKey,
    masterKeyBytes
  );
  const wrappedBytes = new Uint8Array(wrappedBuffer);
  const combined = new Uint8Array(iv.length + wrappedBytes.length);
  combined.set(iv, 0);
  combined.set(wrappedBytes, iv.length);
  return bytesToBase64(combined);
}

export async function unwrapMasterKeyWithSecret(wrappedBase64, secret, saltBytes) {
  try {
    const combined = base64ToBytes(wrappedBase64);
    if (combined.length <= GCM_IV_LENGTH) return null;
    const iv = combined.subarray(0, GCM_IV_LENGTH);
    const wrappedBytes = combined.subarray(GCM_IV_LENGTH);
    const wrappingKey = await deriveWrappingKey(secret, saltBytes);
    const rawBuffer = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv, tagLength: 128 },
      wrappingKey,
      wrappedBytes
    );
    const masterKey = new Uint8Array(rawBuffer);
    return masterKey.length === 32 ? masterKey : null;
  } catch {
    return null;
  }
}

// Session-scoped convenience cache in sessionStorage (cleared when tab/browser closes)
const SESSION_KEY_PREFIX = "carepulse_session_mk_";
const SESSION_REC_PREFIX = "carepulse_session_rec_";

export function cacheSessionMasterKey(uid, masterKeyBytes, recoveryCode = null) {
  try {
    sessionStorage.setItem(SESSION_KEY_PREFIX + uid, bytesToBase64(masterKeyBytes));
    if (recoveryCode) {
      sessionStorage.setItem(SESSION_REC_PREFIX + uid, recoveryCode);
    }
  } catch {
    // Ignore storage quota / private mode failures
  }
}

export function loadSessionMasterKey(uid) {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY_PREFIX + uid);
    if (!raw) return null;
    const bytes = base64ToBytes(raw);
    return bytes.length === 32 ? bytes : null;
  } catch {
    return null;
  }
}

export function loadSessionRecoveryCode(uid) {
  try {
    return sessionStorage.getItem(SESSION_REC_PREFIX + uid);
  } catch {
    return null;
  }
}

export function clearSessionVault(uid) {
  try {
    if (uid) {
      sessionStorage.removeItem(SESSION_KEY_PREFIX + uid);
      sessionStorage.removeItem(SESSION_REC_PREFIX + uid);
    }
  } catch {
    // Ignore
  }
}
