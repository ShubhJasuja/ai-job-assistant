import {FormEvent,useCallback,useEffect,useState} from 'react';
import {api,clearAccessToken} from './services/api';

export function accountRoute(){return window.location.hash.startsWith('#account/');}
function message(error:unknown){return (error as {response?:{data?:{message?:string}}}).response?.data?.message||'Could not complete this request. Please try again.';}
function home(event:React.MouseEvent<HTMLAnchorElement>){event.preventDefault();window.location.hash='Home';window.location.reload();}
export default function AccountAccess(){
  const [route]=useState(()=>window.location.hash.slice('#account/'.length).split('/'));
  const [email,setEmail]=useState('');const [password,setPassword]=useState('');const [confirm,setConfirm]=useState('');
  const [busy,setBusy]=useState(false);const [error,setError]=useState('');const [notice,setNotice]=useState('');
  const [available,setAvailable]=useState<boolean|null>(null);
  const mode=route[0];const token=route[1]||'';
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
  return <main className="account-access"><a className="brand" href="#Home" onClick={home}><span aria-hidden="true">↗</span>Pathwise</a>
    <section className="workspace-card account-access-card"><h1>{heading}</h1>
      <p>{mode==='unsubscribe'?'Confirm to stop job digests and reminders. Your saved searches and application records will be kept.':mode==='forgot'?'We’ll email a private, single-use link.':mode==='verify-email'?'Confirm this request to verify the address that received your link.':'Your new password will sign out all existing sessions.'}</p>
      {notice?<><p role="status" className="account-notice">{notice}</p><a className="primary-button" href="#Home" onClick={home}>Return to Pathwise</a></>:<form className="auth-form" onSubmit={event=>void submit(event)}>
        {mode==='forgot'?<label>Email address<input required type="email" autoComplete="email" maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/></label>:mode==='reset-password'?<>
          <label>New password<input required type="password" minLength={8} maxLength={72} autoComplete="new-password" value={password} onChange={e=>setPassword(e.target.value)}/></label>
          <label>Confirm new password<input required type="password" autoComplete="new-password" value={confirm} onChange={e=>setConfirm(e.target.value)}/></label></>:null}
        {error&&<p role="alert" className="form-error">{error}</p>}
        {mode==='forgot'&&available===null&&error&&<button type="button" className="secondary-button" onClick={loadCapabilities}>Check email availability again</button>}
        {mode==='forgot'&&available===false&&<p role="status">Email recovery is not configured by the site owner yet. You can change your password in Settings while signed in.</p>}
        {!['forgot','reset-password','verify-email','unsubscribe'].includes(mode)?<p role="alert">This account link is not supported.</p>:<button className="primary-button" disabled={busy||mode==='forgot'&&available!==true||mode!=='forgot'&&!token}>{busy?'Working…':mode==='unsubscribe'?'Stop notification emails':mode==='forgot'?'Send reset link':mode==='verify-email'?'Verify email address':'Update password'}</button>}
        {mode!=='forgot'&&!token&&<p role="alert">Open the complete link from your email. If it expired, request another.</p>}
      </form>}
      {!notice&&<a className="text-link" href="#Home" onClick={home}>Back to Pathwise</a>}
    </section></main>;
}

export function AccountSecurity(){
  const [status,setStatus]=useState<{email:string;verified:boolean;accountEmail:boolean}|null>(null);
  const [current,setCurrent]=useState('');const [password,setPassword]=useState('');const [confirm,setConfirm]=useState('');
  const [busy,setBusy]=useState(false);const [notice,setNotice]=useState('');const [error,setError]=useState('');
  useEffect(()=>{let active=true;void api.get('/account/security').then(r=>{if(active)setStatus(r.data);}).catch(e=>{if(active)setError(message(e));});return()=>{active=false;};},[]);
  async function verify(){setBusy(true);setError('');try{setNotice((await api.post('/account/email/verification',{})).data.message);}catch(e){setError(message(e));}finally{setBusy(false);}}
  async function change(event:FormEvent){event.preventDefault();setError('');setBusy(true);try{
    if(password!==confirm){setError('Passwords do not match.');return;}
    await api.post('/account/password',{currentPassword:current,password});clearAccessToken();
    window.dispatchEvent(new CustomEvent('pathwise:session-expired',{detail:'Your password was updated. Sign in again.'}));
  }catch(e){setError(message(e));}finally{setBusy(false);}}
  return <section className="account-security"><h3>Email & password</h3>
    {status&&<><p>{status.email} · <strong>{status.verified?'Verified':'Not verified'}</strong></p>{!status.verified&&(status.accountEmail?<button type="button" className="secondary-button" disabled={busy} onClick={()=>void verify()}>Send verification email</button>:<p>Email verification and recovery await the site’s sender configuration.</p>)}</>}
    <details><summary>Change password</summary><form className="auth-form" onSubmit={event=>void change(event)}>
      <label>Current password<input type="password" required autoComplete="current-password" value={current} onChange={e=>setCurrent(e.target.value)}/></label>
      <label>New password<input type="password" required minLength={8} maxLength={72} autoComplete="new-password" value={password} onChange={e=>setPassword(e.target.value)}/></label>
      <label>Confirm new password<input type="password" required autoComplete="new-password" value={confirm} onChange={e=>setConfirm(e.target.value)}/></label>
      <p>Changing your password signs out every device.</p><button className="secondary-button" disabled={busy}>{busy?'Updating…':'Update password'}</button>
    </form></details>{notice&&<p role="status">{notice}</p>}{error&&<p role="alert" className="form-error">{error}</p>}
  </section>;
}
