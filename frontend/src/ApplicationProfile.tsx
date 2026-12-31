import {ChangeEvent,useEffect,useRef,useState} from 'react';
import {api} from './services/api';
import {ResumeDocument,workspaceAPI} from './services/workspace';
import './application-profile.css';
import ChoiceField from './ChoiceField';
import Disclosure from './Disclosure';
import BrandIcon from './BrandIcon';
import {LATEX_IMPORT_CONTENT, readResumeImport, RESUME_IMPORT_HINT, resumeImportType} from './resumeImport';

type Saved={name:string;email:string;phone:string;details:Record<string,string>;defaultResumeId:number|null;defaultResumeTitle:string|null;defaultResumeRevision:number|null;resumeStatus:string;skills:string[];revision:number|null};
type Suggestions={resumeId:number;revision:number;name:string;headline:string;skills:string[];content:string};
const detailFields:Record<string,string>={given_name:'First / given name',family_name:'Last / family name',phone_country:'Phone country',location:'Current location',linkedin:'LinkedIn URL',github:'GitHub URL',portfolio:'Portfolio URL'};
const errorMessage=(error:unknown)=>(error as {response?:{data?:{message?:string}}})?.response?.data?.message||'Your details are still here. Check your connection and retry.';
export default function ApplicationProfile({onDirty}:{onDirty:(value:boolean)=>void}){
  const [saved,setSaved]=useState<Saved|null>(null);const [resumes,setResumes]=useState<ResumeDocument[]>([]);const [name,setName]=useState('');const [email,setEmail]=useState('');const [phone,setPhone]=useState('');const [details,setDetails]=useState<Record<string,string>>({});
  const [resumeId,setResumeId]=useState('');const [suggestions,setSuggestions]=useState<Suggestions|null>(null);const [selectedSkills,setSelectedSkills]=useState<string[]>([]);const [confirmed,setConfirmed]=useState(false);
  const [dirty,setDirty]=useState(false);const [busy,setBusy]=useState(false);const [loading,setLoading]=useState(true);const [reading,setReading]=useState(false);const [reload,setReload]=useState(0);const [review,setReview]=useState(0);const [error,setError]=useState('');const [notice,setNotice]=useState('');
  const mounted=useRef(true),lock=useRef(false);
  useEffect(()=>{mounted.current=true;return()=>{mounted.current=false;};},[]);
  useEffect(()=>{onDirty(dirty||busy);return()=>onDirty(false);},[dirty,busy,onDirty]);
  function apply(value:Saved){setSaved(value);setName(value.name);setEmail(value.email);setPhone(value.phone);setDetails(value.details);setResumeId(value.defaultResumeId?String(value.defaultResumeId):'');setSelectedSkills(value.skills);setDirty(false);setConfirmed(false);}
  useEffect(()=>{
    let active=true;setLoading(true);setError('');
    Promise.all([api.get<Saved>('/application-profile'),workspaceAPI.resumes()]).then(([response,documents])=>{if(active){apply(response.data);setResumes(documents);}}).catch(error=>{if(active)setError(errorMessage(error));}).finally(()=>{if(active)setLoading(false);});
    return()=>{active=false;};
  },[reload]);
  useEffect(()=>{
    let active=true;setSuggestions(null);if(!resumeId){setReading(false);return;}
    setReading(true);
    api.get<Suggestions>(`/application-profile/resumes/${resumeId}/suggestions`).then(response=>{if(active){setSuggestions(response.data);setSelectedSkills(previous=>previous.filter(skill=>response.data.skills.includes(skill)));}}).catch(error=>{if(active)setError(errorMessage(error));}).finally(()=>{if(active)setReading(false);});
    return()=>{active=false;};
  },[resumeId,review]);
  function changed(){setDirty(true);setConfirmed(false);setNotice('');setError('');}
  async function save(event:React.FormEvent){
    event.preventDefault();if(lock.current||reading||resumeId&&!suggestions)return;lock.current=true;setBusy(true);setError('');
    try{
      const response=await api.put<Saved>('/application-profile',{name,email,phone,details,defaultResumeId:resumeId?Number(resumeId):null,defaultResumeRevision:suggestions?.revision??null,skills:resumeId?selectedSkills:[],revision:saved?.revision??null,confirmed});
      if(mounted.current){apply(response.data);setNotice('Application details saved. You will still review each employer form before filling.');}
    }catch(error){if(mounted.current)setError(errorMessage(error));}finally{lock.current=false;if(mounted.current)setBusy(false);}
  }
  async function clear(){
    if(lock.current||!window.confirm('Clear your reusable application details? Your account, resumes and existing applications will be kept.'))return;
    lock.current=true;setBusy(true);setError('');
    try{await api.delete('/application-profile');if(mounted.current){setReload(value=>value+1);setNotice('Reusable details cleared. Resumes and applications were kept.');}}
    catch(error){if(mounted.current)setError(errorMessage(error));}finally{lock.current=false;if(mounted.current)setBusy(false);}
  }
  async function upload(event:ChangeEvent<HTMLInputElement>){
    const file=event.target.files?.[0];event.target.value='';if(!file||lock.current)return;
    lock.current=true;setBusy(true);setError('');setNotice('');
    try{
      const title=file.name.replace(/\.[^.]+$/,'').trim().slice(0,255)||'Imported resume';let result:ResumeDocument;
      const type=resumeImportType(file);
      if(type==='tex')result=await workspaceAPI.saveResume({title,content:LATEX_IMPORT_CONTENT,format:'LATEX',latexSource:await readResumeImport(file,type)});
      else if(type==='txt')result=await workspaceAPI.saveResume({title,content:await readResumeImport(file,type),format:'TEXT'});
      else result=await workspaceAPI.importPdf(file,title);
      if(mounted.current){setResumes(previous=>[result,...previous.filter(item=>item.id!==result.id)]);setResumeId(String(result.id));setSelectedSkills([]);changed();setNotice('Original resume saved. Inspect its content and choose which skills to use before confirming.');}
    }catch(error){if(mounted.current)setError(error instanceof Error&&!('response' in error)?error.message:errorMessage(error));}finally{lock.current=false;if(mounted.current)setBusy(false);}
  }
  if(loading)return <section className="workspace-card application-profile" aria-busy="true"><h2>Application details</h2><p role="status">Loading your reusable details…</p></section>;
  if(!saved)return <section className="workspace-card application-profile"><h2>Application details</h2><p role="alert">{error}</p><button className="secondary-button" onClick={()=>setReload(value=>value+1)}>Retry</button></section>;
  return <section className="workspace-card application-profile" aria-label="Reusable application details"><header><div><h2>Application details</h2><p>Confirmed details for your next application.</p></div>{saved.revision!==null&&<span className="profile-saved-label">Saved details</span>}</header>
    {error&&<div className="error-banner" role="alert">{error}<button className="text-link" disabled={busy} onClick={()=>{if(!dirty||window.confirm('Reload saved details and discard these unsaved changes?'))setReload(value=>value+1);}}>Reload saved details</button></div>}{notice&&<p className="success-banner" role="status">{notice}</p>}
    <form onSubmit={event=>void save(event)}><fieldset disabled={busy}><div className="application-profile-grid"><div>
      <label>Full name for applications<input required maxLength={160} value={name} autoComplete="name" onChange={event=>{setName(event.target.value);changed();}}/></label>
      <label>Application email<input required type="email" maxLength={255} value={email} autoComplete="email" onChange={event=>{setEmail(event.target.value);changed();}}/></label>
      <label>Phone number<input type="tel" maxLength={40} value={phone} autoComplete="tel" onChange={event=>{setPhone(event.target.value);changed();}}/></label>
      {['given_name','family_name','phone_country'].map(key=><label key={key}>{detailFields[key]}<input maxLength={1000} autoComplete={key==='given_name'?'given-name':key==='family_name'?'family-name':'country-name'} placeholder={key==='phone_country'?'e.g. India':undefined} value={details[key]||''} onChange={event=>{setDetails(previous=>({...previous,[key]:event.target.value}));changed();}}/></label>)}
      <Disclosure title="Location and profile links"><p className="field-help">Add the links you want to use on employer forms.</p>{Object.entries(detailFields).filter(([key])=>!['given_name','family_name','phone_country'].includes(key)).map(([key,label])=><label key={key}>{label}<input type={['linkedin','github','portfolio'].includes(key)?'url':'text'} placeholder={['linkedin','github','portfolio'].includes(key)?'https://…':undefined} maxLength={1000} value={details[key]||''} onChange={event=>{setDetails(previous=>({...previous,[key]:event.target.value}));changed();}}/></label>)}</Disclosure>
    </div><div className="application-profile-resume"><ChoiceField className="resume-choice-list" label="Default resume" value={resumeId} onChange={value=>{setResumeId(value);setSelectedSkills([]);changed();}} options={[{value:'',label:'Choose later',hint:'No default resume'},...resumes.map(resume=>({value:String(resume.id),label:resume.title,hint:resume.format==='LATEX'?'Original LaTeX template':'Saved original resume'}))]}/>
      <label className="profile-upload"><input aria-label="Upload a resume" type="file" accept=".pdf,.txt,.tex" disabled={busy} onChange={event=>void upload(event)}/><span aria-hidden="true"><BrandIcon name="Resumes"/><strong>Import a resume</strong><small>{RESUME_IMPORT_HINT}</small></span></label><p className="field-help">Original PDFs keep their exact layout for unchanged downloads. Employer resume uploads are manual. LaTeX sources keep their template.</p>
      {saved.resumeStatus==='CHANGED'&&resumeId===String(saved.defaultResumeId)&&<p className="profile-review-note">Your default resume content changed. Inspect it below and confirm your selection again before using its skills in matching.</p>}
      {reading&&<p role="status">Reading your saved resume…</p>}
      {suggestions&&<><Disclosure className="profile-resume-text" title="Inspect selected resume"><pre>{suggestions.content}</pre></Disclosure><button type="button" className="text-link" disabled={busy||reading} onClick={()=>{setReview(value=>value+1);changed();}}>Refresh selected resume</button>{suggestions.name&&suggestions.name!==name&&<button type="button" className="text-link" onClick={()=>{setName(suggestions.name);changed();}}>Use resume name: {suggestions.name}</button>}
        <h3>Skills for your matches</h3><p className="field-help">These terms appear in this resume. Select the skills you want used for matching; no years of experience are inferred.</p><div className="profile-skill-options">{suggestions.skills.map(skill=><label key={skill}><input type="checkbox" checked={selectedSkills.includes(skill)} onChange={event=>{setSelectedSkills(previous=>event.target.checked?[...previous,skill]:previous.filter(value=>value!==skill));changed();}}/>{skill}</label>)}</div>{!suggestions.skills.length&&<p>No supported skill terms were detected. Your resume is preserved; add verified skills to your professional profile below.</p>}</>}
    </div></div><label className="profile-confirmation"><input type="checkbox" required checked={confirmed} onChange={event=>setConfirmed(event.target.checked)}/>I reviewed these details and the selected resume. Use the selected skills to personalize my matches.</label><div className="profile-save-actions"><button className="primary-button" disabled={busy||reading||!confirmed||!!resumeId&&!suggestions}>{busy?'Saving…':'Save application details'}</button><span role="status">{dirty?'Unsaved changes':saved.revision!==null?'Saved to your account':'Your details stay private until you choose to use them.'}</span>{saved.revision!==null&&<button type="button" className="text-link" disabled={busy} onClick={()=>void clear()}>Clear reusable details</button>}</div></fieldset></form>
  </section>;
}
