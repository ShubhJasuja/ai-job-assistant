import {Job} from '../types';

export function employerUrl(job: Job): string | undefined {
  if (job.isActive === false || job.applicationCapability === 'UNAVAILABLE') return;
  try {
    const url = new URL(job.applicationUrl || '');
    if (url.protocol !== 'https:' || url.username || url.password || url.port && url.port !== '443') return;
    return url.href;
  } catch { return; }
}
