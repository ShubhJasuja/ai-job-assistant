export async function validatePackage(value) {
  const text = item => typeof item === 'string' && item.length <= 5000;
  if (!value || ![1,2,3].includes(value.schemaVersion) || !text(value.destination) || !text(value.employer) || !text(value.jobTitle) || !/^[a-f0-9]{64}$/.test(value.payloadHash)) throw Error('Choose reviewed application details from Pathwise.');
  if(value.schemaVersion>=2&&(!/^[a-f0-9-]{36}$/.test(value.exportId)||[value.profileRevision,...(value.schemaVersion===2?[value.resumeId,value.resumeRevision]:[])].some(number=>!Number.isSafeInteger(number)||number<0)))throw Error('The connected application details are invalid.');
  const url = new URL(value.destination);
  if (url.protocol !== 'https:' || url.username || url.password || url.port && url.port !== '443') throw Error('The reviewed destination must use public HTTPS.');
  const expires = Date.parse(value.expiresAt);
  if (!Number.isFinite(expires) || expires <= Date.now() || expires > Date.now() + 31 * 60 * 1000) throw Error('This package expired or has an invalid expiry. Export a fresh package from Pathwise.');
  const candidate = value.candidate;
  if (!candidate || !text(candidate.name) || !text(candidate.email) || !text(candidate.phone) || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(candidate.email)) throw Error('Candidate details are invalid.');
  for (const map of [candidate.details, value.answers]) {
    if (!map || typeof map !== 'object' || Array.isArray(map) || Object.keys(map).length > 30 || Object.entries(map).some(([key, val]) => key.length > 160 || !text(val))) throw Error('Application answers are invalid.');
  }
  const resume = value.resume;
  if(value.schemaVersion===3&&(resume!=null||value.resumeId!=null||value.resumeRevision!=null||value.coverLetter!=null))throw Error('Contact autofill must not include document data.');
  if(value.schemaVersion!==3){
  if (!resume || !['application/pdf', 'text/plain'].includes(resume.contentType) || !/^[\w .-]{1,120}$/.test(resume.name) || !/^[a-f0-9]{64}$/.test(resume.sha256) || typeof resume.base64 !== 'string' || resume.base64.length > 10700000) throw Error('The saved attachment is invalid or too large.');
  let bytes;
  try { bytes = Uint8Array.from(atob(resume.base64), char => char.charCodeAt(0)); } catch { throw Error('The saved attachment cannot be decoded.'); }
  const digest = [...new Uint8Array(await crypto.subtle.digest('SHA-256', bytes))].map(n => n.toString(16).padStart(2, '0')).join('');
  if (!bytes.length || bytes.length > 8000000 || digest !== resume.sha256) throw Error('The saved attachment integrity check failed.');
  }
  if (value.coverLetter != null && (typeof value.coverLetter !== 'string' || value.coverLetter.length > 50000)) throw Error('The cover letter exceeds the supported 50,000-character limit.');
  const detailKeys = ['given_name','family_name','phone_country','location','linkedin','github','portfolio','education','experience','skills'];
  return {schemaVersion:value.schemaVersion,...(value.schemaVersion>=2?{exportId:value.exportId,profileRevision:value.profileRevision,resumeId:value.resumeId,resumeRevision:value.resumeRevision}:{draftId:value.draftId,revision:value.revision}),payloadHash:value.payloadHash,destination:value.destination,employer:value.employer,jobTitle:value.jobTitle,expiresAt:value.expiresAt,
    candidate:{name:candidate.name,email:candidate.email,phone:candidate.phone,details:Object.fromEntries(Object.entries(candidate.details).filter(([key])=>detailKeys.includes(key)))},
    resume:value.schemaVersion===3?null:{name:resume.name,contentType:resume.contentType,base64:resume.base64,sha256:resume.sha256},coverLetter:value.coverLetter??null,answers:{...value.answers}};
}
