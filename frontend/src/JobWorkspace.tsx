import {lazy,Suspense,useCallback,useEffect,useRef,useState,ReactNode} from 'react';
import {Job} from './types';
import {employerUrl} from './services/employer';
import {workspaceAPI,WorkspaceItem} from './services/workspace';
import BrandIcon from './BrandIcon';
import './job-workspace.css';
import {JobFreshness,JobPay,payLabel} from './job-metadata';

const ResumeStudio=lazy(()=>import('./ResumeStudio'));
const InterviewPractice=lazy(()=>import('./InterviewPractice'));
export type JobPanel='role'|'resume'|'practice';
type Props={job:Job;token:string|null;saved:boolean;initialPanel:JobPanel;onClose:()=>void;onSave:()=>void;onApply:()=>void;onRecord:()=>void;onSignIn:(panel:JobPanel)=>void;returnPrompt:ReactNode};
function title(value?:string|null){return value?value.replace(/_/g,' ').toLowerCase().replace(/\b\w/g,letter=>letter.toUpperCase()):'Not provided';}


export default function JobWorkspace({job,token,saved,initialPanel,onClose,onSave,onApply,onRecord,onSignIn,returnPrompt}:Props){
  const [panel,setPanel]=useState<JobPanel>(initialPanel),[resumeMounted,setResumeMounted]=useState(initialPanel==='resume'),[practiceMounted,setPracticeMounted]=useState(initialPanel==='practice');
  const [resumeState,setResumeState]=useState({dirty:false,busy:false}),[practiceDirty,setPracticeDirty]=useState(false),[practiceBusy,setPracticeBusy]=useState(false);
  const [notice,setNotice]=useState('');const closeButton=useRef<HTMLButtonElement>(null);
  const updateResume=useCallback((state:{dirty:boolean;busy:boolean})=>setResumeState(state),[]);
  const dirty=resumeState.dirty||practiceDirty,busy=resumeState.busy||practiceBusy;
  useEffect(()=>{closeButton.current?.focus();},[]);
  useEffect(()=>{
    function navigate(event:Event){
      if(event.defaultPrevented)return;
      if(busy){event.preventDefault();setNotice('Let the current save or tailoring request finish before closing this job.');}
      else if(dirty&&!window.confirm('Leave this job and discard your unsaved resume or practice edits?'))event.preventDefault();
    }
    function unload(event:BeforeUnloadEvent){if(dirty||busy){event.preventDefault();event.returnValue='';}}
    window.addEventListener('pathwise:navigate',navigate);window.addEventListener('beforeunload',unload);
    return()=>{window.removeEventListener('pathwise:navigate',navigate);window.removeEventListener('beforeunload',unload);};
  },[dirty,busy]);
  function select(next:JobPanel){setPanel(next);if(next==='resume')setResumeMounted(true);if(next==='practice')setPracticeMounted(true);setNotice('');}
  const url=employerUrl(job),tracked=['TRACKED','APPLIED'].includes(job.userState||'');
  const supportsAutofill=!!url&&/^https:\/\/(?:job-boards\.greenhouse\.io|boards\.greenhouse\.io|jobs\.lever\.co)\//i.test(url);
  const location=job.location&&job.location.length>180?job.location.slice(0,177)+'…':job.location||'Location not provided';
  return <section className={`job-workspace job-panel-${panel}`} role="dialog" aria-modal="true" aria-labelledby="job-workspace-title">
    <header className="job-workspace-header"><div className="job-workspace-identity"><span className="job-workspace-monogram" aria-hidden="true">{(job.company||'J').split(/\s+/).slice(0,2).map(word=>word[0]).join('').toUpperCase()}</span><div><p>{job.company}</p><h2 id="job-workspace-title">{job.title}</h2><span>{location} · {<JobFreshness job={job}/>}</span></div></div><button ref={closeButton} className="job-workspace-close" aria-label="Close job details" onClick={onClose}>×</button></header>
    <div className="job-workspace-tabs" role="group" aria-label="Job tools">{([['role','About the role'],['resume','Resume'],['practice','Practice']] as const).map(([value,label])=><button key={value} aria-pressed={panel===value} onClick={()=>select(value)}>{label}</button>)}</div>
    <div className="job-workspace-body">
      {notice&&<p role="status" className="workspace-alert">{notice}</p>}
      <div hidden={panel!=='role'} className="job-overview-content">
        {job.location&&job.location.length>180&&<details className="job-supporting-detail"><summary>All employer locations</summary><p>{job.location}</p></details>}
        <dl className="job-facts"><div><dt>{payLabel(job)}</dt><dd><JobPay job={job}/></dd></div><div><dt>Experience</dt><dd>{title(job.experienceLevel)}</dd></div><div><dt>Job type</dt><dd>{title(job.employmentType)}</dd></div><div><dt>Workplace</dt><dd>{title(job.remoteStatus)}</dd></div></dl>
        {!!job.skills?.length&&<section className="job-context-section"><h3>Skills in the description</h3><div className="job-requirement-chips">{job.skills.map(skill=><span key={skill}>{skill}</span>)}</div></section>}
        <section className="job-context-section"><h3>Before you apply <small>Optional</small></h3><div className="job-task-options"><button onClick={()=>select('resume')}><BrandIcon name="Resumes"/><span><strong>Tailor my resume</strong><small>Use this role's description and keep your facts intact</small></span><b aria-hidden="true">↗</b></button><button onClick={()=>select('practice')}><BrandIcon name="Interview prep"/><span><strong>Practise for this role</strong><small>Build and save answers with the job beside you</small></span><b aria-hidden="true">↗</b></button></div></section>
        {supportsAutofill&&<section className="job-context-section" aria-label="Application autofill workflow"><h3>Apply with your saved details</h3><ol><li>Choose <strong>Apply on employer site</strong> below in Chrome or Edge.</li><li>Click the Pathwise extension. Connect once, then review the detected contact details and profile links.</li><li>Choose <strong>Approve and fill</strong>. Check the employer form, attach your resume manually, answer any remaining questions and submit there.</li></ol><p className="field-help">Supported hosted Greenhouse or Lever page. Filling alone never records a submitted application.</p><a href="#Settings" target="_blank" rel="noopener noreferrer">First time? Set up browser autofill</a></section>}
        <section className="job-context-section"><h3>About the role</h3>{job.descriptionSnippet&&<p className="source-warning">This is a search snippet. Open the original listing for complete requirements.</p>}<div className="job-workspace-description">{(job.description||'The employer did not provide a description.').split(/\n\s*\n/).map((paragraph,index)=><p key={index}>{paragraph}</p>)}</div></section>
        {job.matchScore!=null&&<details className="job-supporting-detail"><summary>How this matches your profile · {job.matchScore}/100</summary><p>{job.explanation||'A profile-based relevance estimate, not a hiring prediction.'}</p>{!!job.matchedSkills?.length&&<p><strong>Supported in your profile:</strong> {job.matchedSkills.join(', ')}</p>}{!!job.missingSkills?.length&&<p><strong>Not evidenced in your profile:</strong> {job.missingSkills.join(', ')}</p>}</details>}
        <details className="job-supporting-detail"><summary>Source and freshness</summary><p>Source: {job.source||'Not supplied'}. Last checked: {job.lastCheckedAt||job.lastSeenAt?new Date((job.lastCheckedAt||job.lastSeenAt)!).toLocaleString():'Not recorded'}. A source check is separate from the employer's posting date.</p>{job.provenance?.map(origin=><p key={`${origin.source}:${origin.sourceJobId}`}>{origin.source} · {origin.available?'Present in source':'No longer present in source'}{origin.authoritative?' · employer feed':''}</p>)}</details>
      </div>
      {(resumeMounted||practiceMounted)&&!token&&panel!=='role'&&<div className="job-tool-signin"><h3>{panel==='resume'?'Keep a resume ready for this role':'Save your practice for this role'}</h3><p>Sign in to use your private resume and saved answers. You can still apply directly below.</p><button className="primary-button" onClick={()=>onSignIn(panel)}>Sign in to continue</button></div>}
      {resumeMounted&&token&&<div hidden={panel!=='resume'} className="job-resume-tool"><Suspense fallback={<p role="status">Loading your resume…</p>}><ResumeStudio token={token} signIn={()=>onSignIn('resume')} initialDescription={job.description.slice(0,30000)} suggestedTitle={`${job.title} · ${job.company}`} embedded onStateChange={updateResume}/></Suspense>{job.description.length>30000&&<p className="field-help">The description exceeds the editor limit. Its first 30,000 characters are loaded; check that the requirements you need are included.</p>}</div>}
      {practiceMounted&&token&&<div hidden={panel!=='practice'}><JobPractice key={token} job={job} dirty={setPracticeDirty} busy={setPracticeBusy}/></div>}
      {returnPrompt}
    </div>
    <footer className="job-workspace-footer"><button className={`secondary-button ${saved?'saved-secondary':''}`} disabled={tracked} onClick={onSave}>{tracked?'In applications':saved?'♥ Saved':'♡ Save role'}</button><details className="job-more-actions"><summary>More</summary><div><button onClick={onRecord}>Mark as applied</button>{url&&<button onClick={()=>void navigator.clipboard.writeText(url).then(()=>setNotice('Employer link copied.')).catch(()=>setNotice('Copy the employer link from the Apply button.'))}>Copy employer link</button>}</div></details>{url?<a className="primary-button" href={url} target="_blank" rel="noopener noreferrer" onClick={onApply}>{job.source==='jooble'?'Open original listing ↗':'Apply on employer site ↗'}</a>:<span className="job-apply-unavailable">{job.isActive===false?'This posting is closed':'A secure application link is unavailable'}</span>}</footer>
  </section>;
}

