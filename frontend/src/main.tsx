import { StrictMode,useEffect,useState } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App';
import { MotionConfig } from 'motion/react';
import AccountAccess,{accountRoute} from './AccountAccess';
import './account-security.css';
function Root(){
  const [account,setAccount]=useState(()=>accountRoute()?window.location.hash:'');
  useEffect(()=>{const update=()=>setAccount(previous=>{
    if(!accountRoute())return '';
    const next=window.location.hash;
    // A delayed hash event can arrive after the child has scrubbed its credential.
    // Retain the already-captured link rather than remounting with an empty token.
    return next===previous.split('/').slice(0,2).join('/')?previous:next;
  });window.addEventListener('hashchange',update);window.addEventListener('popstate',update);return()=>{window.removeEventListener('hashchange',update);window.removeEventListener('popstate',update);};},[]);
  return account?<AccountAccess key={account}/>:<App/>;
}
createRoot(document.getElementById('root')!).render(<StrictMode><MotionConfig reducedMotion="user" transition={{duration:.25,ease:[.22,1,.36,1]}}><Root /></MotionConfig></StrictMode>);
