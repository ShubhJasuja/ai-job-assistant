import axios, { AxiosInstance, AxiosError, InternalAxiosRequestConfig } from 'axios';

const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '');

export const api: AxiosInstance = axios.create({
  baseURL: `${API_BASE}/api/v1`,
  headers: { 'Content-Type': 'application/json' },
  timeout: 15000,
  withCredentials:true,
});
type SessionRequest=InternalAxiosRequestConfig&{sessionRetried?:boolean;accountBound?:boolean;accountToken?:string|null};

export function sameAccount(a:string|null,b:string|null){
  if(!a||!b)return a===b;
  if(a===b)return true;
  try{const identity=(token:string)=>{const c=JSON.parse(atob(token.split('.')[1].replace(/-/g,'+').replace(/_/g,'/')));return c.sub?`${c.userId||''}:${c.sub}`:null;};const left=identity(a);return !!left&&left===identity(b);}catch{return false;}
}
export async function withSessionLock<T>(action:()=>Promise<T>):Promise<T>{return await (navigator.locks?navigator.locks.request('pathwise-account-session',action):action());}
let renewing:Promise<string>|null=null;
class SessionAccountChangedError extends Error {}
async function renewUnlocked(){
  const previous=localStorage.getItem('jwt_token');
  const response=await axios.post<{accessToken:string}>(`${API_BASE}/api/v1/auth/refresh`,{},{withCredentials:true,timeout:15000});
  if(!sameAccount(previous,response.data.accessToken)||!sameAccount(previous,localStorage.getItem('jwt_token')))throw new SessionAccountChangedError('Your account changed. Sign in again.');
  localStorage.setItem('jwt_token',response.data.accessToken);localStorage.removeItem('refresh_token');return response.data.accessToken;
}
function renew(){
  if(!renewing)renewing=withSessionLock(renewUnlocked).finally(()=>{renewing=null;});
  return renewing;
}
export async function signOut(all=false){
  const intended=localStorage.getItem('jwt_token');
  try{await withSessionLock(async()=>{
    if(!sameAccount(intended,localStorage.getItem('jwt_token')))throw new Error('Account changed');
    try{await api.post(all?'/auth/logout-all':'/auth/logout',{});}catch(error){if(all&&axios.isAxiosError(error)&&error.response?.status===401){await renewUnlocked();await api.post('/auth/logout-all',{});}else throw error;}
    localStorage.removeItem('jwt_token');localStorage.removeItem('refresh_token');
  });window.location.hash='Home';window.location.reload();}
  catch{window.dispatchEvent(new CustomEvent('pathwise:session-error',{detail:'Sign-out could not be confirmed. Check your connection and try again.'}));}
}

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('jwt_token');
  const bound=config as SessionRequest;
  if(bound.accountBound&&!sameAccount(token,bound.accountToken??null))throw new axios.CanceledError('Your account changed. Retry from the current account.');
  bound.accountBound=true;bound.accountToken=token;
  if (token && config.headers) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

api.interceptors.response.use(
  (r) => {const config=r.config as SessionRequest;if(config.accountBound&&!sameAccount(config.accountToken??null,localStorage.getItem('jwt_token')))throw new axios.CanceledError('Your account changed.');return r;},
  async (err: AxiosError) => {
    const config=err.config as SessionRequest|undefined;
    if(config?.accountBound&&!sameAccount(config.accountToken??null,localStorage.getItem('jwt_token')))return Promise.reject(new axios.CanceledError('Your account changed.'));
    if(err.response?.status===401&&config&&!config.url?.startsWith('/auth/')&&!config.sessionRetried&&localStorage.getItem('jwt_token')){
      try{const access=await renew();config.sessionRetried=true;config.headers.Authorization=`Bearer ${access}`;return await api.request(config);}catch(refreshError){
        if(!sameAccount(config.accountToken??null,localStorage.getItem('jwt_token')))return Promise.reject(new axios.CanceledError('Your account changed.'));
        if(!(refreshError instanceof SessionAccountChangedError)&&(!axios.isAxiosError(refreshError)||refreshError.response?.status!==401))return Promise.reject(refreshError);
      }
    }
    if (err.response?.status === 401 && !err.config?.url?.startsWith('/auth/') && localStorage.getItem('jwt_token')) { localStorage.removeItem('jwt_token'); localStorage.removeItem('refresh_token'); window.dispatchEvent(new Event('pathwise:session-expired')); }
    const msg = (err.response?.data as { message?: string })?.message || err.message || 'Unknown error';
    console.error('API error:', msg, err.response?.status);
    return Promise.reject(err);
  }
);
