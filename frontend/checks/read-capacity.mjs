import assert from 'node:assert/strict';
import {randomUUID,randomBytes} from 'node:crypto';
import {writeFile,mkdir} from 'node:fs/promises';
import {performance} from 'node:perf_hooks';
const origin=process.env.CAPACITY_BASE_URL||'http://127.0.0.1:8080';
assert(/^http:\/\/127\.0\.0\.1:(8080|18080)$/.test(origin),'Run only against the owned local API fixture.');
const email=`capacity-${randomUUID()}@example.test`,password=randomBytes(24).toString('base64')+'aA1!';
let token;const observations=[];
async function call(path,options={}){const start=performance.now();const response=await fetch(origin+'/api/v1'+path,{...options,headers:{'Content-Type':'application/json',...(options.private?{Authorization:`Bearer ${token}`}:{})},signal:AbortSignal.timeout(15000)});const body=await response.text();return{status:response.status,body,ms:performance.now()-start};}
try{
  const registered=await call('/auth/register',{method:'POST',body:JSON.stringify({email,password,name:'Owned capacity fixture'})});assert.equal(registered.status,200);token=JSON.parse(registered.body).accessToken;
  assert.equal((await call('/resumes',{private:true,method:'POST',body:JSON.stringify({title:'Owned read fixture',content:'Experience\n- Prepared supplier reports.'})})).status,200);
  const catalog=await call('/jobs/search?location=India&limit=1');assert.equal(catalog.status,200);const catalogCount=JSON.parse(catalog.body).totalElements;
  let next=0;const paths=['/jobs/search?location=India&limit=24','/jobs/suggestions?query=Java&field=keyword','/jobs/search?location=India&limit=24&offset=24','/resumes','/workspace/items','/applications'];
  const started=performance.now();
  await Promise.all(Array.from({length:8},async()=>{
    while(next<96){
      const index=next++,path=paths[index%paths.length],operation=path.split('?')[0],began=performance.now();
      try{
        const value=await call(path,{private:index%6>=3});
        observations.push({operation,status:value.status,ms:Math.round(value.ms)});
      }catch(error){
        observations.push({operation,status:0,ms:Math.round(performance.now()-began),error:error.name});
      }
    }
  }));
  if(observations.some(value=>value.status!==200)){
    console.error(JSON.stringify({failures:observations.filter(value=>value.status!==200)}));
  }
  const elapsed=performance.now()-started;assert(observations.every(value=>value.status===200),'A bounded read journey failed. Inspect status counts, never private response bodies.');const times=observations.map(value=>value.ms).sort((a,b)=>a-b);const result={requests:observations.length,concurrency:8,indiaCatalogRows:catalogCount,elapsedMs:Math.round(elapsed),medianMs:times[Math.floor(times.length*.5)],p95Ms:times[Math.floor(times.length*.95)],maxMs:times.at(-1),statusCounts:Object.fromEntries([...new Set(observations.map(value=>value.status))].map(status=>[status,observations.filter(value=>value.status===status).length])),qualification:'Bounded local observation; not a hosting capacity or 60-fps certification.'};assert(result.p95Ms<15000,'Read p95 exceeded the fixture timeout.');await mkdir('../target',{recursive:true});await writeFile('../target/read-capacity-'+new URL(origin).port+'.json',JSON.stringify(result,null,2));console.log(JSON.stringify(result));
}finally{if(token){const deleted=await call('/account/delete',{private:true,method:'POST',body:JSON.stringify({password,confirmation:'DELETE MY ACCOUNT'})});assert.equal(deleted.status,204,'The owned capacity account must be removed.');}}
