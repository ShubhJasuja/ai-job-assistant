const MAGIC = new TextEncoder().encode('PATHWISE-ACCOUNT-EXPORT\n');
const ITERATIONS = 600_000;
const MAX_FILE_BYTES = 100_000_000;
const HEADER_MAX_BYTES = 512;
export const MAX_ENCRYPTED_ARCHIVE_BYTES = MAX_FILE_BYTES + MAGIC.length + 4 + HEADER_MAX_BYTES + 16;

function bytesToHex(bytes) {
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
}

function hexToBytes(value, expectedLength) {
  if (typeof value !== 'string' || !new RegExp(`^[a-f0-9]{${expectedLength * 2}}$`).test(value)) {
    throw new Error('The encrypted archive header is invalid.');
  }
  return Uint8Array.from(value.match(/.{2}/g), (byte) => Number.parseInt(byte, 16));
}

function validatePassphrase(passphrase) {
  if (typeof passphrase !== 'string') {
    throw new Error('Provide an export passphrase.');
  }
  const length = Array.from(passphrase).length;
  if (length < 12 || length > 1024) {
    throw new Error('Use a passphrase between 12 and 1,024 characters.');
  }
}

function asBytes(value, maximum = MAX_FILE_BYTES) {
  if (!(value instanceof Uint8Array) || value.byteLength === 0 || value.byteLength > maximum) {
    throw new Error('The account archive is empty or exceeds the 100 MB browser encryption limit.');
  }
  return value;
}

async function deriveKey(passphrase, salt, cryptoProvider) {
  const material = await cryptoProvider.subtle.importKey(
    'raw',
    new TextEncoder().encode(passphrase),
    'PBKDF2',
    false,
    ['deriveKey'],
  );
  return cryptoProvider.subtle.deriveKey(
    { name: 'PBKDF2', hash: 'SHA-256', salt, iterations: ITERATIONS },
    material,
    { name: 'AES-GCM', length: 256 },
    false,
    ['encrypt', 'decrypt'],
  );
}

function concat(first, second) {
  const result = new Uint8Array(first.length + second.length);
  result.set(first);
  result.set(second, first.length);
  return result;
}

export async function encryptAccountArchive(archive, passphrase, cryptoProvider = globalThis.crypto) {
  validatePassphrase(passphrase);
  const plaintext = asBytes(archive);
  if (!cryptoProvider?.subtle || !cryptoProvider.getRandomValues) {
    throw new Error('Secure browser encryption is unavailable. Use a current browser over HTTPS and retry.');
  }

  const salt = cryptoProvider.getRandomValues(new Uint8Array(16));
  const iv = cryptoProvider.getRandomValues(new Uint8Array(12));
  const header = new TextEncoder().encode(JSON.stringify({
    version: 1,
    kdf: 'PBKDF2-SHA-256',
    iterations: ITERATIONS,
    cipher: 'AES-256-GCM',
    salt: bytesToHex(salt),
    iv: bytesToHex(iv),
  }));
  const prefix = new Uint8Array(MAGIC.length + 4 + header.length);
  prefix.set(MAGIC);
  new DataView(prefix.buffer).setUint32(MAGIC.length, header.length, false);
  prefix.set(header, MAGIC.length + 4);

  const key = await deriveKey(passphrase, salt, cryptoProvider);
  const ciphertext = new Uint8Array(await cryptoProvider.subtle.encrypt(
    { name: 'AES-GCM', iv, additionalData: prefix, tagLength: 128 },
    key,
    plaintext,
  ));
  return concat(prefix, ciphertext);
}

export async function decryptAccountArchive(encrypted, passphrase, cryptoProvider = globalThis.crypto) {
  validatePassphrase(passphrase);
  const bytes = asBytes(encrypted, MAX_ENCRYPTED_ARCHIVE_BYTES);
  if (!cryptoProvider?.subtle || bytes.length < MAGIC.length + 4 + 16) {
    throw new Error('This is not a supported encrypted Pathwise account archive.');
  }
  for (let index = 0; index < MAGIC.length; index += 1) {
    if (bytes[index] !== MAGIC[index]) {
      throw new Error('This is not a supported encrypted Pathwise account archive.');
    }
  }

  const headerLength = new DataView(bytes.buffer, bytes.byteOffset + MAGIC.length, 4)
    .getUint32(0, false);
  const prefixLength = MAGIC.length + 4 + headerLength;
  if (headerLength < 2 || headerLength > HEADER_MAX_BYTES || prefixLength + 16 > bytes.length) {
    throw new Error('The encrypted archive header is invalid.');
  }

  let header;
  try {
    header = JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(bytes.subarray(MAGIC.length + 4, prefixLength)));
  } catch {
    throw new Error('The encrypted archive header is invalid.');
  }
  if (header?.version !== 1 || header?.kdf !== 'PBKDF2-SHA-256'
      || header?.iterations !== ITERATIONS || header?.cipher !== 'AES-256-GCM') {
    throw new Error('This encrypted archive uses an unsupported format.');
  }
  const salt = hexToBytes(header.salt, 16);
  const iv = hexToBytes(header.iv, 12);
  const key = await deriveKey(passphrase, salt, cryptoProvider);
  let plaintext;
  try {
    plaintext = new Uint8Array(await cryptoProvider.subtle.decrypt(
      { name: 'AES-GCM', iv, additionalData: bytes.subarray(0, prefixLength), tagLength: 128 },
      key,
      bytes.subarray(prefixLength),
    ));
  } catch {
    throw new Error('Could not decrypt this archive. Check the passphrase and file, then try again.');
  }
  asBytes(plaintext);
  if (plaintext.length < 4 || plaintext[0] !== 0x50 || plaintext[1] !== 0x4b) {
    throw new Error('The decrypted data is not a valid ZIP archive.');
  }
  return plaintext;
}
