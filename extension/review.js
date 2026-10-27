import {validatePackage} from './package.js';
import {applicationForm} from './form-engine.js';
const $ = id => document.getElementById(id);
const tabId = Number(location.hash.slice(1));
let application, report, fieldAnswers = {}, pending = false;
const error = message => {$('error').textContent = message;};
const dirty = () => {$('consent').checked = false; $('fill').disabled = true; report = null;};
function entry(tag, text) {const node = document.createElement(tag); node.textContent = text; return node;}
async function run(work) {if (pending) return; pending = true; $('controls').disabled = true; error(''); $('status').textContent = 'Working on your requested action…'; try {await work();} catch (failure) {error(failure.message || 'This page could not be filled. Complete it manually.');} finally {pending = false; $('controls').disabled = false; $('status').textContent = '';}}
async function execute(mode, extra = {}) {
  const tab = await chrome.tabs.get(tabId);
  if (!tab.url || !tab.url.startsWith('https://')) throw Error('Open the reviewed HTTPS employer page and invoke Pathwise from its toolbar icon.');
  const results = await chrome.scripting.executeScript({target: {tabId}, func: applicationForm, args: [{mode, application, givenName: $('given').value.trim(), familyName: $('family').value.trim(), fieldAnswers, ...extra}]});
  if (!results[0]?.result) throw Error('The page refused access. Open the exact application tab and invoke Pathwise again.');
  if (results[0].result.error) throw Error(results[0].result.error);
  return results[0].result;
}
$('package').addEventListener('change', () => run(async () => {
  clear(false); const file = $('package').files[0]; if (!file) return;
  if (file.size > 12000000) throw Error('This package exceeds 12 MB.');
  application = await validatePackage(JSON.parse(await file.text()));
  $('given').value = application.candidate.details.given_name || ''; $('family').value = application.candidate.details.family_name || '';
  $('job').textContent = `${application.jobTitle} · ${application.employer}`; $('destination').textContent = application.destination;
  $('summary').replaceChildren();
  for (const [label, value] of [['Candidate', application.candidate.name], ['Email', application.candidate.email], ['Phone', application.candidate.phone || 'Not supplied'], ['Attachment', `${application.resume.name} · ${application.resume.contentType}`]]) $('summary').append(entry('dt', label), entry('dd', value));
  $('candidate').hidden = false;
}));
for (const id of ['given', 'family']) $(id).addEventListener('input', dirty);
$('inspect').addEventListener('click', () => run(async () => {
  if (!application) throw Error('Import your saved application package first.');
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
  $('report').hidden = false; $('outcome').hidden = true; $('consent').checked = false;
}));
$('consent').addEventListener('change', () => {$('fill').disabled = !report || !$('consent').checked;});
$('reinspect').addEventListener('click', () => $('inspect').click());
$('fill').addEventListener('click', () => run(async () => {
  if (!report || !$('consent').checked) throw Error('Inspect and explicitly approve the current fields first.');
  const token = report.token, selected = [...document.querySelectorAll('#fields input[data-index]:checked')].map(input => Number(input.dataset.index));
  if (!selected.length) throw Error('No supported empty fields were selected. Supply missing values, then inspect again.');
  dirty(); const outcome = await execute('fill', {token, selected, approved: true});
  $('outcome-message').textContent = outcome.message; $('results').replaceChildren(...outcome.results.map(result => entry('li', `${result.label}: ${result.status}`))); $('outcome').hidden = false; $('report').hidden = true;
}));
$('return').addEventListener('click', () => run(async () => {const tab = await chrome.tabs.update(tabId, {active: true}); await chrome.windows.update(tab.windowId, {focused: true});}));
function clear(resetFile = true) {application = undefined; report = undefined; fieldAnswers = {}; $('given').value = ''; $('family').value = ''; $('consent').checked = false; $('fill').disabled = true; for (const id of ['candidate', 'report', 'outcome']) $(id).hidden = true; for (const id of ['fields', 'summary', 'results']) $(id).replaceChildren(); for (const id of ['job','destination','notes','outcome-message']) $(id).textContent=''; if (resetFile) $('package').value = ''; error('');}
$('clear').addEventListener('click', () => clear());
window.addEventListener('pagehide', () => clear());
