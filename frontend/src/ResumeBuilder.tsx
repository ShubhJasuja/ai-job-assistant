import {lazy,Suspense,useCallback,useEffect,useId,useRef,useState} from 'react';
import {api} from './services/api';
import {ResumeDesign,ResumeDocument,workspaceAPI} from './services/workspace';
import './resume-builder.css';
const PdfDocument=lazy(()=>import('./PdfDocument'));

const textOf=(design:ResumeDesign)=>[design.fullName,...(design.headline?[design.headline]:[]),...(design.contact?[design.contact]:[]),...design.sections.filter(section=>section.body.trim()).flatMap(section=>['',section.heading,section.body])].join('\n');
const initialDesign=(resume:ResumeDocument|null):ResumeDesign=>resume?.design||{template:'CLASSIC',fullName:'',headline:'',contact:'',sections:[{heading:'Summary',body:''},{heading:'Experience',body:resume?.content||''},{heading:'Education',body:''},{heading:'Skills',body:''}]};
const failure=(error:unknown)=>(error as {response?:{data?:{message?:string}}})?.response?.data?.message||'Your edits are still here. Check your connection and retry.';
type Props={initial:ResumeDocument|null;onSaved:(resume:ResumeDocument)=>void;onClose:()=>void;onDirtyChange:(dirty:boolean)=>void;onBusyChange:(busy:boolean)=>void};
export default function ResumeBuilder({initial,onSaved,onClose,onDirtyChange,onBusyChange}:Props){
  const [design,setDesign]=useState(()=>initialDesign(initial));const [title,setTitle]=useState(initial?.title||'My resume');
  const [saved,setSaved]=useState(initial);const [dirty,setDirty]=useState(false);const [busy,setBusy]=useState(false);const [error,setError]=useState('');const [conflict,setConflict]=useState(false);
  const [tab,setTab]=useState<'details'|'design'>('details');const [preview,setPreview]=useState<Blob|null>(null);const [status,setStatus]=useState('');
  const editorId=useId();const [mobileView,setMobileView]=useState<'edit'|'preview'>('edit');
  const [exportError,setExportError]=useState(false);
  const [staleExport,setStaleExport]=useState(false);
  const generation=useRef(0),saving=useRef(false),active=useRef(true),callbacks=useRef({onSaved,onDirtyChange,onBusyChange});
  callbacks.current={onSaved,onDirtyChange,onBusyChange};
  useEffect(()=>{active.current=true;return()=>{active.current=false;};},[]);
  useEffect(()=>{callbacks.current.onDirtyChange(dirty);},[dirty]);
  useEffect(()=>{callbacks.current.onBusyChange(busy);return()=>callbacks.current.onBusyChange(false);},[busy]);
  const changed=()=>{generation.current++;setDirty(true);if(!conflict)setError('');setPreview(null);setStatus('Unsaved changes');};
  function update<K extends keyof ResumeDesign>(key:K,value:ResumeDesign[K]){setDesign(previous=>({...previous,[key]:value}));changed();}
  function section(index:number,key:'heading'|'body',value:string){update('sections',design.sections.map((item,i)=>i===index?{...item,[key]:value}:item));}
  const save=useCallback(async(copy=false)=>{
    if(saving.current)return;
    if(!title.trim()||!design.fullName.trim()||!design.sections.some(item=>item.body.trim())){setStatus('Add your name and resume content to enable saving.');return;}
    saving.current=true;setBusy(true);setError('');setExportError(false);const version=generation.current;
    try{
      const result=await workspaceAPI.saveResume({title:title.trim(),content:textOf(design),format:'TEXT',design,revision:copy?undefined:saved?.revision},copy?undefined:saved?.id);
      if(!active.current)return;
      setSaved(result);callbacks.current.onSaved(result);setConflict(false);setStaleExport(false);
      if(generation.current===version){setDirty(false);setStatus('All changes saved');}else setStatus('Saving newer edits…');
    }catch(error){if(active.current){setError(failure(error));setConflict(copy||(error as {response?:{status?:number}})?.response?.status===409);setStatus('Changes not saved');}}
    finally{saving.current=false;if(active.current)setBusy(false);}
  },[title,design,saved]);
  useEffect(()=>{
    if(!dirty||busy||conflict||error)return;
    const timer=setTimeout(()=>void save(),1100);return()=>clearTimeout(timer);
  },[dirty,busy,conflict,error,save]);
  async function document(type:'pdf'|'docx',show=false){
    if(!saved||dirty||saving.current)return;
    saving.current=true;setBusy(true);setError('');setExportError(true);const requestedGeneration=generation.current;
    try{
      const response=await api.get<Blob>(`/resumes/${saved.id}/document/${type}`,{params:{revision:saved.revision},responseType:'blob',timeout:45000});
      if(!active.current||show&&requestedGeneration!==generation.current)return;
      if(show)setPreview(response.data);else{const url=URL.createObjectURL(response.data);const link=window.document.createElement('a');link.href=url;link.download=`${saved.title.replace(/[^a-zA-Z0-9_-]/g,'-')}.${type}`;link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);}
    }catch(error){
      const response=(error as {response?:{data?:Blob}}).response?.data;
      let message=failure(error);if(response instanceof Blob)try{message=JSON.parse(await response.text()).message||message;}catch{/* Keep a readable fallback. */}
      if(active.current){setError(message);setStaleExport((error as {response?:{status?:number}})?.response?.status===409);}
    }finally{saving.current=false;if(active.current)setBusy(false);}
  }
  async function reloadSaved(){
    if(!saved||saving.current||dirty&&!window.confirm('Reload the latest saved resume and discard these unsaved edits?'))return;
    saving.current=true;setBusy(true);const expected=generation.current;
    try{
      const response=await api.get<ResumeDocument>(`/resumes/${saved.id}`);
      if(!active.current)return;
      if(generation.current!==expected){setError('Your edits changed while loading. They have been kept; retry when ready.');return;}
      setSaved(response.data);setDesign(initialDesign(response.data));setTitle(response.data.title);setPreview(null);setDirty(false);setConflict(false);setStaleExport(false);setError('');setStatus('Latest saved revision loaded');callbacks.current.onSaved(response.data);
    }catch(error){if(active.current)setError(failure(error));}finally{saving.current=false;if(active.current)setBusy(false);}
  }
  function move(index:number,direction:number){const next=[...design.sections],target=index+direction;[next[index],next[target]]=[next[target],next[index]];update('sections',next);}
  return <section className="resume-builder" aria-label="Structured resume editor">
    <header className="builder-header"><div><button className="text-link" disabled={busy} onClick={onClose}>← Resume library</button><h1>Resume editor</h1><p>Shape your resume, choose a design, and export the version you saved.</p></div><div className="builder-save"><span role="status">{busy?'Working…':status||(!dirty&&saved?'Saved resume':'Start with your own details')}</span><button className="primary-button" disabled={busy||!dirty} onClick={()=>void save()}>Save now</button></div></header>
    {initial&&!initial.design&&<p className="builder-information">Your imported text is kept in Experience below. Review and move it into the right sections. Saving updates this original; existing tailored versions keep their own snapshots.</p>}
    {error&&<div className="error-banner" role="alert">{error}{conflict?<button className="secondary-button" disabled={busy} onClick={()=>void save(true)}>Save as a new copy</button>:!exportError&&<button className="text-link" disabled={busy} onClick={()=>void save()}>Retry save</button>}{(conflict||staleExport)&&<button className="text-link" disabled={busy} onClick={()=>void reloadSaved()}>Reload latest saved resume</button>}</div>}
    <div className="builder-mobile-switch view-switch" role="group" aria-label="Document workspace"><button className="secondary-button" aria-pressed={mobileView==='edit'} aria-controls={`${editorId}-details`} onClick={()=>setMobileView('edit')}>Edit details</button><button className="secondary-button" aria-pressed={mobileView==='preview'} aria-controls={`${editorId}-document`} onClick={()=>setMobileView('preview')}>Preview document</button></div>
    <div className={`builder-columns mobile-${mobileView}`}><div className="builder-controls" id={`${editorId}-details`}>
      <div className="builder-tabs" role="group" aria-label="Resume editor view"><button aria-pressed={tab==='details'} onClick={()=>setTab('details')}>Details</button><button aria-pressed={tab==='design'} onClick={()=>setTab('design')}>Design</button></div>
      <label>Resume title<input maxLength={255} value={title} onChange={event=>{setTitle(event.target.value);changed();}}/></label>
      {tab==='details'?<><details open className="builder-section"><summary>Personal details</summary><label>Full name<input autoComplete="name" maxLength={160} value={design.fullName} onChange={event=>update('fullName',event.target.value)}/></label><label>Professional headline<input maxLength={250} value={design.headline} onChange={event=>update('headline',event.target.value)}/></label><label>Contact and links<textarea rows={3} maxLength={1000} placeholder="Location · email · phone · portfolio" value={design.contact} onChange={event=>update('contact',event.target.value)}/></label><p className="field-help">Only include details you want employers to receive.</p></details>
      {design.sections.map((item,index)=><details className="builder-section" key={index} open={index===0}><summary>{item.heading||'Untitled section'}<span>{item.body.trim()?'Added':'Empty'}</span></summary><label>Section heading<input aria-label={`Section ${index+1} heading`} maxLength={120} value={item.heading} onChange={event=>section(index,'heading',event.target.value)}/></label><label>Content<textarea aria-label={`${item.heading||'Section'} content`} rows={7} maxLength={20000} value={item.body} onChange={event=>section(index,'body',event.target.value)}/></label><div className="builder-section-actions"><button className="text-link" disabled={index===0} onClick={()=>move(index,-1)}>Move up</button><button className="text-link" disabled={index===design.sections.length-1} onClick={()=>move(index,1)}>Move down</button><button className="text-link" disabled={design.sections.length===1} onClick={()=>{if(item.body.trim()&&!window.confirm('Remove this section and its content?'))return;update('sections',design.sections.filter((_,i)=>i!==index));}}>Remove section</button></div></details>)}
      <button className="secondary-button" disabled={design.sections.length>=20} onClick={()=>update('sections',[...design.sections,{heading:'Additional experience',body:''}])}>+ Add section</button></>:<div className="builder-templates" role="group" aria-label="Resume template">{(['CLASSIC','MODERN','COMPACT'] as const).map(template=><button key={template} aria-pressed={design.template===template} onClick={()=>update('template',template)}><div className={`template-mini template-${template.toLowerCase()}`} aria-hidden="true"><b/><i/><i/><hr/><i/><i/><i/></div><strong>{template.charAt(0)+template.slice(1).toLowerCase()}</strong><small>{template==='CLASSIC'?'Balanced, clear hierarchy':template==='MODERN'?'Quiet blue headings':'More space for your experience'}</small></button>)}</div>}
    </div><aside className="builder-preview" id={`${editorId}-document`}><div className="builder-preview-header"><div><strong>{preview?'Saved PDF preview':'Live content preview'}</strong><p>{dirty?'Save your edits before generating a PDF.':'Generate a PDF to inspect the exact downloadable layout.'}</p></div><button className="secondary-button" disabled={busy||dirty||!saved} onClick={()=>void document('pdf',true)}>Preview PDF</button></div>
      {preview?<Suspense fallback={<p role="status">Loading PDF viewer…</p>}><PdfDocument file={preview} title="Saved structured resume PDF"/></Suspense>:<article className={`builder-paper template-${design.template.toLowerCase()}`}><h2>{design.fullName||'Your name'}</h2>{design.headline&&<p>{design.headline}</p>}{design.contact&&<p className="builder-contact">{design.contact}</p>}{design.sections.filter(item=>item.body.trim()).map((item,index)=><section key={index}><h3>{item.heading}</h3>{item.body.split('\n').map((line,i)=><p key={i}>{line||'\u00a0'}</p>)}</section>)}</article>}
      <div className="builder-downloads"><button className="primary-button" disabled={busy||dirty||!saved} onClick={()=>void document('pdf')}>Download PDF</button><button className="secondary-button" disabled={busy||dirty||!saved} onClick={()=>void document('docx')}>Download DOCX</button></div><p className="field-help">Exports use the saved revision. DOCX is editable; its layout can vary with installed fonts. This editor does not reconstruct an uploaded PDF's original design.</p>
    </aside></div>
  </section>;
}
