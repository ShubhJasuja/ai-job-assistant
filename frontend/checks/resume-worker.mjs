import assert from 'node:assert/strict';
import {createHash,createHmac,randomUUID} from 'node:crypto';
import {mkdir,writeFile} from 'node:fs/promises';
const origin=process.env.PDF_WORKER_TEST_ORIGIN,key=process.env.RESUME_PDF_WORKER_SECRET;
assert(origin&&['127.0.0.1','pdf-worker'].includes(new URL(origin).hostname),'Use the owned private worker fixture.');assert(key);
const hash=bytes=>createHash('sha256').update(bytes).digest('hex');
const sign=(kind,time,nonce,digest)=>createHmac('sha256',key).update([kind,'/render',time,nonce,digest].join('\n')).digest('hex');
function signed(input){const body=Buffer.from(JSON.stringify(input)),time=String(Math.floor(Date.now()/1000)),nonce=randomUUID();return{body,headers:{'Content-Type':'application/json','X-Pdf-Time':time,'X-Pdf-Nonce':nonce,'X-Pdf-Hash':hash(body),'X-Pdf-Signature':sign('POST',time,nonce,hash(body))}};}
async function send(packet,expected){const response=await fetch(origin+'/render',{method:'POST',...packet,signal:AbortSignal.timeout(100000)}),bytes=Buffer.from(await response.arrayBuffer());assert.equal(response.status,expected);if(expected!==403)assert.equal(response.headers.get('X-Pdf-Signature'),sign('RESPONSE',packet.headers['X-Pdf-Time'],packet.headers['X-Pdf-Nonce'],hash(bytes)));return JSON.parse(bytes);}
const original=String.raw`\documentclass[10pt]{article}
\usepackage[margin=0.8in]{geometry}
\usepackage[hidelinks]{hyperref}
\begin{document}
\section*{Asha Example}
\section*{Experience}
\begin{itemize}\item Created Java reporting tools for Q\&A.\end{itemize}
\href{https://example.test}{Project notes}
\end{document}`;
const before=signed({originalSource:original,tailoredSource:original,intended:'- Created Java reporting tools for Q&A.'});
const baseline=await send(before,200);assert.equal(baseline.pages,1);assert.match(baseline.text,/Created Java/);await send(before,403);
const tailored=original.replace('Created Java','Developed Java');const after=await send(signed({originalSource:original,tailoredSource:tailored,intended:'- Developed Java reporting tools for Q&A.'}),200);assert.equal(after.pages,baseline.pages);assert.match(after.text,/Developed Java/);assert.doesNotMatch(after.text,/Created Java/);
await send(signed({originalSource:'\\documentclass{article}\\begin{document}\\unknowncommand\\end{document}',tailoredSource:original,intended:'- Created Java reporting tools for Q&A.'}),422);
const corrupt=signed({originalSource:original,tailoredSource:original,intended:'- Created Java reporting tools for Q&A.'});corrupt.headers['X-Pdf-Signature']='0'.repeat(64);await send(corrupt,403);
const output=process.env.PDF_WORKER_TEST_OUTPUT||'../target/hosted-pdf-tests';await mkdir(output,{recursive:true});for(const [name,value] of [['original',baseline],['tailored',after]]){const bytes=Buffer.from(value.bytes,'base64');assert.equal(bytes.subarray(0,5).toString(),'%PDF-');await writeFile(output+'/'+name+'.pdf',bytes);}
console.log('Owned PDF worker passed: actual original/tailored compilation, signed output, page/text validation, malformed-source recovery and replay/tamper rejection.');
