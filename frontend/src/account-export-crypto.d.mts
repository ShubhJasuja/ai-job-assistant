export function encryptAccountArchive(
  archive: Uint8Array,
  passphrase: string,
  cryptoProvider?: Crypto,
): Promise<Uint8Array>;

export function decryptAccountArchive(
  encrypted: Uint8Array,
  passphrase: string,
  cryptoProvider?: Crypto,
): Promise<Uint8Array>;
export const MAX_ENCRYPTED_ARCHIVE_BYTES: number;
