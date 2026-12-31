// The archive uses its existing public key. A signed store release can use a second, explicitly configured ID.
const unpackedId = 'ombckgcldnhbeamcpcndpolphdalbalb';
const storeId = import.meta.env.VITE_PATHWISE_EXTENSION_ID;
export function isPathwiseExtension(id: string) {
  return id === unpackedId || (/^[a-p]{32}$/.test(storeId || '') && id === storeId);
}
