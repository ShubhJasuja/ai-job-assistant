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
  const writable = el => el.form === form && form.contains(el) && !el.matches(':disabled,[readonly],[aria-disabled=true],[aria-readonly=true]') && !el.closest('[inert]') && (visible(el) || el.type === 'file');
  const controls = [...form.querySelectorAll('input,textarea,select')].filter(el => writable(el) && !['hidden', 'submit', 'button', 'reset', 'password', 'image'].includes(el.type));
  if (controls.length > 150) throw Error('This form exceeds the supported field limit.');
  const label = el => {
    const textFrom = label => {
      const copy = label.cloneNode(true);
      copy.querySelectorAll('input,textarea,select,[class*="singleValue"],[class*="single-value"]').forEach(control => control.remove());
      return copy.textContent;
    };
    const referenced = (el.getAttribute('aria-labelledby') || '').split(/\s+/).map(id => document.getElementById(id)).filter(Boolean);
    const native = [...(el.labels || [])].map(textFrom).join(' ').trim();
    return (referenced.map(textFrom).join(' ').trim() || el.getAttribute('aria-label') || native || el.name || el.id).replace(/\s+/g, ' ').trim().slice(0, 300);
  };
  const describe = el => {
    const text = label(el);
    return {
      name: el.name, id: el.id, type: el.type, tag: el.tagName, label: text,
      role: el.getAttribute('role'), required: el.required || el.getAttribute('aria-required') === 'true' || /\*\s*$/.test(text),
      multiple: !!el.multiple, optionCount: el.options?.length || 0,
      choices: el.tagName === 'SELECT' ? [...el.options].slice(0, 500).map(option => ({
        value: option.value, label: option.textContent, disabled: option.disabled || !!option.closest('optgroup[disabled]')
      })) : []
    };
  };
  const reviewedDescriptors = controls.map(describe);
  const candidate = request.application.candidate, answers = request.application.answers, details = candidate.details;
  const valueFor = descriptor => {
    const key = JSON.stringify([descriptor.id, descriptor.name, descriptor.label, descriptor.type]);
    if (Object.hasOwn(request.fieldAnswers || {}, key)) return String(request.fieldAnswers[key]).slice(0, 3000);
    const aliases = {firstname: request.givenName, givenname: request.givenName, lastname: request.familyName, familyname: request.familyName, fullname: candidate.name, name: candidate.name, email: candidate.email, emailaddress: candidate.email, phone: candidate.phone, phonenumber: candidate.phone, telephone: candidate.phone, mobile: candidate.phone, coverletter: request.application.coverLetter, linkedin: details.linkedin, linkedinprofile: details.linkedin, linkedinurl: details.linkedin, linkedinprofileurl: details.linkedin, linkedinprofilelink: details.linkedin, linkedinlink: details.linkedin, github: details.github, githuburl: details.github, portfolio: details.portfolio, portfoliourl: details.portfolio, portfoliolink: details.portfolio, personalportfolio: details.portfolio, website: details.portfolio, websiteurl: details.portfolio, personalwebsite: details.portfolio, personalwebsiteurl: details.portfolio, websiteportfolio: details.portfolio, currentlocation: details.location, city: details.location};
    const answer = Object.entries(answers).filter(([key]) => normal(key) && [descriptor.name.replace(/^answer_/, ''), descriptor.id.replace(/^answer_/, ''), descriptor.label.replace(/\*$/, '').trim()].some(identity => normal(identity) && normal(identity) === normal(key)));
    if (answer.length === 1) return answer[0][1];
    if (location.hostname.includes('greenhouse') && descriptor.id === 'country' && descriptor.role === 'combobox' && details.phone_country) return details.phone_country;
    if (location.hostname === 'jobs.lever.co') {const known={urlslinkedin:details.linkedin,urlsgithub:details.github,urlsportfolio:details.portfolio,location:details.location,comments:request.application.coverLetter};const key=normal(descriptor.name);if(Object.hasOwn(known,key)&&known[key])return known[key];}
    const labelKey = normal(descriptor.label);
    if (Object.hasOwn(aliases, labelKey)) return aliases[labelKey];
    if (labelKey === normal(descriptor.name || descriptor.id)) {
      for (const identity of [descriptor.id, descriptor.name]) {
        const key = normal(identity);
        if (Object.hasOwn(aliases, key)) return aliases[key];
      }
    }
    return null;
  };
  const customValue = el => (el.closest('[class*="control"]') || el.parentElement?.parentElement)?.querySelector('[class*="singleValue"],[class*="single-value"]')?.textContent.trim();
  const radioSelected = el => el.name && [...form.elements].some(other => other.type === 'radio' && other.name === el.name && other.checked);
  const currentValue = el => el.type === 'file' ? [...el.files].map(file => file.name).join(', ') : ['checkbox', 'radio'].includes(el.type) ? String(el.checked) : (el.getAttribute('role') === 'combobox' && customValue(el)) || el.value;
  const optionMatches = (label, proposed, country) => {
    const expected = normal(proposed);
    return !!expected && (normal(label) === expected || country && normal(String(label || '').replace(/[+\d()\s-]/g, '')) === expected);
  };
  const selectValue = (choices, proposed) => {
    const matches = choices.filter(option => option.value === proposed || normal(option.label) === normal(proposed));
    return matches.length === 1 && !matches[0].disabled ? matches[0].value : undefined;
  };
  const fields = controls.map((el, index) => {
    const descriptor = reviewedDescriptors[index], identity = [el.id, el.name, descriptor.label].map(normal);
    const resume = el.type === 'file' && identity.some(key => ['resume', 'resumeupload', 'resumecv', 'cv'].includes(key));
    const proposed = el.type === 'file' ? null : valueFor(descriptor);
    const current = currentValue(el);
    const existing = el.type === 'radio' ? el.checked || radioSelected(el) : el.type === 'checkbox' ? el.checked : !!current;
    let reason = proposed == null ? 'Needs your answer' : existing ? 'Existing value kept' : 'Ready to fill';
    if (el.getAttribute('role') === 'combobox' && !proposed) reason = 'Enter the exact dropdown option you want';
    if (el.type === 'file') reason = existing ? 'Existing value kept' : resume ? 'Attach your resume manually on the employer page' : 'Attach this document manually';
    if (proposed && identity.some(key => /linkedin|portfolio|website/.test(key))) {
      try {const url = new URL(proposed);if(url.protocol !== 'https:' || url.username || url.password)throw Error();
        if(identity.some(key => /linkedin/.test(key)) && !/(^|\.)linkedin\.com$/i.test(url.hostname))throw Error();
      } catch {reason = 'Correct this profile link in Pathwise or enter it manually';}
    }
    if (el.tagName === 'SELECT' && proposed != null && selectValue(descriptor.choices, proposed) === undefined) reason = 'No exact dropdown option matches your answer';
    if (el.tagName === 'SELECT' && el.multiple) reason = 'Choose multiple selections yourself on the employer page';
    if (el.tagName === 'SELECT' && el.options.length > 500) reason = 'This dropdown exceeds the supported option limit';
    if (el.type === 'checkbox' && proposed != null && !['true', 'false'].includes(proposed)) reason = 'Confirm this checkbox yourself';
    if (el.type === 'radio' && proposed != null && proposed !== el.value && normal(proposed) !== normal(descriptor.label)) reason = 'Other radio option';
    if (!descriptor.id && !descriptor.name && !descriptor.label) reason = 'Complete unlabelled fields directly on the employer page';
    if (/captcha|verification\s*code|security\s*code/i.test([descriptor.id,descriptor.name,descriptor.label].join(' ')) || el.autocomplete === 'one-time-code') reason = 'Complete verification yourself on the employer page';
    return {index, key: JSON.stringify([descriptor.id, descriptor.name, descriptor.label, descriptor.type]), ...descriptor, current, proposed: proposed == null ? '' : String(proposed), reason, ready: reason === 'Ready to fill'};
  });
  const occurrences = new Map();for (const field of fields) occurrences.set(field.key,(occurrences.get(field.key)||0)+1);
  for (const field of fields) if (occurrences.get(field.key)>1) {field.ready=false;field.reason='Ambiguous duplicate field; complete it on the employer page';}
  const fingerprint = await digest(fields.map(({index, proposed, reason, ready, ...descriptor}) => descriptor));
  const plan = await digest({fields: fields.map(f => [f.index, f.proposed]), documents: 'manual', destination: canonical(location.href)});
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
  const attempted = [];
  const selected = fields.filter(field => field.ready && request.selected.includes(field.index));
  const radioCounts = new Map();
  for (const field of selected) {
    if (field.type === 'radio' && field.name) radioCounts.set(field.name, (radioCounts.get(field.name) || 0) + 1);
  }
  const unchanged = (el, field) => writable(el) && JSON.stringify(describe(el)) === JSON.stringify(reviewedDescriptors[field.index]) && currentValue(el) === field.current && (el.type !== 'radio' || !radioSelected(el));
  const safePointerTarget = el => el?.tagName === 'DIV' && !el.closest('a,button,label[for],select,textarea,[role=button],[role=link],[contenteditable=true]');
  const safeOption = el => safePointerTarget(el) && !el.closest('label,[aria-disabled=true],[inert]') && visible(el);
  const deadline = performance.now() + 15000;
  for (const field of selected) {
    if (performance.now() > deadline) {
      results.push({label: field.label, status: 'Could not fill; complete manually'});
      continue;
    }
    const el = controls[field.index];
    try {
      if (!unchanged(el, field) || radioCounts.get(field.name) > 1 && field.type === 'radio') throw Error('The reviewed field is no longer safe to fill.');
      let verify;
      if (el.getAttribute('role') === 'combobox') {
        el.focus();el.dispatchEvent(new KeyboardEvent('keydown', {key: 'ArrowDown', code: 'ArrowDown', keyCode: 40, which: 40, bubbles: true}));
        let list;
        for (let attempt = 0; attempt < 20; attempt++) {
          await new Promise(resolve => setTimeout(resolve, 50));
          list = document.getElementById(el.getAttribute('aria-controls'));
          if (list) break;
          if (attempt === 2) {
            const control = el.closest('[class*="control"]');
            if (unchanged(el, field) && safePointerTarget(control) && form.contains(control)) control.dispatchEvent(new MouseEvent('mousedown', {bubbles: true, cancelable: true, button: 0, buttons: 1}));
          }
        }
        if (!unchanged(el, field) || !list?.matches('[role=listbox]') || !visible(list)) throw Error('Unsupported custom dropdown');
        const options = [...list.querySelectorAll('[role=option]')];
        if (options.length > 500) throw Error('Unsupported custom dropdown');
        const matches = options.filter(option => optionMatches(option.textContent, field.proposed, el.id === 'country'));
        if (matches.length !== 1) throw Error('No exact dropdown option');
        const option = matches[0];
        if (!safeOption(option)) throw Error('Unsupported dropdown option');
        option.dispatchEvent(new MouseEvent('mousedown', {bubbles: true, cancelable: true, button: 0}));
        if (!list.contains(option) || !safeOption(option) || !unchanged(el, field)) throw Error('The dropdown option changed.');
        const choose = new MouseEvent('click', {bubbles: true, cancelable: true, button: 0});
        choose.preventDefault();
        option.dispatchEvent(choose);
        verify = () => optionMatches(customValue(el) || el.value, field.proposed, el.id === 'country');
      } else if (['checkbox', 'radio'].includes(el.type)) {
        if (el.closest('button,a[href]')) throw Error('Unsupported nested checkbox control');
        const desired = el.type === 'radio' || field.proposed === 'true';
        if (el.checked !== desired) el.click();
        verify = () => el.checked === desired;
      } else {
        const prototype = el.tagName === 'SELECT' ? HTMLSelectElement.prototype : el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
        const value = el.tagName === 'SELECT' ? selectValue(field.choices, field.proposed) : field.proposed;
        Object.getOwnPropertyDescriptor(prototype, 'value').set.call(el, value);
        verify = () => el.value === value;
      }
      el.dispatchEvent(new Event('input', {bubbles: true, composed: true})); el.dispatchEvent(new Event('change', {bubbles: true, composed: true}));
      await new Promise(resolve => setTimeout(resolve, 40));
      attempted.push({el, verify, resultIndex: results.length});
      results.push({label: field.label, status: 'Needs your verification'});
    } catch { results.push({label: field.label, status: 'Could not fill; complete manually'}); }
  }
  for (const {el, verify, resultIndex} of attempted) {
    if (writable(el) && el.validity.valid && verify()) results[resultIndex].status = 'Filled and checked';
  }
  return {results, notes, message: 'Review the actual employer page before submitting. Submission remains unconfirmed.'};
  } catch (failure) {
    return {error: failure instanceof Error ? failure.message : 'This employer form could not be inspected safely.'};
  }
}
