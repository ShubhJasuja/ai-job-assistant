import {webcrypto} from 'node:crypto';
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {decryptAccountArchive,encryptAccountArchive,MAX_ENCRYPTED_ARCHIVE_BYTES} from '../src/account-export-crypto.mjs';

const zip = Uint8Array.from([0x50,0x4b,0x03,0x04,0x50,0x41,0x54,0x48,0x57,0x49,0x53,0x45]);
const passphrase = 'Correct Horse Battery Staple 29';

test('encrypted account archive round-trips the ZIP bytes with its passphrase',async()=>{
  const encrypted=await encryptAccountArchive(zip,passphrase,webcrypto);
  assert.notDeepEqual(encrypted.subarray(0,zip.length),zip);
  assert.deepEqual(await decryptAccountArchive(encrypted,passphrase,webcrypto),zip);
});

test('wrong passphrases and modified ciphertext fail closed',async()=>{
  const encrypted=await encryptAccountArchive(zip,passphrase,webcrypto);
  await assert.rejects(decryptAccountArchive(encrypted,'A different secure passphrase',webcrypto),/Could not decrypt/);
  const changed=encrypted.slice();changed[changed.length-1]^=1;
  await assert.rejects(decryptAccountArchive(changed,passphrase,webcrypto),/Could not decrypt/);
});

test('passphrases, archive signature, and format bounds are validated',async()=>{
  assert(MAX_ENCRYPTED_ARCHIVE_BYTES > 100_000_000,'Encrypted bounds must include the authenticated header and tag.');
  await assert.rejects(decryptAccountArchive(new Uint8Array(MAX_ENCRYPTED_ARCHIVE_BYTES+1),passphrase,webcrypto),/100 MB/);
  await assert.rejects(encryptAccountArchive(zip,'short',webcrypto),/12 and 1,024/);
  await assert.rejects(decryptAccountArchive(new Uint8Array([1,2,3]),passphrase,webcrypto),/not a supported encrypted/);
  const encrypted=await encryptAccountArchive(zip,passphrase,webcrypto);
  const malformed=encrypted.slice();malformed[malformed.length-1]^=1;
  await assert.rejects(decryptAccountArchive(malformed,passphrase,webcrypto),/Could not decrypt/);
  await assert.rejects(decryptAccountArchive(encrypted,'x'.repeat(1025),webcrypto),/12 and 1,024/);
});
