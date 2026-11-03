import {sessionConnection} from './session-connection.js';
import {validatePackage} from './package.js';
import {applicationForm} from './form-engine.js';

const $ = id => document.getElementById(id);
const hostedSites = ['job-boards.greenhouse.io', 'boards.greenhouse.io', 'jobs.lever.co'];
let tabId = Number(location.hash.slice(1)), queuedTab = null, previewUrl = '';
let application, report, fieldAnswers = {}, pending = false, phase = 'disconnected', recovery = 'refresh';

const copy = {
  disconnected: ['APPLICATION ASSISTANT', 'Less typing. More opportunity.', 'Fill application forms with your saved details and resume. You stay in control.'],
  connecting: ['CONNECT YOUR ACCOUNT', 'Continue in Pathwise', 'Approve the connection in the Pathwise tab that opened, then come back here.'],
  ready: ['READY', 'Ready when you are', 'Open a hosted Greenhouse or Lever application and click the Pathwise toolbar icon.'],
  detecting: ['CHECKING APPLICATION', 'Finding your form', 'Loading your confirmed details and checking which fields can be filled.'],
  detected: ['APPLICATION DETECTED', 'Ready to fill', 'Your saved details and resume, matched to this form. Nothing changes until you approve.'],
  filling: ['FILLING APPLICATION', 'Adding your details', 'Keep the employer page open. We’re filling only the fields you approved.'],
  review: ['REVIEW REQUIRED', 'A final check is yours', 'Your application has not been submitted. Review every field on the employer page.'],
  unsupported: ['SITE NOT SUPPORTED', 'This page needs a manual application', 'Autofill currently works on hosted Greenhouse and Lever forms. Custom career sites and embedded forms need manual completion.'],
  error: ['ACTION NEEDED', 'Let’s get you back on track', 'Your application has not been submitted. Follow the guidance below before trying again.'],
};
function setState(next) {
  phase = next;
  $('controls').dataset.state = next;
  const [label, title, description] = copy[next];
  $('state-label').textContent = label; $('title').textContent = title; $('description').textContent = description;
  $('idle').hidden = !!application || !['disconnected', 'connecting', 'ready', 'unsupported', 'error'].includes(next);
  $('connect').hidden = connection.active();
  $('show-page').hidden = !connection.active();
  $('ready-resume').hidden = !connection.active();
  $('report').hidden = next !== 'detected';
  $('outcome').hidden = next !== 'review';
  $('inspect').hidden = !application || next !== 'ready';
  $('busy').hidden = !pending || !['detecting', 'filling', 'connecting'].includes(next);
  $('busy-title').textContent = next === 'filling' ? 'Filling approved fields…' : next === 'connecting' ? 'Opening Pathwise…' : 'Checking the employer page…';
  $('busy-description').textContent = next === 'filling' ? 'Please keep both windows open.' : 'No fields are changed during this check.';
  $('status').textContent = title;
}
function connectionStatus(connected) {
  $('connection-status').textContent = connected ? 'Connected' : 'Not connected';
  $('connection-status').classList.toggle('connected', connected);
  $('settings-status').textContent = connected ? 'Your account is connected for this session.' : 'Connect your account to use your confirmed application details.';
  $('load').hidden = !connected; $('disconnect').hidden = !connected;
}
function resetError() { $('error').textContent = ''; $('error').hidden = true; $('settings-error').hidden = true; $('retry').hidden = true; }
function showError(failure) {
  const message = failure instanceof Error ? failure.message : String(failure);
  // Diagnostics stay local and behind Settings; never render provider/transport errors as primary copy.
  $('diagnostic').textContent = message.replace(/https?:\/\/[^\s]+/g, '[website address]').slice(0, 600);
  recovery = connection.active() ? 'refresh' : application ? 'inspect' : 'connect';
  let text = 'We couldn’t check this application. Try again, or complete it on the employer page.';
  if (phase === 'filling') { text = 'The fill could not be confirmed. Some fields may have changed. Check the employer page before trying again.'; recovery = 'page'; }
  else if (/unique application form was not found/.test(message)) {
    resetError(); setState('ready'); $('description').textContent = 'Open the application form on this employer page, then choose Check for application.'; return;
  } else if (/Open a supported hosted Greenhouse/.test(message)) {
    resetError(); setState('ready'); $('description').textContent = 'Open a specific job application on the employer page, then click the Pathwise toolbar icon.'; return;
  } else if (/hosted Greenhouse and Lever/.test(message)) { resetError(); setState('unsupported'); return; }
  else if (/closed or unavailable/.test(message)) { text = 'This job is no longer available. Choose another open role in Pathwise.'; recovery = 'page'; }
  else if (/sign-in/.test(message)) { text = 'Sign in on the employer page yourself, then open Pathwise from its toolbar icon again.'; recovery = 'page'; }
  else if (/page refused|Cannot access|cannot be scripted|No tab|tab was closed|No window|HTTPS employer|toolbar icon|tab with id/i.test(message)) { text = 'Open the employer application and click the Pathwise toolbar icon on that tab to allow access.'; recovery = 'page'; }
  else if (/expired|expiry/i.test(message)) { text = connection.active() ? 'These application details expired. Refresh them before filling.' : 'These details expired. Connect Pathwise again or import a fresh preparation in Settings.'; if (!connection.active()) recovery = 'settings'; }
  else if (/changed|different application|current application|replaced this field/i.test(message)) { text = 'The page or your details changed. Check the form again before approving another fill.'; }
  else if (/connect|connection|did not respond/i.test(message)) { text = 'Your Pathwise connection needs attention. Keep its tab open and reconnect if needed.'; }
  else if (/attachment|resume|Candidate details|confirmed|profile/i.test(message)) { text = 'Check your confirmed application details and default resume in Pathwise, then refresh here.'; recovery = 'portal'; }
  else if (/package|JSON|12 MB/i.test(message)) { text = 'This preparation file couldn’t be opened. Choose a fresh reviewed file from Pathwise in Settings.'; recovery = 'settings'; }
  setState('error');
  $('error').textContent = text; $('error').hidden = false;
  $('settings-error').textContent = text; $('settings-error').hidden = !$('settings').open;
  $('retry').hidden = recovery === 'connect';
  $('retry').textContent = {page:'Show employer page', portal:'Open Pathwise', settings:'Open Settings', refresh:'Refresh application', inspect:'Check form again'}[recovery] || 'Try again';
}
function entry(tag, text) { const node = document.createElement(tag); node.textContent = text; return node; }
function dirty() { report = null; $('fill').disabled = true; $('fill').textContent = 'Check updated answers first'; }
function updateFill() {
  const count = document.querySelectorAll('#fields input[data-index]:checked').length;
  $('fill').disabled = !report || !count;
  $('fill').textContent = count ? `Approve & fill ${count} fields` : 'No fields selected';
  $('manual-continue').hidden = !!count;
}
async function run(work, busyState) {
  if (pending) return;
  pending = true; $('controls').disabled = true; $('settings-controls').disabled = true; $('settings-open').disabled = true;
  resetError(); if (busyState) setState(busyState);
  try { await work(); } catch (failure) { showError(failure); }
  finally {
    pending = false; $('controls').disabled = false; $('settings-controls').disabled = false; $('settings-open').disabled = false; $('busy').hidden = true;
    if (queuedTab !== null) { const next = queuedTab; queuedTab = null; target(next); }
  }
}
async function execute(mode, extra = {}) {
  const tab = await chrome.tabs.get(tabId);
  if (!tab.url || !tab.url.startsWith('https://')) throw Error('Open the reviewed HTTPS employer page and invoke Pathwise from its toolbar icon.');
  const results = await chrome.scripting.executeScript({target:{tabId}, func:applicationForm, args:[{mode, application, givenName:$('given').value.trim(), familyName:$('family').value.trim(), fieldAnswers, ...extra}]});
  if (!results[0]?.result) throw Error('The page refused access. Open the exact application tab and invoke Pathwise again.');
  if (results[0].result.error) throw Error(results[0].result.error);
  return results[0].result;
}
async function display(value) {
  clear(false);
  application = await validatePackage(value);
  $('given').value = application.candidate.details.given_name || ''; $('family').value = application.candidate.details.family_name || '';
  $('job').textContent = application.jobTitle;
  $('employer').textContent = hostedSites.includes(application.employer) ? 'Employer-hosted application' : application.employer;
  $('destination').textContent = application.destination;
  $('provider').textContent = new URL(application.destination).hostname === 'jobs.lever.co' ? 'LEVER APPLICATION' : 'GREENHOUSE APPLICATION';
  $('resume-name').textContent = application.resume.name;
  $('resume-type').textContent = `${application.schemaVersion === 2 ? 'Confirmed default · ' : ''}${application.resume.contentType === 'application/pdf' ? 'PDF document' : 'Text document'}`;
  for (const [label, value] of [['Candidate',application.candidate.name], ['Email',application.candidate.email], ['Phone',application.candidate.phone || 'Not supplied']]) $('summary').append(entry('dt',label),entry('dd',value));
  $('candidate').hidden = false; $('name-settings').hidden = false; setState('ready');
}
function toggle(button, panel, show) {
  $(panel).hidden = !show; $(button).setAttribute('aria-expanded', String(show));
}
function openSettings() { if (!$('settings').open) $('settings').showModal(); }
$('settings-open').addEventListener('click', openSettings);
$('settings-close').addEventListener('click', () => $('settings').close());
$('settings').addEventListener('keydown', event => {
  if (event.key !== 'Tab') return;
  const controls = [...$('settings').querySelectorAll('button,input,select,textarea,a[href]')].filter(node => !node.matches(':disabled') && node.getClientRects().length);
  const next = event.shiftKey ? controls.at(-1) : controls[0];
  if (document.activeElement === (event.shiftKey ? controls[0] : controls.at(-1))) { event.preventDefault(); next?.focus(); }
});
$('advanced-toggle').addEventListener('click', () => toggle('advanced-toggle','advanced',$('advanced').hidden));
$('review-fields').addEventListener('click', () => toggle('review-fields','field-review',$('field-review').hidden));
$('review-results').addEventListener('click', () => toggle('review-results','results',$('results').hidden));
$('package').addEventListener('change', () => run(async () => {
  const file = $('package').files[0]; if (!file) return;
  if (file.size > 12000000) throw Error('This package exceeds 12 MB.');
  await display(JSON.parse(await file.text())); $('settings').close();
}));
for (const id of ['given','family']) $(id).addEventListener('input', () => { dirty(); $('report-summary').textContent = 'Details changed. Check updated answers before filling.'; });
async function inspectForm() {
  if (!application) throw Error('Connect Pathwise or import reviewed application details first.');
  dirty(); report = await execute('inspect'); $('fields').replaceChildren(); $('notes').textContent = report.notes.join(' ');
  for (const field of report.fields) {
    const row = entry('div',''); row.className = 'field'; row.dataset.manual = String(!field.ready && field.reason !== 'Existing value kept');
    const label = entry('label',`${field.label || 'Unlabelled field'}${field.required && !/\*/.test(field.label || '') ? ' · required' : ''}`); label.className = 'pick';
    const pick = document.createElement('input'); pick.type = 'checkbox'; pick.dataset.index = String(field.index); pick.checked = field.ready; pick.disabled = !field.ready; label.prepend(pick); row.append(label);
    if (!field.ready) row.append(entry('small',field.reason));
    pick.addEventListener('change',updateFill);
    if (field.type === 'file') row.append(entry('p',field.proposed || 'Attach manually'));
    else {
      const input = document.createElement(field.type === 'checkbox' || field.choices.length ? 'select' : field.type === 'textarea' ? 'textarea' : 'input'); input.setAttribute('aria-label',`Value for ${field.label || field.id}`);
      if (input.tagName === 'SELECT') { input.append(new Option('Choose your answer','')); for (const choice of field.type === 'checkbox' ? [{label:'Checked',value:'true'},{label:'Unchecked',value:'false'}] : field.choices) input.append(new Option(choice.label,choice.value)); }
      input.value = field.reason === 'Existing value kept' ? field.current : field.proposed; input.maxLength = 3000; input.disabled = field.reason === 'Existing value kept';
      input.addEventListener('input', () => { fieldAnswers[field.key] = input.value; dirty(); $('report-summary').textContent = 'Answers changed. Check updated answers before filling.'; }); row.append(input);
    }
    $('fields').append(row);
  }
  const ready = report.fields.filter(field => field.ready), kept = report.fields.filter(field => field.reason === 'Existing value kept'), manual = report.fields.filter(field => !field.ready && field.reason !== 'Existing value kept');
  $('report-summary').textContent = `${ready.length} fields ready${kept.length ? ` · ${kept.length} existing values kept` : ''}`;
  $('attention').hidden = !manual.length;
  $('attention-summary').textContent = `${manual.length} fields need your answers or manual review: ${manual.slice(0,3).map(field => field.label || 'Unlabelled field').join(', ')}${manual.length > 3 ? `, and ${manual.length-3} more` : ''}.`;
  $('review-fields').textContent = `Review ${report.fields.length} proposed fields`;
  updateFill(); setState('detected');
  if (!ready.length) {
    $('title').textContent = kept.length === report.fields.length ? 'Your details are already in place' : 'A few details need you';
    $('description').textContent = 'Review the fields below or complete this application on the employer page. Existing values are kept.';
  }
}
$('inspect').addEventListener('click', () => run(inspectForm,'detecting'));
$('reinspect').addEventListener('click', () => run(inspectForm,'detecting'));
$('fill').addEventListener('click', () => run(async () => {
  if (!report) throw Error('Review the current fields before approving this fill.');
  const packet = application, fields = report.fields, manualFields = fields.filter(field => !field.ready).length;
  const token = report.token, selected = [...document.querySelectorAll('#fields input[data-index]:checked')].map(input => Number(input.dataset.index));
  if (!selected.length) throw Error('No supported empty fields were selected. Supply missing values, then inspect again.');
  dirty();
  if (packet.schemaVersion === 2) {
    const checked = await connection.request('CHECK',{exportId:packet.exportId,payloadHash:packet.payloadHash,destination:(await chrome.tabs.get(tabId)).url});
    if (!checked?.valid || application !== packet || !connection.active()) throw Error('Request and review current application details before filling.');
  }
  const outcome = await execute('fill',{token,selected,approved:true});
  const filled = outcome.results.filter(result => result.status === 'Filled and checked').length;
  const skipped = fields.filter(field => field.reason !== 'Existing value kept' && !selected.includes(field.index));
  const uncertain = outcome.results.filter(result => result.status !== 'Filled and checked');
  $('outcome-message').textContent = `${filled} ${filled === 1 ? 'field' : 'fields'} filled and checked.`;
  $('outcome-attention').hidden = !skipped.length && !uncertain.length;
  const remaining = [...skipped,...uncertain];
  $('outcome-attention').textContent = `${skipped.length} skipped · ${uncertain.length} need verification${remaining.length ? ': ' + remaining.slice(0,3).map(field => field.label || 'Unlabelled field').join(', ') + (remaining.length > 3 ? `, and ${remaining.length-3} more` : '') : ''}. Complete these on the employer page.`;
  const resultNodes = [...outcome.results.map(result => { const node = entry('li',`${result.label}: ${result.status}`); node.dataset.success = String(result.status === 'Filled and checked'); return node; }), ...skipped.map(field => { const node = entry('li',`${field.label || 'Unlabelled field'}: Skipped — complete manually`); node.dataset.success = 'false'; return node; })];
  $('results').replaceChildren(...resultNodes); setState('review'); $('outcome-heading').focus();
  if (packet.schemaVersion === 2) try { await connection.request('REPORT',{exportId:packet.exportId,payloadHash:packet.payloadHash,destination:packet.destination,filledFields:filled,manualFields}); }
  catch { $('error').textContent = 'The fields were filled, but the activity report could not be saved. Review the employer page. No submission was recorded.'; $('error').hidden = false; }
},'filling'));
async function showEmployer() { const tab = await chrome.tabs.update(tabId,{active:true}); await chrome.windows.update(tab.windowId,{focused:true}); }
for (const id of ['return','show-page','manual-continue']) $(id).addEventListener('click', () => run(showEmployer));
function clear(resetFile = true) {
  if (previewUrl) { URL.revokeObjectURL(previewUrl); previewUrl = ''; }
  application = undefined; report = undefined; fieldAnswers = {}; $('given').value = ''; $('family').value = ''; $('fill').disabled = true;
  for (const id of ['candidate','name-settings','report','outcome']) $(id).hidden = true;
  for (const id of ['fields','summary','results']) $(id).replaceChildren();
  for (const id of ['job','employer','resume-name','resume-type','destination','notes','outcome-message','attention-summary','outcome-attention']) $(id).textContent = '';
  toggle('review-fields','field-review',false); toggle('review-results','results',false);
  if (resetFile) $('package').value = '';
  resetError(); setState(connection.active() ? 'ready' : 'disconnected');
}
$('clear').addEventListener('click', () => { clear(); $('diagnostic').textContent = 'No issues reported.'; $('settings').close(); });
window.addEventListener('pagehide', () => { connection.close(); clear(); });
const connection = sessionConnection({
  connected:origin => { connectionStatus(true); $('connection-origin').textContent = `Connected website: ${origin}`; $('settings').close(); setTimeout(() => void loadConnected(),0); },
  disconnected:message => { connectionStatus(false); $('connection-origin').textContent = ''; clear(); if (/expired/i.test(message)) $('description').textContent = 'Your session expired. Connect again to continue using your saved details.'; },
  ready:() => { resetError(); setTimeout(() => void loadConnected(),0); },
});
const configured = (chrome.runtime.getManifest().externally_connectable?.matches || []).map(pattern => new URL(pattern.replace(/\*$/,''))).find(url => !['localhost','127.0.0.1'].includes(url.hostname));
if (configured) $('site').value = configured.origin;
function target(id) { tabId = id; location.hash = String(id); clear(); if (connection.active()) void loadConnected(); }
chrome.runtime.onMessage.addListener((message,sender,respond) => { if (sender.id !== chrome.runtime.id || message?.type !== 'TARGET' || !Number.isInteger(message.tabId)) return; if (pending) queuedTab = message.tabId; else target(message.tabId); respond({received:true}); });
async function loadConnected() { return run(async () => {
  $('settings').close();
  const tab = await chrome.tabs.get(tabId); let url; try { url = new URL(tab.url); } catch { throw Error('Open the employer application and click the Pathwise toolbar icon.'); }
  clear(false);
  if (url.protocol !== 'https:' || !hostedSites.includes(url.hostname)) throw Error('This release supports hosted Greenhouse and Lever application pages.');
  setState('detecting'); const value = await connection.request('PACKAGE',{destination:url.href}); await display(value);
  if (tab.title && !tab.title.includes(url.hostname)) $('job').textContent = tab.title;
  setState('detecting'); await inspectForm();
},'detecting'); }
$('connect').addEventListener('click', () => run(async () => { const url = connection.begin($('site').value.trim()); setState('connecting'); await chrome.tabs.create({url}); },'connecting'));
$('load').addEventListener('click', () => void loadConnected());
$('disconnect').addEventListener('click', () => { connection.disconnect(); $('settings').close(); });
$('retry').addEventListener('click', () => {
  if (recovery === 'settings') openSettings();
  else if (recovery === 'page') void run(showEmployer);
  else if (recovery === 'portal') void run(() => chrome.tabs.create({url:new URL($('site').value).origin}));
  else if (connection.active()) void loadConnected();
  else if (application) void run(inspectForm,'detecting');
});
$('view-resume').addEventListener('click', () => {
  if (!application) return;
  if (previewUrl) URL.revokeObjectURL(previewUrl);
  const bytes = Uint8Array.from(atob(application.resume.base64),character => character.charCodeAt(0)); previewUrl = URL.createObjectURL(new Blob([bytes],{type:application.resume.contentType})); window.open(previewUrl,'_blank','noopener');
});
setState('disconnected');
