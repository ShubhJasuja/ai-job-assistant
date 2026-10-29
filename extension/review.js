import {sessionConnection} from './session-connection.js';
import {validatePackage} from './package.js';
import {applicationForm} from './form-engine.js';
const $ = id => document.getElementById(id);
let tabId = Number(location.hash.slice(1)), queuedTab=null, previewUrl='';
let application, report, fieldAnswers = {}, pending = false;
const error = message => {$('error').textContent = message;};
const dirty = () => {$('consent').checked = false; $('fill').disabled = true; report = null;};
function entry(tag, text) {const node = document.createElement(tag); node.textContent = text; return node;}
async function run(work) {if (pending) return; pending = true; $('controls').disabled = true; error(''); $('status').textContent = 'Working on your requested action…'; try {await work();} catch (failure) {error(failure.message || 'This page could not be filled. Complete it manually.');} finally {pending = false; $('controls').disabled = false; $('status').textContent = '';if(queuedTab!==null){const next=queuedTab;queuedTab=null;target(next);}}}
async function execute(mode, extra = {}) {
  const tab = await chrome.tabs.get(tabId);
  if (!tab.url || !tab.url.startsWith('https://')) throw Error('Open the reviewed HTTPS employer page and invoke Pathwise from its toolbar icon.');
  const results = await chrome.scripting.executeScript({target: {tabId}, func: applicationForm, args: [{mode, application, givenName: $('given').value.trim(), familyName: $('family').value.trim(), fieldAnswers, ...extra}]});
  if (!results[0]?.result) throw Error('The page refused access. Open the exact application tab and invoke Pathwise again.');
  if (results[0].result.error) throw Error(results[0].result.error);
  return results[0].result;
}
async function display(value){clear(false);$('candidate').open=true;
  application = await validatePackage(value);
  $('given').value = application.candidate.details.given_name || ''; $('family').value = application.candidate.details.family_name || '';
  $('job').textContent = `${application.jobTitle} · ${application.employer}`; $('destination').textContent = application.destination;
  $('summary').replaceChildren();
  for (const [label, value] of [['Candidate', application.candidate.name], ['Email', application.candidate.email], ['Phone', application.candidate.phone || 'Not supplied'], ['Attachment', `${application.resume.name} · ${application.resume.contentType}`]]) $('summary').append(entry('dt', label), entry('dd', value));
  $('candidate').hidden = false;
}
$('package').addEventListener('change',()=>run(async()=>{const file=$('package').files[0];if(!file)return;if(file.size>12000000)throw Error('This package exceeds 12 MB.');await display(JSON.parse(await file.text()));}));
for (const id of ['given', 'family']) $(id).addEventListener('input', dirty);
async function inspectForm(){
  if (!application) throw Error('Connect Pathwise or import reviewed application details first.');
  dirty(); report = await execute('inspect'); $('fields').replaceChildren(); $('notes').textContent = report.notes.join(' ');
  for (const field of report.fields) {
    const row = entry('div', ''); row.className = 'field';
    const label = entry('label', `${field.label || 'Unlabelled field'}${field.required ? ' · required' : ''}`); label.className = 'pick';
    const pick = document.createElement('input'); pick.type = 'checkbox'; pick.dataset.index = String(field.index); pick.checked = field.ready; pick.disabled = !field.ready; label.prepend(pick); row.append(label, entry('small', field.reason));
    if (field.type === 'file') row.append(entry('p', field.proposed || 'Attach manually'));
    else {
      const input = document.createElement(field.type === 'checkbox' || field.choices.length ? 'select' : 'textarea'); input.setAttribute('aria-label', `Value for ${field.label || field.id}`);
      if (input.tagName === 'SELECT') {input.append(new Option('Choose your answer', '')); for (const choice of field.type === 'checkbox' ? [{label: 'Checked', value: 'true'}, {label: 'Unchecked', value: 'false'}] : field.choices) input.append(new Option(choice.label, choice.value));}
      input.value = field.reason === 'Existing value kept' ? field.current : field.proposed; input.maxLength = 3000; input.disabled = field.reason === 'Existing value kept';
      input.addEventListener('input', () => {fieldAnswers[field.key] = input.value; dirty();}); row.append(input);
    }
    $('fields').append(row);
  }
  $('report-summary').textContent=`${report.fields.filter(field=>field.ready).length} fields ready · ${report.fields.filter(field=>!field.ready).length} need manual review`;if(application.schemaVersion===2)$('candidate').open=false;
  $('report').hidden = false; $('outcome').hidden = true; $('consent').checked = false;
}
$('inspect').addEventListener('click',()=>run(inspectForm));
$('consent').addEventListener('change', () => {$('fill').disabled = !report || !$('consent').checked;});
$('reinspect').addEventListener('click', () => $('inspect').click());
$('fill').addEventListener('click', () => run(async () => {
  if (!report || !$('consent').checked) throw Error('Inspect and explicitly approve the current fields first.');
  const packet=application,manualFields=report.fields.filter(field=>!field.ready).length;
  const token = report.token, selected = [...document.querySelectorAll('#fields input[data-index]:checked')].map(input => Number(input.dataset.index));
  if (!selected.length) throw Error('No supported empty fields were selected. Supply missing values, then inspect again.');
  dirty();if(packet.schemaVersion===2){const checked=await connection.request('CHECK',{exportId:packet.exportId,payloadHash:packet.payloadHash,destination:(await chrome.tabs.get(tabId)).url});if(!checked?.valid||application!==packet||!connection.active())throw Error('Request and review current application details before filling.');}
  const outcome = await execute('fill', {token, selected, approved: true});
  $('outcome-message').textContent = outcome.message; $('results').replaceChildren(...outcome.results.map(result => entry('li', `${result.label}: ${result.status}`))); $('outcome').hidden = false; $('report').hidden = true;
  if(packet.schemaVersion===2)try{await connection.request('REPORT',{exportId:packet.exportId,payloadHash:packet.payloadHash,destination:packet.destination,filledFields:outcome.results.filter(result=>result.status==='Filled and checked').length,manualFields});}catch{error('Check the employer page. The fill report could not be saved in Pathwise; no submission was recorded.');}
}));
$('return').addEventListener('click', () => run(async () => {const tab = await chrome.tabs.update(tabId, {active: true}); await chrome.windows.update(tab.windowId, {focused: true});}));
function clear(resetFile = true) {if(previewUrl){URL.revokeObjectURL(previewUrl);previewUrl='';}application = undefined; report = undefined; fieldAnswers = {}; $('given').value = ''; $('family').value = ''; $('consent').checked = false; $('fill').disabled = true; for (const id of ['candidate', 'report', 'outcome']) $(id).hidden = true; for (const id of ['fields', 'summary', 'results']) $(id).replaceChildren(); for (const id of ['job','destination','notes','outcome-message']) $(id).textContent=''; if (resetFile) $('package').value = ''; error('');}
$('clear').addEventListener('click', () => clear());
window.addEventListener('pagehide', () => {connection.close();clear();});

