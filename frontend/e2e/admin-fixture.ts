export function adminHeaders() {
  const token = process.env.E2E_ADMIN_TOKEN;
  if (!token) throw new Error("E2E_ADMIN_TOKEN must identify a dedicated test administrator for catalog fixture setup.");
  return { Authorization: `Bearer ${token}` };
}
