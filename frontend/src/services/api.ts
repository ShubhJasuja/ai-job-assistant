import axios, { AxiosInstance, AxiosError, InternalAxiosRequestConfig } from 'axios';

const API_BASE=(import.meta.env.VITE_API_BASE_URL||'').replace(/\/$/,'');
const OWNER_KEY='pathwise_session_owner'; // Non-secret internal ID; never a credential.
type SessionRequest=InternalAxiosRequestConfig&{sessionRetried?:boolean;accountBound?:boolean;accountToken?:string|null};
type SessionMessage={type:'session';token:string|null};
class SessionAccountChangedError extends Error {}
function claims(token:string){return JSON.parse(atob(token.split('.')[1].replace(/-/g,'+').replace(/_/g,'/')));}
export function accountKey(token:string|null):string|null{
  if(!token)return null;
  try{return String(claims(token).userId??'legacy');}catch{return 'legacy';}
}
export function sameAccount(a:string|null,b:string|null){
  if(!a||!b)return a===b;if(a===b)return true;
  try{const left=claims(a),right=claims(b);return !!left.sub&&left.sub===right.sub&&left.userId===right.userId;}catch{return false;}
}
let accessToken:string|null=null;
let restoreEpoch=0;
// Import once for existing installations, then remove every persisted credential.
const legacy=localStorage.getItem('jwt_token');
if(legacy&&(!localStorage.getItem(OWNER_KEY)||localStorage.getItem(OWNER_KEY)===accountKey(legacy))){
  accessToken=legacy;localStorage.setItem(OWNER_KEY,accountKey(legacy)!);
}
localStorage.removeItem('jwt_token');localStorage.removeItem('refresh_token');

const channel=typeof BroadcastChannel==='function'?new BroadcastChannel('pathwise-account-session'):null;
export function getAccessToken(){return accessToken;}
export function setAccessToken(token:string|null,announce=false){
  accessToken=token;restoreEpoch++;
  if(token)localStorage.setItem(OWNER_KEY,accountKey(token)!);else localStorage.removeItem(OWNER_KEY);
  localStorage.removeItem('jwt_token');localStorage.removeItem('refresh_token');
  if(announce)channel?.postMessage({type:'session',token} satisfies SessionMessage);
}
export function clearAccessToken(){setAccessToken(null,true);}
export function forgetAccountPreferences(){
  if(accessToken)try{localStorage.removeItem('pathwise.resume-tour.v1.'+claims(accessToken).sub);}catch{/* No cached preference exists for an invalid token. */}
}
function accountChanged(){window.dispatchEvent(new CustomEvent('pathwise:account-changed',{detail:accessToken}));}
function ownsBrowserSession(token:string|null){return localStorage.getItem(OWNER_KEY)===accountKey(token);}
channel?.addEventListener('message',(event:MessageEvent<SessionMessage>)=>{
  const data=event.data;
  if(data?.type!=='session'||data.token!==null&&typeof data.token!=='string')return;
  // A delayed message must not overwrite a newer browser account.
  if(localStorage.getItem(OWNER_KEY)!==accountKey(data.token))return;
  accessToken=data.token;restoreEpoch++;accountChanged();
});
export async function withSessionLock<T>(action:()=>Promise<T>):Promise<T>{
  return await(navigator.locks?navigator.locks.request('pathwise-account-session',action):action());
}
const grant=()=>axios.post<{accessToken:string}>(API_BASE+'/api/v1/auth/refresh',{},{withCredentials:true,timeout:15000});
let restoring:Promise<void>|null=null;
export function needsSessionRestore(){return !accessToken&&!!localStorage.getItem(OWNER_KEY);}
export function abandonSessionRestore(){restoreEpoch++;}
export function restoreSession():Promise<void>{
  if(!restoring)restoring=withSessionLock(async()=>{
    if(accessToken||!localStorage.getItem(OWNER_KEY))return;
    const expected=localStorage.getItem(OWNER_KEY),epoch=restoreEpoch;
    try{
      const response=await grant();
      if(epoch!==restoreEpoch||expected!==localStorage.getItem(OWNER_KEY))return;
      if(expected!=='legacy'&&expected!==accountKey(response.data.accessToken))throw new SessionAccountChangedError('Your account changed. Sign in again.');
      setAccessToken(response.data.accessToken);
    }catch(error){
      if(epoch===restoreEpoch&&expected===localStorage.getItem(OWNER_KEY)&&(error instanceof SessionAccountChangedError||axios.isAxiosError(error)&&error.response?.status===401))setAccessToken(null);
      throw error;
    }
  }).finally(()=>{restoring=null;});
  return restoring;
}
const storageChanged=(event:StorageEvent)=>{
  if(event.key!==OWNER_KEY||event.newValue===accountKey(accessToken))return;
  accessToken=null;restoreEpoch++;accountChanged();
  if(event.newValue)void restoreSession().then(accountChanged).catch(()=>undefined);
};
const expired=()=>clearAccessToken();
window.addEventListener('storage',storageChanged);
window.addEventListener('pathwise:session-expired',expired);
if(import.meta.hot)import.meta.hot.dispose(()=>{channel?.close();window.removeEventListener('storage',storageChanged);window.removeEventListener('pathwise:session-expired',expired);});

