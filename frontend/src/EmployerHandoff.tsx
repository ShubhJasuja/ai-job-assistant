import {useEffect, useRef, useState} from 'react';
import {Job} from './types';

type Pending = {job: Job; account: string | null};

/** A return to the tab invites confirmation; it is never evidence of submission. */
export function useEmployerHandoff(account: string | null) {
  const [queue, setQueue] = useState<Pending[]>([]);
  const [returned, setReturned] = useState(false);
  const away = useRef(false);
  const openedAt = useRef(0);
  const previousAccount = useRef(account);
  useEffect(() => {
    if (previousAccount.current !== account) { setQueue([]); setReturned(false); away.current = false; openedAt.current = 0; }
    previousAccount.current = account;
  }, [account]);
  useEffect(() => {
    function leave() { away.current = true; }
    function back() { if (away.current && document.visibilityState === 'visible') { setReturned(true); away.current = false; } }
    function visibility() { if (document.visibilityState === 'hidden') leave(); else back(); }
    // Embedded browsers and background tabs may suppress focus/visibility events.
    // A later interaction offers the same question; it never records a submission.
    function interact() { if (openedAt.current && Date.now() - openedAt.current > 1000) setReturned(true); }
    window.addEventListener('blur', leave); window.addEventListener('focus', back);
    document.addEventListener('visibilitychange', visibility);
    document.addEventListener('pointerdown', interact); document.addEventListener('keydown', interact);
    return () => { window.removeEventListener('blur', leave); window.removeEventListener('focus', back); document.removeEventListener('visibilitychange', visibility); document.removeEventListener('pointerdown', interact); document.removeEventListener('keydown', interact); };
  }, []);
  return {
    pending: returned ? queue.find(item => item.account === account)?.job || null : null,
    opened(job: Job) { setQueue(current => [...current.filter(item => item.job.id !== job.id && item.account === account), {job, account}].slice(-5)); setReturned(false); away.current = false; openedAt.current = Date.now(); },
    dismiss(jobId: number) { setQueue(current => current.filter(item => item.job.id !== jobId)); },
  };
}

export default function EmployerHandoff({job, authenticated, busy, error, confirm, dismiss}: {
  job: Job; authenticated: boolean; busy: boolean; error: string; confirm: () => void; dismiss: () => void;
}) {
  return <section className="employer-return" aria-label="Record employer application">
    <div><span className="section-kicker">BACK FROM THE EMPLOYER?</span><h3>Did you submit your application?</h3>
      <p><strong>{job.title}</strong> · {job.company}</p><p>Record it only after submitting on the employer site. Opening the form does not count as applying.</p>
      {error && <p role="alert">{error}</p>}</div>
    <div className="employer-return-actions"><button type="button" className="primary-button" disabled={busy} onClick={confirm}>{busy ? 'Recording…' : authenticated ? 'Yes, I submitted' : 'I submitted · sign in to track'}</button>
      <button type="button" className="secondary-button" disabled={busy} onClick={dismiss}>Not yet</button>
      <button type="button" className="text-link" disabled={busy} aria-label="Dismiss application reminder" onClick={dismiss}>Dismiss</button></div>
  </section>;
}
