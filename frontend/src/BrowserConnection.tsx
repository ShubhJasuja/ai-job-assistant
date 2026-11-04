import {FormEvent,useEffect,useRef,useState} from 'react';
import {api,accountKey,getAccessToken,signOut} from './services/api';
import {applicationProfileAPI,ApplicationProfileDetails} from './services/applicationProfile';
import {workspaceAPI} from './services/workspace';
import {jobsAPI} from './services/jobs';
import type {AutofillPackage} from '../../extension/package';
import {PATHWISE_EXTENSION_ID} from './browser-extension-id';

type Message={type:string;contactOnly?:boolean;requestId?:string;nonce?:string;destination?:string;exportId?:string;payloadHash?:string;filledFields?:number;manualFields?:number;message?:string};
interface Port{postMessage:(value:unknown)=>void;disconnect:()=>void;onMessage:{addListener:(listener:(message:Message)=>void)=>void};onDisconnect:{addListener:(listener:()=>void)=>void}}
interface Runtime{connect:(id:string,options:{name:string})=>Port;lastError?:{message?:string}}
interface Scope{owner:string;profileRevision:number;expires:number}
const errorText=(error:unknown)=>(error as {response?:{data?:{message?:string}}})?.response?.data?.message||'The connection could not complete this action. Your account credentials were not shared.';