function JobPractice({job,dirty,busy}:{job:Job;dirty:(value:boolean)=>void;busy:(value:boolean)=>void}){
  const [items,setItems]=useState<WorkspaceItem[]>([]),[loading,setLoading]=useState(true),[error,setError]=useState(''),[retry,setRetry]=useState(0);
  useEffect(()=>{let active=true;setLoading(true);setError('');workspaceAPI.items().then(values=>{if(active)setItems(values.filter(value=>value.kind==='INTERVIEW'&&value.jobId===job.id));}).catch(()=>{if(active)setError('Saved practice could not be loaded. Retry to continue.');}).finally(()=>{if(active)setLoading(false);});return()=>{active=false;};},[job.id,retry]);
  async function refresh(){const values=await workspaceAPI.items();setItems(values.filter(value=>value.kind==='INTERVIEW'&&value.jobId===job.id));}
  if(loading)return <p role="status">Loading practice…</p>;
  if(error)return <p role="alert">{error} <button onClick={()=>setRetry(value=>value+1)}>Retry</button></p>;
  return <Suspense fallback={<p role="status">Loading practice…</p>}><InterviewPractice items={items} job={job} jobPicker={<p>{job.title} · {job.company}</p>} saved={refresh} dirty={dirty} embedded onBusyChange={busy}/></Suspense>;
}