let renewing:Promise<string>|null=null;
async function renewUnlocked(){
  const previous=accessToken;
  if(!previous||!ownsBrowserSession(previous))throw new SessionAccountChangedError('Your account changed. Sign in again.');
  const response=await grant();
  if(!sameAccount(previous,response.data.accessToken)||!sameAccount(previous,accessToken)||!ownsBrowserSession(previous))throw new SessionAccountChangedError('Your account changed. Sign in again.');
  setAccessToken(response.data.accessToken);return response.data.accessToken;
}
function renew(){
  if(!renewing)renewing=withSessionLock(renewUnlocked).finally(()=>{renewing=null;});return renewing;
}
export const api:AxiosInstance=axios.create({baseURL:API_BASE+'/api/v1',headers:{'Content-Type':'application/json'},timeout:15000,withCredentials:true});
export async function signOut(all=false){
  const intended=accessToken;
  try{
    await withSessionLock(async()=>{
      if(!sameAccount(intended,accessToken)||!ownsBrowserSession(intended))throw new SessionAccountChangedError('Account changed');
      try{await api.post(all?'/auth/logout-all':'/auth/logout',{});}catch(error){
        if(all&&axios.isAxiosError(error)&&error.response?.status===401){await renewUnlocked();await api.post('/auth/logout-all',{});}else throw error;
      }
      clearAccessToken();
    });window.location.hash='Home';window.location.reload();
  }catch{window.dispatchEvent(new CustomEvent('pathwise:session-error',{detail:'Sign-out could not be confirmed. Check your connection and try again.'}));}
}
api.interceptors.request.use(config=>{
  const bound=config as SessionRequest;
  if(accessToken&&!ownsBrowserSession(accessToken))throw new axios.CanceledError('Your account changed in another tab.');
  if(bound.accountBound&&!sameAccount(accessToken,bound.accountToken??null))throw new axios.CanceledError('Your account changed. Retry from the current account.');
  bound.accountBound=true;bound.accountToken=accessToken;
  if(accessToken)config.headers.Authorization='Bearer '+accessToken;return config;
});
api.interceptors.response.use(response=>{
  const config=response.config as SessionRequest;
  if(config.accountBound&&(!sameAccount(config.accountToken??null,accessToken)||accessToken&&!ownsBrowserSession(accessToken)))throw new axios.CanceledError('Your account changed.');return response;
},async(error:AxiosError)=>{
  const config=error.config as SessionRequest|undefined;
  if(config?.accountBound&&(!sameAccount(config.accountToken??null,accessToken)||accessToken&&!ownsBrowserSession(accessToken)))return Promise.reject(new axios.CanceledError('Your account changed.'));
  if(error.response?.status===401&&config&&!config.url?.startsWith('/auth/')&&!config.sessionRetried&&accessToken){
    try{const access=await renew();config.sessionRetried=true;config.headers.Authorization='Bearer '+access;return await api.request(config);}catch(refreshError){
      if(!sameAccount(config.accountToken??null,accessToken))return Promise.reject(new axios.CanceledError('Your account changed.'));
      if(!(refreshError instanceof SessionAccountChangedError)&&(!axios.isAxiosError(refreshError)||refreshError.response?.status!==401))return Promise.reject(refreshError);
    }
  }
  if(error.response?.status===401&&!config?.url?.startsWith('/auth/')&&accessToken){clearAccessToken();window.dispatchEvent(new Event('pathwise:session-expired'));}
  const text=(error.response?.data as {message?:string})?.message||error.message||'Unknown error';console.error('API error:',text,error.response?.status);return Promise.reject(error);
});
