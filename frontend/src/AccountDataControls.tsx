import {FormEvent,useState} from 'react';
import BrandIcon from './BrandIcon';
import {api,clearAccessToken,forgetAccountPreferences} from './services/api';
import {decryptAccountArchive,encryptAccountArchive,MAX_ENCRYPTED_ARCHIVE_BYTES} from './account-export-crypto.mjs';

export default function AccountDataControls(){
  const [password,setPassword]=useState('');const [confirmation,setConfirmation]=useState('');
  const [exportPassphrase,setExportPassphrase]=useState('');const [exportConfirmation,setExportConfirmation]=useState('');
  const [archivePassphrase,setArchivePassphrase]=useState('');const [encryptedFile,setEncryptedFile]=useState<File|null>(null);
  const [busy,setBusy]=useState('');const [error,setError]=useState('');const [notice,setNotice]=useState('');
  async function failure(error:unknown){
    const data=(error as {response?:{data?:unknown}}).response?.data;
    if(data instanceof Blob){try{return JSON.parse(await data.text()).message as string;}catch{/* Use the generic failure below. */}}
    return (data as {message?:string})?.message||(error instanceof Error?error.message:'Could not complete this request. Please try again.');
  }
  function byteBlob(bytes:Uint8Array,type:string){
    const buffer=new ArrayBuffer(bytes.byteLength);new Uint8Array(buffer).set(bytes);return new Blob([buffer],{type});
  }
  function downloadBlob(blob:Blob,filename:string){
    const url=URL.createObjectURL(blob);const link=document.createElement('a');link.href=url;link.download=filename;link.click();setTimeout(()=>URL.revokeObjectURL(url),30000);
  }
  async function download(){if(exportPassphrase!==exportConfirmation){setError('The export passphrases do not match.');return;}setBusy('export');setError('');setNotice('');try{
    const response=await api.get('/account/export',{responseType:'blob',timeout:120000});
    const encrypted=await encryptAccountArchive(new Uint8Array(await response.data.arrayBuffer()),exportPassphrase);
    downloadBlob(byteBlob(encrypted,'application/vnd.pathwise.account-export'),'pathwise-account.pathwise.enc');
    setExportPassphrase('');setExportConfirmation('');setNotice('Encrypted account archive downloaded. Keep your passphrase separately; Pathwise cannot recover it.');
  }catch(error){setError(await failure(error));}finally{setBusy('');}}
  async function decrypt(){if(!encryptedFile)return;setBusy('decrypt');setError('');setNotice('');try{
    if(encryptedFile.size>MAX_ENCRYPTED_ARCHIVE_BYTES)throw new Error('This archive exceeds the 100 MB browser encryption limit.');
    const archive=await decryptAccountArchive(new Uint8Array(await encryptedFile.arrayBuffer()),archivePassphrase);
    downloadBlob(byteBlob(archive,'application/zip'),'pathwise-account.zip');
    setArchivePassphrase('');setEncryptedFile(null);setNotice('Account archive decrypted on this device and downloaded as a ZIP file.');
  }catch(error){setError(error instanceof Error?error.message:'Could not decrypt this archive. Check the passphrase and file, then try again.');}finally{setBusy('');}}
  async function remove(event:FormEvent){event.preventDefault();setBusy('delete');setError('');try{
    await api.post('/account/delete',{password,confirmation});forgetAccountPreferences();clearAccessToken();window.location.hash='Home';window.location.reload();
  }catch(error){setError(await failure(error));}finally{setBusy('');}}
  return <section className="account-security"><h3>Your data</h3><p>Download your stored profile, resumes, drafts, notes and activity. Passwords and authentication secrets are excluded.</p>
    <details className="account-export">
      <summary><BrandIcon name="Download"/>Download an encrypted copy</summary>
      <p>The ZIP archive is encrypted in this browser before download. Your passphrase is never sent to or stored by Pathwise. Keep it separately: it cannot be recovered if lost. Encryption is limited to 100 MB per archive by available browser memory.</p>
      <form className="auth-form" onSubmit={event=>{event.preventDefault();void download();}}>
        <label>Export passphrase<input required type="password" autoComplete="new-password" minLength={12} maxLength={1024} value={exportPassphrase} onChange={event=>setExportPassphrase(event.target.value)}/></label>
        <label>Confirm export passphrase<input required type="password" autoComplete="new-password" minLength={12} maxLength={1024} value={exportConfirmation} onChange={event=>setExportConfirmation(event.target.value)}/></label>
        <button type="submit" className="secondary-button" disabled={!!busy||exportPassphrase.length<12||exportPassphrase!==exportConfirmation}>{busy==='export'?'Encrypting archive…':'Encrypt and download my data'}</button>
      </form>
      <p>To open a saved encrypted archive, select it below and enter the same passphrase. Decryption happens locally and downloads the ZIP to this device.</p>
      <label>Encrypted Pathwise archive<input type="file" accept=".enc,.pathwise.enc,application/vnd.pathwise.account-export" onChange={event=>setEncryptedFile(event.target.files?.[0]??null)}/></label>
      <label>Archive passphrase<input type="password" autoComplete="current-password" minLength={12} maxLength={1024} value={archivePassphrase} onChange={event=>setArchivePassphrase(event.target.value)}/></label>
      <button type="button" className="secondary-button" disabled={!!busy||!encryptedFile||archivePassphrase.length<12} onClick={()=>void decrypt()}>{busy==='decrypt'?'Decrypting on this device…':'Decrypt and download ZIP'}</button>
    </details>
    <h3 className="danger-zone-heading">Danger zone</h3><details className="account-danger"><summary><BrandIcon name="Delete"/>Delete my account</summary><p>This permanently deletes your live account and private workspace. Download anything you want to keep first. Shared job listings remain. Running or unresolved application actions must be resolved first.</p>
      <p>Deleted content may remain in access-controlled backups until their configured retention ends. See the privacy policy for retention details.</p>
      <form className="auth-form" onSubmit={event=>void remove(event)}><label>Current password<input required type="password" autoComplete="current-password" value={password} onChange={e=>setPassword(e.target.value)}/></label>
        <label>Type DELETE MY ACCOUNT<input required autoComplete="off" value={confirmation} onChange={e=>setConfirmation(e.target.value)}/></label>
        <button className="secondary-button danger-button" disabled={!!busy||confirmation!=='DELETE MY ACCOUNT'}>{busy==='delete'?'Deleting account…':'Permanently delete account'}</button>
      </form></details>{error&&<p role="alert" className="form-error">{error}</p>}{notice&&<p role="status">{notice}</p>}
  </section>;
}
