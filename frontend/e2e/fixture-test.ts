import { createHash } from 'node:crypto';
import { test as base } from '@playwright/test';

export { expect } from '@playwright/test';
export type { Page, APIRequestContext } from '@playwright/test';
export const test = base.extend({
  extraHTTPHeaders: async ({ extraHTTPHeaders }, provide, info) => {
    if (process.env.PLAYWRIGHT_BASE_URL !== 'https://localhost:18443') {
      await provide(extraHTTPHeaders);
      return;
    }
    // Separate synthetic users so the disposable proxy can keep its production rate limits.
    const ip = createHash('sha256').update(info.testId + ':' + info.retry).digest();
    await provide({
      ...extraHTTPHeaders,
      'X-Pathwise-Test-IP': `198.${18 + (ip[0] % 2)}.${ip[1]}.${ip[2]}`,
    });
  },
});