export default function BrowserConnection(){
  const [link]=useState(()=>window.location.hash.slice('#account/browser-connect/'.length).split('/'));
  const [authenticated,setAuthenticated]=useState(!!getAccessToken()),[profile,setProfile]=useState<ApplicationProfileDetails|null>(null),[account,setAccount]=useState('');
  const [email,setEmail]=useState(''),[password,setPassword]=useState(''),[consent,setConsent]=useState(false),[busy,setBusy]=useState(false),[connected,setConnected]=useState(false),[paired,setPaired]=useState(false),[approved,setApproved]=useState(false),[error,setError]=useState(''),[notice,setNotice]=useState(''),[retry,setRetry]=useState(0);
  const port=useRef<Port|null>(null),scope=useRef<Scope|null>(null),latest=useRef<AutofillPackage|null>(null),owner=useRef(accountKey(getAccessToken())),deadline=useRef(0);
  const validLink=link[0]===PATHWISE_EXTENSION_ID&&/^[A-Za-z0-9_-]{32,80}$/.test(link[1]||'');
  useEffect(()=>{document.title='Connect browser autofill · Pathwise';window.history.replaceState(null,'','#account/browser-connect');return()=>{scope.current=null;latest.current=null;port.current?.disconnect();port.current=null;};},[]);
  useEffect(()=>{
    const changed=()=>{const next=accountKey(getAccessToken());if(next!==owner.current){owner.current=next;scope.current=null;latest.current=null;port.current?.disconnect();port.current=null;setConnected(false);setApproved(false);setAuthenticated(!!getAccessToken());setProfile(null);setRetry(value=>value+1);}};
    window.addEventListener('pathwise:account-changed',changed);window.addEventListener('pathwise:session-expired',changed);return()=>{window.removeEventListener('pathwise:account-changed',changed);window.removeEventListener('pathwise:session-expired',changed);};
  },[]);
  useEffect(()=>{if(!authenticated)return;let active=true;setError('');Promise.all([applicationProfileAPI.get(),workspaceAPI.profile()]).then(([details,user])=>{if(active){setProfile(details);setAccount(user.email);owner.current=accountKey(getAccessToken());}}).catch(error=>{if(active)setError(errorText(error));});return()=>{active=false;};},[authenticated,retry]);
  function disconnect(){scope.current=null;latest.current=null;port.current?.disconnect();port.current=null;setConnected(false);setApproved(false);setNotice('Disconnected. Details already written to an employer page remain on that page.');}
  async function login(event:FormEvent){event.preventDefault();setBusy(true);setError('');try{await jobsAPI.authenticate(email,password,false);setPassword('');setAuthenticated(true);owner.current=accountKey(getAccessToken());}catch(error){setError(errorText(error));}finally{setBusy(false);}}
  function post(channel:Port,value:unknown){if(port.current===channel)try{channel.postMessage(value);}catch{scope.current=null;latest.current=null;setConnected(false);setApproved(false);}}
  function activeScope(){const value=scope.current;if(!value||value.expires<=Date.now()||accountKey(getAccessToken())!==value.owner)throw new Error('Review the connection in your signed-in Pathwise tab before requesting details.');return value;}
  async function receive(channel:Port,message:Message){
    if(port.current!==channel)return;
    if(message.type==='CONNECTED'){setConnected(true);setApproved(true);setPaired(true);setNotice('Connected. Return to the extension to inspect and fill. Keep this tab and the review window open for this session.');return;}
    if(message.type==='ERROR'){setError(message.message||'The extension refused this connection. Start again from the extension.');scope.current=null;setApproved(false);return;}
    if(message.type==='PING'){if(scope.current&&scope.current.expires<=Date.now())disconnect();else post(channel,{type:'PONG'});return;}
    if(typeof message.requestId!=='string'||message.requestId.length>80)return;
    try{
      const permit=activeScope();
      if(message.type==='PACKAGE'){
        if(message.contactOnly!==true)throw new Error('Update and reload Pathwise Autofill to use profile links with manual resume upload.');
        if(typeof message.destination!=='string'||message.destination.length>2048)throw new Error('The employer destination is invalid.');
        const response=await api.post<AutofillPackage>('/browser-autofill/details',{destination:message.destination,profileRevision:permit.profileRevision,approved:true},{timeout:100000});
        if(scope.current!==permit||accountKey(getAccessToken())!==permit.owner)return;
        latest.current=response.data;post(channel,{type:'RESULT',requestId:message.requestId,data:response.data});
      }else if(message.type==='CHECK'||message.type==='REPORT'){
        const packet=latest.current;if(!packet||packet.exportId!==message.exportId||packet.payloadHash!==message.payloadHash)throw new Error('Request a fresh application snapshot from this connection.');
        const snapshot={exportId:message.exportId,payloadHash:message.payloadHash,destination:message.destination};
        if(message.type==='REPORT'){
          if(!Number.isInteger(message.filledFields)||message.filledFields!<0||message.filledFields!>150||!Number.isInteger(message.manualFields)||message.manualFields!<0||message.manualFields!>150)throw new Error('The fill report is invalid.');
          await api.post('/browser-autofill/report',{snapshot,filledFields:message.filledFields,manualFields:message.manualFields});
        }else await api.post('/browser-autofill/check',snapshot);
        if(scope.current===permit&&accountKey(getAccessToken())===permit.owner)post(channel,{type:'RESULT',requestId:message.requestId,data:{valid:true}});
      }
    }catch(error){post(channel,{type:'RESULT',requestId:message.requestId,error:error instanceof Error&&!('response'in error)?error.message:errorText(error)});if((error as {response?:{status?:number}})?.response?.status===409){scope.current=null;latest.current=null;setApproved(false);setConsent(false);setRetry(value=>value+1);setNotice('Your saved details changed. Review the current default below and authorize this session again.');}}
  }
  function connect(){
    if(!validLink||!consent||!profile||profile.revision===null)return;
    const runtime=(window as unknown as {chrome?:{runtime?:Runtime}}).chrome?.runtime;
    if(!runtime?.connect){setError('Open this connection in Chrome or Edge with the Pathwise extension installed. Start from Connect Pathwise in the extension.');return;}
    setError('');if(!deadline.current)deadline.current=Date.now()+1800000;if(deadline.current<=Date.now()){disconnect();setError('This session expired. Start a new connection from the extension.');return;}
    const id=accountKey(getAccessToken());if(!id)return;scope.current={owner:id,profileRevision:profile.revision,expires:deadline.current};
    if(port.current){setApproved(true);post(port.current,{type:'READY'});return;}
    if(paired){setError('This one-time connection closed. Start a new connection from the extension.');scope.current=null;return;}
    try{const channel=runtime.connect(link[0],{name:'pathwise-autofill-v1'});port.current=channel;channel.onMessage.addListener(message=>void receive(channel,message));channel.onDisconnect.addListener(()=>{void runtime.lastError;if(port.current===channel){port.current=null;scope.current=null;latest.current=null;setConnected(false);setApproved(false);setNotice('The extension disconnected. Start a new connection from its review window.');}});channel.postMessage({type:'PAIR',nonce:link[1]});}
    catch{scope.current=null;setError('The installed extension could not be reached. Start again from its Connect Pathwise button.');}
  }
  return <main className="account-access"><a className="brand" href="#Home">↗ Pathwise</a><section className="workspace-card account-access-card"><h1>Connect browser autofill</h1><p>Your signed-in Pathwise tab shares only confirmed contact details and saved profile links. Resume files stay with you for manual upload. Account tokens stay in this tab. Every form still requires your review and fill approval.</p>{error&&<p className="form-error" role="alert">{error}</p>}{notice&&<p role="status" className="account-notice">{notice}</p>}
    {!validLink?<p role="alert">Open a fresh connection link using Connect Pathwise in your installed extension.</p>:!authenticated?<form className="auth-form" onSubmit={event=>void login(event)}><label>Email address<input required type="email" autoComplete="email" value={email} onChange={event=>setEmail(event.target.value)}/></label><label>Password<input required type="password" autoComplete="current-password" value={password} onChange={event=>setPassword(event.target.value)}/></label><button disabled={busy} className="primary-button">{busy?'Signing in…':'Sign in to review connection'}</button></form>:!profile?<button className="secondary-button" onClick={()=>setRetry(value=>value+1)}>Retry loading details</button>:<><p>Signed in as <strong>{account}</strong></p><dl><dt>Application name</dt><dd>{profile.name}</dd><dt>Application email</dt><dd>{profile.email}</dd><dt>LinkedIn</dt><dd>{profile.details.linkedin||'Not supplied'}</dd><dt>Portfolio</dt><dd>{profile.details.portfolio||'Not supplied'}</dd></dl>{profile.revision===null?<p>Review and save your application details in <a href="#Profile">Profile</a>, then start a new connection from the extension.</p>:<>{!approved&&<label className="preparation-consent"><input type="checkbox" checked={consent} onChange={event=>setConsent(event.target.checked)}/>Allow this extension session to request these contact details and profile links for supported application pages. Resume upload remains manual. I will review each form before filling.</label>}<div className="account-actions">{!approved&&<button className="primary-button" disabled={!consent} onClick={connect}>{connected?'Authorize current details':'Connect this session'}</button>}{connected&&<button className="secondary-button" onClick={disconnect}>Disconnect browser</button>}</div>{connected&&<p className="field-help">This connection expires after 30 minutes and closes when either connection page closes. It cannot submit an application or mark one as applied.</p>}</>}<a href="#Home" target="_blank" rel="noopener noreferrer">Open your workspace in another tab</a><button className="text-link" onClick={()=>void signOut().then(()=>{disconnect();setAuthenticated(false);setProfile(null);}).catch(error=>setError(errorText(error)))}>Use another account</button></>}
  </section></main>;
}
