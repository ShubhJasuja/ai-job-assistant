import {FormEvent,useCallback,useEffect,useState} from 'react';
import {api,clearAccessToken} from './services/api';

export function accountRoute(){return window.location.hash.startsWith('#account/');}
function message(error:unknown){return (error as {response?:{data?:{message?:string}}}).response?.data?.message||'Could not complete this request. Please try again.';}
function returnToApp(event:React.MouseEvent<HTMLAnchorElement>){event.preventDefault();window.location.hash=event.currentTarget.hash;window.location.reload();}
export default function AccountAccess(){
  const [route]=useState(()=>window.location.hash.slice('#account/'.length).split('/'));
  const [email,setEmail]=useState('');const [password,setPassword]=useState('');const [confirm,setConfirm]=useState('');
  const [busy,setBusy]=useState(false);const [error,setError]=useState('');const [notice,setNotice]=useState('');
  const [available,setAvailable]=useState<boolean|null>(null);
  const mode=route[0];const token=route[1]||'';
  const verifying=mode==='verify-email';
  const returnPath=verifying?'#Settings':'#Home';
  const loadCapabilities=useCallback(()=>{setError('');void api.get<{accountEmail:boolean}>('/auth/capabilities').then(r=>setAvailable(r.data.accountEmail)).catch(()=>setError('Email availability could not be checked. Please retry.'));},[]);
  useEffect(()=>{document.title='Account security · Pathwise';window.history.replaceState(null,'',`#account/${mode}`);if(mode==='forgot')loadCapabilities();},[mode,loadCapabilities]);
  async function submit(event:FormEvent){
    event.preventDefault();setError('');setBusy(true);
    try{
      if(mode==='reset-password'&&password!==confirm)throw new Error('Passwords do not match.');
      const path=mode==='forgot'?'password/forgot':mode==='verify-email'?'email/verify':'password/reset';
      const response=await api.post<{message:string}>(mode==='unsubscribe'?'/notifications/unsubscribe':`/auth/${path}`,mode==='forgot'?{email}:['verify-email','unsubscribe'].includes(mode)?{token}:{token,password});
      setNotice(response.data.message);setPassword('');setConfirm('');
    }catch(failure){setError(failure instanceof Error&&failure.message==='Passwords do not match.'?failure.message:message(failure));}
    finally{setBusy(false);}
  }
  const heading=mode==='unsubscribe'?'Stop email notifications':mode==='forgot'?'Reset your password':mode==='verify-email'?'Verify your email':'Choose a new password';
  return <main className="account-access"><a className="brand" href="#Home" onClick={returnToApp}><span aria-hidden="true">↗</span>Pathwise</a>
    <section className="workspace-card account-access-card"><h1>{heading}</h1>
      {!notice&&<p>{mode==='unsubscribe'?'Confirm to stop job digests and reminders. Your saved searches and application records will be kept.':mode==='forgot'?'We’ll email a private, single-use link.':verifying?'Confirm that this email belongs to you. You only need to do this once.':'Your new password will sign out all existing sessions.'}</p>}
      {notice?<><p role="status" className="account-notice">{notice}</p><a className="primary-button" href={returnPath} onClick={returnToApp}>{verifying?'Go to account settings':'Return to Pathwise'}</a></>:<form className="auth-form" onSubmit={event=>void submit(event)}>
        {mode==='forgot'?<label>Email address<input required type="email" autoComplete="email" maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/></label>:mode==='reset-password'?<>
          <label>New password<input required type="password" minLength={8} maxLength={72} autoComplete="new-password" value={password} onChange={e=>setPassword(e.target.value)}/></label>
          <label>Confirm new password<input required type="password" autoComplete="new-password" value={confirm} onChange={e=>setConfirm(e.target.value)}/></label></>:null}
        {error&&<p role="alert" className="form-error">{error}</p>}
        {mode==='forgot'&&available===null&&error&&<button type="button" className="secondary-button" onClick={loadCapabilities}>Check email availability again</button>}
        {mode==='forgot'&&available===false&&<p role="status">Email recovery is not configured by the site owner yet. You can change your password in Settings while signed in.</p>}
        {!['forgot','reset-password','verify-email','unsubscribe'].includes(mode)?<p role="alert">This account link is not supported.</p>:<button className="primary-button" disabled={busy||mode==='forgot'&&available!==true||mode!=='forgot'&&!token}>{busy?'Working…':mode==='unsubscribe'?'Stop notification emails':mode==='forgot'?'Send reset link':mode==='verify-email'?'Verify email address':'Update password'}</button>}
        {mode!=='forgot'&&!token&&<p role="alert">Open the complete link from your email. If it expired, request another.</p>}
      </form>}
      {!notice&&<a className="text-link" href={returnPath} onClick={returnToApp}>{verifying?'Back to account settings':'Back to Pathwise'}</a>}
    </section></main>;
}

