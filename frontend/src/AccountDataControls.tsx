import {FormEvent,useState} from 'react';
import {api,clearAccessToken,forgetAccountPreferences} from './services/api';

export default function AccountDataControls(){
  const [password,setPassword]=useState('');const [confirmation,setConfirmation]=useState('');
  const [busy,setBusy]=useState('');const [error,setError]=useState('');const [notice,setNotice]=useState('');
  async function failure(error:unknown){
    const data=(error as {response?:{data?:unknown}}).response?.data;
    if(data instanceof Blob){try{return JSON.parse(await data.text()).message as string;}catch{/* Use the generic failure below. */}}
    return (data as {message?:string})?.message||'Could not complete this request. Please try again.';
  }
  async function download(){setBusy('export');setError('');setNotice('');try{
    const response=await api.get('/account/export',{responseType:'blob',timeout:120000});const url=URL.createObjectURL(response.data);const link=document.createElement('a');link.href=url;link.download='pathwise-account.zip';link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);setNotice('Your account archive is ready. Keep it private.');
  }catch(error){setError(await failure(error));}finally{setBusy('');}}
  async function remove(event:FormEvent){event.preventDefault();setBusy('delete');setError('');try{
    await api.post('/account/delete',{password,confirmation});forgetAccountPreferences();clearAccessToken();window.location.hash='Home';window.location.reload();
  }catch(error){setError(await failure(error));}finally{setBusy('');}}
  return <section className="account-security"><h3>Your data</h3><p>Download your stored profile, resumes, drafts, notes and activity. Passwords and authentication secrets are excluded.</p>
    <button type="button" className="secondary-button" disabled={!!busy} onClick={()=>void download()}>{busy==='export'?'Preparing archive…':'Download my data'}</button>
    <details><summary>Delete my account</summary><p>This permanently deletes your live account and private workspace. Download anything you want to keep first. Shared job listings remain. Running or unresolved application actions must be resolved first.</p>
      <p>Deleted content may remain in access-controlled backups until their configured retention ends. See the privacy policy for retention details.</p>
      <form className="auth-form" onSubmit={event=>void remove(event)}><label>Current password<input required type="password" autoComplete="current-password" value={password} onChange={e=>setPassword(e.target.value)}/></label>
        <label>Type DELETE MY ACCOUNT<input required autoComplete="off" value={confirmation} onChange={e=>setConfirmation(e.target.value)}/></label>
        <button className="secondary-button" disabled={!!busy||confirmation!=='DELETE MY ACCOUNT'}>{busy==='delete'?'Deleting account…':'Permanently delete account'}</button>
      </form></details>{error&&<p role="alert" className="form-error">{error}</p>}{notice&&<p role="status">{notice}</p>}
  </section>;
}
