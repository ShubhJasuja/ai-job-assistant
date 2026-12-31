import { cp, mkdir, realpath, rm, writeFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import { isIP } from 'node:net';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';

export function httpsOrigin(value, name) {
  let url;
  try { url = new URL(value); } catch { throw new Error(`${name} must be an exact public HTTPS origin.`); }
  if (url.protocol !== 'https:' || url.origin !== value || url.username || url.password ||
      !/^[a-z0-9-]+(?:\.[a-z0-9-]+)+$/.test(url.hostname) ||
      url.hostname.endsWith('.localhost') || url.hostname.endsWith('.local') || isIP(url.hostname)) {
    throw new Error(`${name} must be an exact public HTTPS origin.`);
  }
  return url.origin;
}

export function deploymentConfig(env) {
  const site = httpsOrigin(env.PATHWISE_PUBLIC_ORIGIN, 'PATHWISE_PUBLIC_ORIGIN');
  const api = httpsOrigin(env.PATHWISE_OCI_API_ORIGIN, 'PATHWISE_OCI_API_ORIGIN');
  if (site === api || env.VITE_API_BASE_URL) throw new Error('Use a separate OCI origin and leave VITE_API_BASE_URL empty.');
  if (env.VITE_PATHWISE_EXTENSION_ID && !/^[a-p]{32}$/.test(env.VITE_PATHWISE_EXTENSION_ID)) {
    throw new Error('VITE_PATHWISE_EXTENSION_ID must be a valid browser extension store ID.');
  }
  const key = env.PATHWISE_OCI_INGRESS_KEY;
  if (!key || !/^[A-Za-z0-9_-]{43,128}$/.test(key)) throw new Error('Set PATHWISE_OCI_INGRESS_KEY to a random base64url key.');
  return {
    version: 3,
    routes: [
      {
        src: '^/.*$', continue: true,
        headers: {
          'strict-transport-security': 'max-age=31536000',
          'x-content-type-options': 'nosniff',
          'referrer-policy': 'strict-origin-when-cross-origin',
          'permissions-policy': 'camera=(), microphone=(self), geolocation=()',
          'content-security-policy': "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: https:; font-src 'self'; connect-src 'self'; frame-src 'self' blob:; worker-src 'self' blob:; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'self'",
        },
      },
      {
        src: '^(/api/v1/.*)$',
        dest: `${api}$1`,
        headers: { 'cache-control': 'private, no-store' },
        transforms: [{ type: 'request.headers', op: 'set', target: { key: 'x-pathwise-ingress-key' }, args: key }],
      },
      { src: '^/api(?:/.*)?$', status: 404 },
      { handle: 'filesystem' },
      { src: '^/[^.]*$', methods: ['GET', 'HEAD'], dest: '/index.html' },
    ],
  };
}

export async function buildVercel(env = process.env) {
  const config = deploymentConfig(env);
  const frontend = new URL('../frontend/', import.meta.url);
  // The normal build includes the public-origin extension ZIP and the PDF worker assets.
  if (!process.env.npm_execpath) throw new Error('Run npm run build:vercel from frontend.');
  const result = spawnSync(process.execPath, [process.env.npm_execpath, 'run', 'build'], {
    cwd: frontend, stdio: 'inherit', env: { ...env, VITE_API_BASE_URL: '' },
  });
  if (result.status !== 0) throw new Error('Vite production build failed.');
  const vercel = new URL('.vercel/', frontend);
  await mkdir(vercel, { recursive: true });
  if (await realpath(vercel) !== join(await realpath(frontend), '.vercel')) {
    throw new Error('The .vercel output directory must be inside frontend.');
  }
  const output = new URL('.vercel/output/', frontend);
  const existing = await realpath(output).catch(error => {
    if (error.code !== 'ENOENT') throw error;
  });
  if (existing && existing !== join(await realpath(vercel), 'output')) {
    throw new Error('The Vercel build output cannot be a linked directory.');
  }
  await rm(output, { recursive: true, force: true });
  await mkdir(output, { recursive: true });
  await cp(new URL('dist/', frontend), new URL('static/', output), { recursive: true });
  await writeFile(new URL('config.json', output), JSON.stringify(config, null, 2) + '\n', { mode: 0o600 });
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) await buildVercel();
