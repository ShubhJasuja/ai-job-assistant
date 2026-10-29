/** Session-only Chrome port. No cookies, account tokens, host access or persisted candidate data. */
export function sessionConnection({connected,disconnected,ready}){
  let expected=null,port=null,expires=0;const waiting=new Map();
  function reset(message='The Pathwise connection closed.'){
    const previous=port;port=null;expires=0;for(const request of waiting.values()){clearTimeout(request.timer);request.reject(Error(message));}waiting.clear();if(previous)try{previous.disconnect();}catch{/* Already closed. */}disconnected(message);
  }
  function origin(raw){
    const url=new URL(raw);if(url.username||url.password||url.search||url.hash||url.pathname!=='/')throw Error('Enter the Pathwise website origin, without a path or account link.');
    const loopback=['localhost','127.0.0.1'].includes(url.hostname);if(url.protocol!=='https:'&&!(loopback&&url.protocol==='http:')||!loopback&&url.port&&url.port!=='443')throw Error('Use your HTTPS Pathwise website, or the local development address.');
    const allowed=chrome.runtime.getManifest().externally_connectable?.matches||[];
    if(!allowed.some(pattern=>{const value=new URL(pattern.replace(/\*$/,''));return value.protocol===url.protocol&&value.hostname===url.hostname;}))throw Error('This extension build is not configured for that Pathwise website. Use a build configured for its exact public origin.');
    return url.origin;
  }
  function begin(raw){
    reset();const site=origin(raw);expected={origin:site,nonce:[...crypto.getRandomValues(new Uint8Array(24))].map(value=>value.toString(16).padStart(2,'0')).join(''),expires:Date.now()+300000,used:false};
    return site+'/#account/browser-connect/'+chrome.runtime.id+'/'+expected.nonce;
  }
  const incoming=candidate=>{
    let sender;try{sender=new URL(candidate.sender?.url||'').origin;}catch{candidate.disconnect();return;}
    if(candidate.name!=='pathwise-autofill-v1'||!expected||expected.used||Date.now()>expected.expires||sender!==expected.origin||port){candidate.disconnect();return;}
    let authorized=false;const timer=setTimeout(()=>candidate.disconnect(),5000);
    candidate.onMessage.addListener(message=>{
      if(!authorized){
        if(!message||message.type!=='PAIR'||message.nonce!==expected?.nonce||expected.used||Date.now()>expected.expires){candidate.disconnect();return;}
        expected.used=true;authorized=true;clearTimeout(timer);port=candidate;expires=Date.now()+1800000;candidate.postMessage({type:'CONNECTED'});connected(sender);return;
      }
      if(!message||typeof message!=='object')return;
      if(message.type==='READY'){ready();return;}
      if(message.type==='RESULT'&&typeof message.requestId==='string'){
        const request=waiting.get(message.requestId);if(!request)return;clearTimeout(request.timer);waiting.delete(message.requestId);
        if(typeof message.error==='string')request.reject(Error(message.error));else request.resolve(message.data);
      }
    });
    candidate.onDisconnect.addListener(()=>{void chrome.runtime.lastError;clearTimeout(timer);if(port===candidate)reset();});
  };
  chrome.runtime.onConnectExternal.addListener(incoming);
  const heartbeat=setInterval(()=>{if(!port)return;if(Date.now()>=expires){reset('The connection expired. Connect Pathwise again.');return;}try{port.postMessage({type:'PING'});}catch{reset();}},15000);
  function request(type,data={}){
    if(!port||Date.now()>=expires)return Promise.reject(Error('Connect your signed-in Pathwise tab first.'));
    const requestId=crypto.randomUUID();return new Promise((resolve,reject)=>{const timer=setTimeout(()=>{waiting.delete(requestId);reject(Error('Pathwise did not respond. Check its open connection tab and retry.'));},110000);waiting.set(requestId,{resolve,reject,timer});try{port.postMessage({type,requestId,...data});}catch{clearTimeout(timer);waiting.delete(requestId);reject(Error('The connection closed. Connect Pathwise again.'));}});
  }
  return {begin,request,active:()=>!!port&&Date.now()<expires,disconnect:()=>{expected=null;reset();},close:()=>{clearInterval(heartbeat);chrome.runtime.onConnectExternal.removeListener(incoming);expected=null;reset();}};
}
