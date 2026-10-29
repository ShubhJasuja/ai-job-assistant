import { StrictMode,Suspense,lazy,useCallback,useEffect,useState,ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App';
import { MotionConfig } from 'motion/react';
import {abandonSessionRestore,needsSessionRestore,restoreSession} from './services/api';
const AccountAccess=lazy(()=>import('./AccountAccess'));
const BrowserConnection=lazy(()=>import('./BrowserConnection'));
const accountRoute=()=>window.location.hash.startsWith('#account/');
import './account-security.css';
function SessionGate({children}:{children?:ReactNode}){
  const [ready,setReady]=useState(()=>!needsSessionRestore());const [error,setError]=useState('');
  const restore=useCallback(async()=>{setError('');try{await restoreSession();setReady(true);}catch(failure){
    if((failure as {response?:{status?:number}}).response?.status===401){setReady(true);return;}
    setError('Your session could not be restored. Retry, or continue without signing in.');
  }},[]);
  useEffect(()=>{if(needsSessionRestore())void restore();},[restore]); // Strict Mode shares one renewal.
  if(ready)return children||<App/>;
  return <main className="account-access"><section className="workspace-card account-access-card"><h1>Pathwise</h1><p role="status">{error||'Restoring your account…'}</p>{error&&<button className="secondary-button" onClick={()=>void restore()}>Retry</button>}<button className="text-link" onClick={()=>{abandonSessionRestore();window.history.replaceState(null,'','#Discover%20jobs');window.dispatchEvent(new PopStateEvent('popstate'));setReady(true);}}>Continue without signing in</button></section></main>;
}
function Root(){
  const [account,setAccount]=useState(()=>accountRoute()?window.location.hash:'');
  useEffect(()=>{const update=()=>setAccount(previous=>{
    if(!accountRoute())return '';
    const next=window.location.hash;
    // A delayed hash event can arrive after the child has scrubbed its credential.
    // Retain the already-captured link rather than remounting with an empty token.
    return next===previous.split('/').slice(0,2).join('/')?previous:next;
  });window.addEventListener('hashchange',update);window.addEventListener('popstate',update);return()=>{window.removeEventListener('hashchange',update);window.removeEventListener('popstate',update);};},[]);
  return account?<Suspense fallback={<p role="status">Loading account form…</p>}>{account.startsWith('#account/browser-connect')?<SessionGate><BrowserConnection key={account}/></SessionGate>:<AccountAccess key={account}/>}</Suspense>:<SessionGate/>;
}
createRoot(document.getElementById('root')!).render(<StrictMode><MotionConfig reducedMotion="user" transition={{duration:.25,ease:[.22,1,.36,1]}}><Root /></MotionConfig></StrictMode>);