type SecurityStatus = {
  email: string;
  verified: boolean;
  accountEmail: boolean;
  verificationDelivery: 'NONE' | 'QUEUED' | 'SENT' | 'FAILED';
};

function EmailVerification(){
  const [status,setStatus]=useState<SecurityStatus|null>(null);
  const [sending,setSending]=useState(false);
  const [error,setError]=useState('');
  const refresh=useCallback(async(signal?:AbortSignal)=>{
    try{
      const {data}=await api.get<SecurityStatus>('/account/security',{signal});
      setStatus(data);
      if(data.verified)setError('');
    }catch(e){if(!signal?.aborted)setError(message(e));}
  },[]);
  const queued=status?.verificationDelivery==='QUEUED';
  useEffect(()=>{
    const controller=new AbortController();
    const refreshVisible=()=>{
      if(document.visibilityState==='visible')void refresh(controller.signal);
    };
    refreshVisible();
    window.addEventListener('focus',refreshVisible);
    document.addEventListener('visibilitychange',refreshVisible);
    const timer=queued?window.setInterval(refreshVisible,5000):undefined;
    return ()=>{
      controller.abort();
      window.removeEventListener('focus',refreshVisible);
      document.removeEventListener('visibilitychange',refreshVisible);
      window.clearInterval(timer);
    };
  },[queued,refresh]);

  async function send(){
    setSending(true);setError('');
    try{
      const {data}=await api.post<SecurityStatus>('/account/email/verification',{});
      setStatus(data);
    }catch(e){setError(message(e));}
    finally{setSending(false);}
  }

  let guidance='Checking verification status…';
  if(status){
    if(status.verified)guidance='Your email is confirmed. Verification is complete.';
    else if(!status.accountEmail)guidance='Email verification is currently unavailable.';
    else if(queued)guidance='Your verification email is on its way. Open it and select Verify email address.';
    else if(status.verificationDelivery==='SENT')guidance='Open “Verify your Pathwise email address” and confirm. Check spam if it’s missing.';
    else if(status.verificationDelivery==='FAILED')guidance='The verification email couldn’t be sent. Try sending another.';
    else guidance='Confirm this address once to use account email features.';
  }
  return <section className="account-security email-verification" aria-labelledby="email-verification-title">
    <h3 id="email-verification-title">Email verification</h3>
    <div role="status">
      {status&&<div className="email-verification-identity">
        <span>{status.email}</span>
        <strong className="email-verification-badge" data-verified={status.verified}>{status.verified?'Verified':'Verification needed'}</strong>
      </div>}
      {(status||!error)&&<p>{guidance}</p>}
    </div>
    {error&&<p role="alert" className="form-error">{error}</p>}
    {!status&&error&&<button type="button" className="secondary-button" onClick={()=>{setError('');void refresh();}}>Try again</button>}
    {status&&!status.verified&&status.accountEmail&&!queued&&
      <button type="button" className="secondary-button" disabled={sending} onClick={()=>void send()}>
        {sending?'Requesting email…':status.verificationDelivery==='SENT'?'Resend verification email':'Send verification email'}
      </button>}
  </section>;
}

export function AccountSecurity(){
  const [current,setCurrent]=useState('');const [password,setPassword]=useState('');const [confirm,setConfirm]=useState('');
  const [busy,setBusy]=useState(false);const [error,setError]=useState('');
  async function change(event:FormEvent){event.preventDefault();setError('');setBusy(true);try{
    if(password!==confirm){setError('Passwords do not match.');return;}
    await api.post('/account/password',{currentPassword:current,password});clearAccessToken();
    window.dispatchEvent(new CustomEvent('pathwise:session-expired',{detail:'Your password was updated. Sign in again.'}));
  }catch(e){setError(message(e));}finally{setBusy(false);}}
  return <><EmailVerification/><section className="account-security account-password" aria-labelledby="account-password-title">
    <h3 id="account-password-title">Password</h3>
    <details><summary>Change password</summary><form className="auth-form" onSubmit={event=>void change(event)}>
      <label>Current password<input type="password" required autoComplete="current-password" value={current} onChange={e=>setCurrent(e.target.value)}/></label>
      <label>New password<input type="password" required minLength={8} maxLength={72} autoComplete="new-password" value={password} onChange={e=>setPassword(e.target.value)}/></label>
      <label>Confirm new password<input type="password" required autoComplete="new-password" value={confirm} onChange={e=>setConfirm(e.target.value)}/></label>
      <p>Changing your password signs out every device.</p><button className="secondary-button" disabled={busy}>{busy?'Updating…':'Update password'}</button>
      {error&&<p role="alert" className="form-error">{error}</p>}
    </form></details>
  </section></>;
}
