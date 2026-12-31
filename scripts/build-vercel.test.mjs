import assert from 'node:assert/strict';
import test from 'node:test';
import { deploymentConfig } from './build-vercel.mjs';

const fixture = {
  PATHWISE_PUBLIC_ORIGIN: 'https://app.example.test',
  PATHWISE_OCI_API_ORIGIN: 'https://api.example.test',
  PATHWISE_OCI_INGRESS_KEY: Buffer.alloc(32, 42).toString('base64url'),
};

test('Vercel routes preserve the API path, set the ingress credential and block API fallthrough', () => {
  const { routes } = deploymentConfig(fixture);
  const proxy = routes.find(route => route.dest?.startsWith('https://'));
  const match = new RegExp(proxy.src).exec('/api/v1/auth/refresh');
  assert.equal(proxy.dest.replace('$1', match[1]), 'https://api.example.test/api/v1/auth/refresh');
  assert.equal(proxy.headers['cache-control'], 'private, no-store');
  assert.deepEqual(proxy.transforms[0], {
    type: 'request.headers', op: 'set', target: { key: 'x-pathwise-ingress-key' },
    args: fixture.PATHWISE_OCI_INGRESS_KEY,
  });
  const unknownApi = routes.find(route => route.status === 404);
  assert.match('/api/internal', new RegExp(unknownApi.src));
  assert.ok(routes.indexOf(unknownApi) < routes.findIndex(route => route.handle === 'filesystem'));
  assert.ok(routes.findIndex(route => route.handle === 'filesystem') < routes.findIndex(route => route.dest === '/index.html'));
});

test('Vercel builds reject ambiguous origins, direct browser API bases and missing ingress credentials', () => {
  for (const origin of ['', 'https://localhost', 'https://127.0.0.1', 'http://api.example.test',
    'https://api.example.test/api', 'https://api.example.test?query=1', 'https://user@api.example.test',
    fixture.PATHWISE_PUBLIC_ORIGIN]) {
    assert.throws(() => deploymentConfig({ ...fixture, PATHWISE_OCI_API_ORIGIN: origin }));
  }
  assert.throws(() => deploymentConfig({ ...fixture, VITE_API_BASE_URL: fixture.PATHWISE_OCI_API_ORIGIN }));
  assert.throws(() => deploymentConfig({ ...fixture, PATHWISE_OCI_INGRESS_KEY: 'short' }));
});
