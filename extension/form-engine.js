/** Serialized into Chrome's isolated world. Never submits, fetches, reads cookies or executes page-provided code. */
export async function applicationForm(request) {
  try {
  const normal = text => String(text || '').normalize('NFKC').toLowerCase().replace(/[^\p{L}\p{M}\p{N}]/gu, '');
  const canonical = raw => {
    const url = new URL(raw);
    for (const key of [...url.searchParams.keys()]) if (/^utm_/.test(key) || key === 'gh_src' || key === 'lever-source') url.searchParams.delete(key);
    url.searchParams.sort(); url.hash = ''; url.pathname = url.pathname.replace(/\/$/, ''); return url.href;
  };
  const digest = async value => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(JSON.stringify(value))))].map(n => n.toString(16).padStart(2, '0')).join('');
  if (!['job-boards.greenhouse.io', 'boards.greenhouse.io', 'jobs.lever.co'].includes(location.hostname) || location.protocol !== 'https:') throw Error('This release supports hosted Greenhouse and Lever application pages. Open the reviewed hosted application URL.');
  if (location.hostname.includes('greenhouse') && new URL(location.href).searchParams.get('error') === 'true' && !location.pathname.includes('/jobs/') && /job.*(?:no longer open|no longer available|not found)/i.test(document.body.textContent)) throw Error('The employer reports this job is closed or unavailable. Choose an open posting in Pathwise.');
  if (canonical(location.href) !== canonical(request.application.destination)) throw Error('This is a different application URL. Open the exact employer destination reviewed in Pathwise.');
  if (Date.parse(request.application.expiresAt) <= Date.now()) throw Error('Your application package expired. Export a fresh package.');
  const visible = el => el.getClientRects().length > 0 && getComputedStyle(el).visibility !== 'hidden' && getComputedStyle(el).opacity !== '0' && el.getAttribute('aria-hidden') !== 'true';
  if ([...document.querySelectorAll('input[type=password]')].some(visible)) throw Error('Complete employer sign-in yourself before filling.');
  const forms = [...document.querySelectorAll('form')].filter(form => form.querySelector('input[type=file]') && form.querySelector('#email,input[type=email],input[name=email]'));
  if (forms.length !== 1) throw Error('A unique application form was not found. Embedded or unavailable forms need manual completion.');
  const form = forms[0];
  const controls = [...form.querySelectorAll('input,textarea,select')].filter(el => !el.disabled && !['hidden', 'submit', 'button', 'reset', 'password'].includes(el.type) && (visible(el) || el.type === 'file'));
  if (controls.length > 150) throw Error('This form exceeds the supported field limit.');
  const label = el => ([...(el.labels || [])].map(l => l.textContent).join(' ') || el.getAttribute('aria-label') || el.name || el.id).replace(/\s+/g, ' ').trim().slice(0, 300);
  const describe = el => ({name: el.name, id: el.id, type: el.type, tag: el.tagName, label: label(el), role: el.getAttribute('role'), required: el.required || el.getAttribute('aria-required') === 'true' || /\*\s*$/.test(label(el)), choices: el.tagName === 'SELECT' ? [...el.options].slice(0, 500).map(o => ({value: o.value, label: o.textContent})) : []});
  const candidate = request.application.candidate, answers = request.application.answers, details = candidate.details;
  const valueFor = descriptor => {
    const key = JSON.stringify([descriptor.id, descriptor.name, descriptor.label, descriptor.type]);
    if (Object.hasOwn(request.fieldAnswers || {}, key)) return String(request.fieldAnswers[key]).slice(0, 3000);
    const aliases = {firstname: request.givenName, givenname: request.givenName, lastname: request.familyName, familyname: request.familyName, fullname: candidate.name, name: candidate.name, email: candidate.email, emailaddress: candidate.email, phone: candidate.phone, phonenumber: candidate.phone, telephone: candidate.phone, mobile: candidate.phone, coverletter: request.application.coverLetter, linkedin: details.linkedin, linkedinprofile: details.linkedin, linkedinurl: details.linkedin, github: details.github, githuburl: details.github, portfolio: details.portfolio, website: details.portfolio, currentlocation: details.location, city: details.location};
    const answer = Object.entries(answers).filter(([key]) => normal(key) && [descriptor.name.replace(/^answer_/, ''), descriptor.id.replace(/^answer_/, ''), descriptor.label.replace(/\*$/, '').trim()].some(identity => normal(identity) && normal(identity) === normal(key)));
    if (answer.length === 1) return answer[0][1];
    if (location.hostname.includes('greenhouse') && descriptor.id === 'country' && descriptor.role === 'combobox' && details.phone_country) return details.phone_country;
    if (location.hostname === 'jobs.lever.co') {const known={urlslinkedin:details.linkedin,urlsgithub:details.github,urlsportfolio:details.portfolio,location:details.location,comments:request.application.coverLetter};const key=normal(descriptor.name);if(Object.hasOwn(known,key)&&known[key])return known[key];}
    for (const identity of [descriptor.id, descriptor.name, descriptor.label]) { const key = normal(identity); if (!Object.hasOwn(aliases, key)) continue; const value = aliases[key]; if (value != null && value !== '') return value; }
    return null;
  };
  const fields = controls.map((el, index) => {
    const descriptor = describe(el), identity = [el.id, el.name, descriptor.label].map(normal);
    const resume = el.type === 'file' && identity.some(key => ['resume', 'resumeupload', 'resumecv', 'cv'].includes(key));
    const proposed = resume ? request.application.resume.name : valueFor(descriptor);
    const customCurrent = el.getAttribute('role') === 'combobox' && (el.closest('[class*="control"]') || el.parentElement.parentElement).querySelector('[class*="singleValue"],[class*="single-value"]')?.textContent.trim();
    const existing = el.type === 'file' ? el.files.length > 0 : el.type === 'radio' ? [...form.querySelectorAll('input[type=radio]')].some(other=>other.name===el.name&&other.checked) : el.type === 'checkbox' ? el.checked : !!el.value || !!customCurrent;
    let reason = proposed == null ? 'Needs your answer' : existing ? 'Existing value kept' : 'Ready to fill';
    if (el.getAttribute('role') === 'combobox' && !proposed) reason = 'Enter the exact dropdown option you want';
    if (el.type === 'file' && !resume) reason = 'Attach this document manually';
    if (resume && el.accept && !el.accept.split(',').some(type => { type = type.trim().toLowerCase(); return type === request.application.resume.contentType || type === '.' + request.application.resume.name.split('.').pop().toLowerCase() || type === '*/*'; })) reason = 'This employer does not accept the selected attachment type';
    if (el.tagName === 'SELECT' && proposed != null && !descriptor.choices.some(option => option.value === proposed || normal(option.label) === normal(proposed))) reason = 'No exact dropdown option matches your answer';
    if (el.tagName === 'SELECT' && el.multiple) reason = 'Choose multiple selections yourself on the employer page';
    if (el.tagName === 'SELECT' && el.options.length > 500) reason = 'This dropdown exceeds the supported option limit';
    if (el.type === 'checkbox' && proposed != null && !['true', 'false'].includes(proposed)) reason = 'Confirm this checkbox yourself';
    if (el.type === 'radio' && proposed != null && proposed !== el.value && normal(proposed) !== normal(descriptor.label)) reason = 'Other radio option';
    if (!descriptor.id && !descriptor.name && !descriptor.label) reason = 'Complete unlabelled fields directly on the employer page';
    if (/captcha|verification\s*code|security\s*code/i.test([descriptor.id,descriptor.name,descriptor.label].join(' ')) || el.autocomplete === 'one-time-code') reason = 'Complete verification yourself on the employer page';
    const current = el.type === 'file' ? [...el.files].map(file=>file.name).join(', ') : ['checkbox','radio'].includes(el.type) ? String(el.checked) : customCurrent || el.value;
    return {index, key: JSON.stringify([descriptor.id, descriptor.name, descriptor.label, descriptor.type]), ...descriptor, current, proposed: proposed == null ? '' : String(proposed), reason, ready: reason === 'Ready to fill'};
  });
  const occurrences = new Map();for (const field of fields) occurrences.set(field.key,(occurrences.get(field.key)||0)+1);
  for (const field of fields) if (occurrences.get(field.key)>1) {field.ready=false;field.reason='Ambiguous duplicate field; complete it on the employer page';}
  const fingerprint = await digest(fields.map(({index, proposed, reason, ready, ...descriptor}) => descriptor));
  const plan = await digest({fields: fields.map(f => [f.index, f.proposed]), resume: request.application.resume.sha256, destination: canonical(location.href)});
  const notes = [];
  if (document.querySelector('iframe[src*="recaptcha"],iframe[src*="hcaptcha"],[data-sitekey]')) notes.push('Complete any CAPTCHA yourself on the employer page.');
  if (request.mode === 'inspect') {
    const token = crypto.randomUUID(); globalThis.__pathwiseFormReview = {token, fingerprint, plan};
    return {token, fingerprint, fields, notes, provider: location.hostname.includes('greenhouse') ? 'Greenhouse' : 'Lever'};
  }
  const reviewed = globalThis.__pathwiseFormReview;
  if (request.mode !== 'fill' || !request.approved || !reviewed || request.token !== reviewed.token || reviewed.fingerprint !== fingerprint || reviewed.plan !== plan) throw Error('The form or your details changed. Inspect and review it again.');
  delete globalThis.__pathwiseFormReview; // One explicit authorization, one fill attempt.
  const results = [];
  const deadline = performance.now() + 15000;
  for (const field of fields) {
    if (!field.ready || !request.selected.includes(field.index)) continue;
    if (performance.now() > deadline) { notes.push('The fill time limit was reached. Review the completed fields and inspect again for the remainder.'); break; }
    const el = controls[field.index];
    try {
      if (!el.isConnected) throw Error('The page replaced this field. Inspect again.');
      if (el.type === 'file') {
        const attachment = request.application.resume, bytes = Uint8Array.from(atob(attachment.base64), c => c.charCodeAt(0));
        const actual = [...new Uint8Array(await crypto.subtle.digest('SHA-256', bytes))].map(n => n.toString(16).padStart(2, '0')).join('');
        if (actual !== attachment.sha256 || bytes.length > 8000000) throw Error('Attachment integrity failed');
        const transfer = new DataTransfer(); transfer.items.add(new File([bytes], attachment.name, {type: attachment.contentType})); el.files = transfer.files;
      } else if (el.getAttribute('role') === 'combobox') {
        el.focus();el.dispatchEvent(new KeyboardEvent('keydown', {key: 'ArrowDown', code: 'ArrowDown', keyCode: 40, which: 40, bubbles: true}));
        let list;
        for (let attempt = 0; attempt < 20; attempt++) { await new Promise(resolve => setTimeout(resolve, 50)); list = document.getElementById(el.getAttribute('aria-controls')); if (list) break; if(attempt===2){const control=el.closest('[class*="control"]');if(control?.tagName==='DIV'&&form.contains(control))control.dispatchEvent(new MouseEvent('mousedown',{bubbles:true,cancelable:true,button:0,buttons:1}));} }
        if (!list || list.querySelectorAll('[role=option]').length > 500) throw Error('Unsupported custom dropdown');
        const matches = [...list.querySelectorAll('[role=option]')].filter(option => !option.matches('a[href],button:not([type=button]),input') && !option.closest('button:not([type=button])') && (normal(option.textContent) === normal(field.proposed) || el.id === 'country' && normal(option.textContent.replace(/[+\d()\s-]/g, '')) === normal(field.proposed)));
        if (matches.length !== 1) throw Error('No exact dropdown option');
        matches[0].dispatchEvent(new MouseEvent('mousedown', {bubbles: true, button: 0})); matches[0].click();
      } else if (['checkbox', 'radio'].includes(el.type)) {
        if (el.closest('button,a[href]')) throw Error('Unsupported nested checkbox control');
        const desired = el.type === 'radio' || field.proposed === 'true'; if (el.checked !== desired) el.click();
      } else {
        const prototype = el.tagName === 'SELECT' ? HTMLSelectElement.prototype : el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
        const value = el.tagName === 'SELECT' ? field.choices.find(option => option.value === field.proposed || normal(option.label) === normal(field.proposed)).value : field.proposed;
        Object.getOwnPropertyDescriptor(prototype, 'value').set.call(el, value);
      }
      el.dispatchEvent(new Event('input', {bubbles: true, composed: true})); el.dispatchEvent(new Event('change', {bubbles: true, composed: true}));
      await new Promise(resolve => setTimeout(resolve, 40));
      const valid = el.isConnected && el.checkValidity() && (el.type === 'file' ? el.files.length === 1 && el.files[0].name === request.application.resume.name : el.getAttribute('role') === 'combobox' ? normal(el.parentElement.parentElement.textContent).includes(normal(field.proposed)) : ['checkbox', 'radio'].includes(el.type) ? el.checked === (el.type === 'radio' || field.proposed === 'true') : el.tagName === 'SELECT' ? !!el.value : el.value === field.proposed);
      results.push({label: field.label, status: valid ? 'Filled and checked' : 'Needs your verification'});
    } catch { results.push({label: field.label, status: 'Could not fill; complete manually'}); }
  }
  return {results, notes, message: 'Review the actual employer page. No submit or next-step control was activated; submission remains unconfirmed.'};
  } catch (failure) {
    return {error: failure instanceof Error ? failure.message : 'This employer form could not be inspected safely.'};
  }
}