const connection=sessionConnection({
  connected:origin=>{$('connection-setup').open=false;$('connection-status').textContent=`Connected to ${origin}. Your account tokens stay in Pathwise.`;$('load').hidden=false;$('disconnect').hidden=false;setTimeout(()=>void loadConnected(),0);},
  disconnected:message=>{$('connection-status').textContent=message;$('load').hidden=true;$('disconnect').hidden=true;clear();},
  ready:()=>{error('');setTimeout(()=>void loadConnected(),0);},
});
const configured=(chrome.runtime.getManifest().externally_connectable?.matches||[]).map(pattern=>new URL(pattern.replace(/\*$/,''))).find(url=>!['localhost','127.0.0.1'].includes(url.hostname));if(configured)$('site').value=configured.origin;
function target(id){tabId=id;location.hash=String(id);clear();if(connection.active())void loadConnected();}
chrome.runtime.onMessage.addListener((message,sender,respond)=>{if(sender.id!==chrome.runtime.id||message?.type!=='TARGET'||!Number.isInteger(message.tabId))return;if(pending)queuedTab=message.tabId;else target(message.tabId);respond({received:true});});
async function loadConnected(){return run(async()=>{
  const tab=await chrome.tabs.get(tabId);let url;try{url=new URL(tab.url);}catch{throw Error('Open the employer application and click the Pathwise toolbar icon.');}
  if(url.protocol!=='https:'||!['job-boards.greenhouse.io','boards.greenhouse.io','jobs.lever.co'].includes(url.hostname))throw Error('This release fills supported hosted Greenhouse and Lever pages. Open that employer application first.');
  clear(false);const value=await connection.request('PACKAGE',{destination:url.href});await display(value);if(tab.title)$('job').textContent=tab.title;await inspectForm();
});}
$('connect').addEventListener('click',()=>run(async()=>{const url=connection.begin($('site').value.trim());await chrome.tabs.create({url});$('connection-status').textContent='Review and approve the connection in the Pathwise tab that opened.';}));
$('load').addEventListener('click',()=>void loadConnected());$('disconnect').addEventListener('click',()=>connection.disconnect());
$('view-resume').addEventListener('click',()=>{if(!application)return;if(previewUrl)URL.revokeObjectURL(previewUrl);const bytes=Uint8Array.from(atob(application.resume.base64),character=>character.charCodeAt(0));previewUrl=URL.createObjectURL(new Blob([bytes],{type:application.resume.contentType}));window.open(previewUrl,'_blank','noopener');});
