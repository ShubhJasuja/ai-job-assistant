import BrandIcon from './BrandIcon';
import {applicationProfileAPI} from './services/applicationProfile';
import { AnimatePresence, motion, useReducedMotion } from 'motion/react';
import ResumeProgress from './ResumeProgress';
import ChoiceField from './ChoiceField';
import { ChangeEvent, lazy, Suspense, useEffect, useRef, useState } from "react";
import { api } from "./services/api";
import {
  ResumeDocument,
  WorkspaceItem,
  workspaceAPI,
} from "./services/workspace";
import "./resume-studio.css";
import ResumeTour from './ResumeTour';
import ResumeChanges from './ResumeChanges';
import ResumeBuilder from './ResumeBuilder';
import { LATEX_IMPORT_CONTENT, readResumeImport, RESUME_IMPORT_HINT, resumeImportType } from './resumeImport';
const PdfDocument=lazy(()=>import('./PdfDocument'));

type Props = {
  token: string | null;
  signIn: () => void;
  initialDescription: string;
  embedded?: boolean;
  suggestedTitle?:string;
  onStateChange?: (state:{dirty:boolean;busy:boolean})=>void;
};
type Capabilities = { aiAvailable: boolean; pdfAvailable?: boolean; provider: string; model: string };
function message(e: unknown) {
  return (
    (e as { response?: { data?: { message?: string } } })?.response?.data
      ?.message ||
    (e instanceof Error
      ? e.message
      : "The request failed. Your edits are still here; please retry.")
  );
}
// This key only separates UI state between accounts; the server authorizes every request.
export default function ResumeStudio(props: Props) {
  const lastAccount = useRef("anonymous");
  if (props.token) {
    try {
      const claims = JSON.parse(atob(props.token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
      lastAccount.current = String(claims.sub || "unknown");
    } catch { lastAccount.current = "invalid"; }
  }
  return <ResumeEditor key={lastAccount.current} account={lastAccount.current} {...props} />;
}

function ResumeEditor({
  token,
  signIn,
  initialDescription,
  account,
  embedded=false,
  suggestedTitle,
  onStateChange,
}: Props & { account: string }) {
  const [step, setStep] = useState(0);
  const [builderOpen,setBuilderOpen]=useState(false);
  const [builderInitial,setBuilderInitial]=useState<ResumeDocument|null>(null);
  const [builderDirty,setBuilderDirty]=useState(false);
  const [builderBusy,setBuilderBusy]=useState(false);
  const [direction, setDirection] = useState(1);
  const reduced = useReducedMotion();
  function goStep(next: number, tour = false) {
    if (busy && !tour) return;
    if (!tour && next > 0 && (!base || baseDirty)) {setError("Save the original resume before continuing.");return;}
    if (!tour && next > 1 && !draft) {setError("Generate a tailored draft before reviewing.");return;}
    if (!tour && next > 2 && (!draft?.reviewed || draftDirty || contextDirty)) {setError("Save and approve this version before exporting.");return;}
    setDirection(next >= step ? 1 : -1); setStep(next); setLibraryOpen(next===0&&window.matchMedia('(min-width: 1101px)').matches); setError("");
    document.querySelector('.resume-studio')?.scrollIntoView({block:'start',behavior:'instant'});
  }
  const [originals, setOriginals] = useState<ResumeDocument[]>([]);
  const [libraryOpen,setLibraryOpen]=useState(()=>window.matchMedia('(min-width: 1101px)').matches);
  const [trash,setTrash]=useState<WorkspaceItem[]>([]);
  const [undoId,setUndoId]=useState<number|null>(null);
  const [versions, setVersions] = useState<WorkspaceItem[]>([]);
  const [base, setBase] = useState<ResumeDocument | null>(null);
  const [baseTitle, setBaseTitle] = useState("");
  const [baseText, setBaseText] = useState("");
  const [format, setFormat] = useState<"TEXT" | "LATEX">("TEXT");
  const [sourceText, setSourceText] = useState("");
  const [pdfPreview, setPdfPreview] = useState("");
  const [pdfFile,setPdfFile]=useState<Blob|null>(null);
  const [baseDirty, setBaseDirty] = useState(false);
  const [draft, setDraft] = useState<WorkspaceItem | null>(null);
  const [draftTitle, setDraftTitle] = useState("");
  const [draftText, setDraftText] = useState("");
  const [description, setDescription] = useState(initialDescription);
  const [draftDirty, setDraftDirty] = useState(false);
  const [contextDirty, setContextDirty] = useState(false);
  const [method, setMethod] = useState<"LOCAL" | "AI">("LOCAL");
  const methodChosen = useRef(false);
  const [consent, setConsent] = useState(false);
  const [contextOpen,setContextOpen]=useState(true);
  const [capabilities, setCapabilities] = useState<Capabilities | null>(null);
  const [busy, setBusy] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [explanation, setExplanation] = useState("");
  const [preview, setPreview] = useState(false);
  const [comparisonSide, setComparisonSide] = useState<'original' | 'proposed'>('proposed');
  const lock = useRef(false);
  useEffect(() => () => { if(pdfPreview) URL.revokeObjectURL(pdfPreview); }, [pdfPreview]);
  useEffect(() => {setPdfPreview("");setPdfFile(null);},[draft?.id,draft?.revision,draftDirty]);
  const dirty = baseDirty || draftDirty || contextDirty || builderDirty;
  useEffect(()=>{onStateChange?.({dirty,busy:!!busy||builderBusy});},[dirty,busy,builderBusy,onStateChange]);
  const originalSnapshot = draft?.originalContent ?? base?.content ?? "";

  useEffect(() => {
    if (!token) {
      setLoading(false);
      return;
    }
    let active = true;
    setLoading(true);
    Promise.all([workspaceAPI.resumes(), workspaceAPI.items(), applicationProfileAPI.get()])
      .then(([r, v, identity]) => {
        if (active) {
          setOriginals(r);
          setVersions(v.filter((i) => i.kind === "RESUME_VERSION"));
          if(embedded){const selected=identity.resumeStatus==='READY'?r.find(resume=>resume.id===identity.defaultResumeId):undefined;if(selected)chooseOriginal(selected);else if(r.length===1)chooseOriginal(r[0]);}
        }
      })
      .catch((e) => {
        if (active) setError(message(e));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    api
      .get<Capabilities>("/resume-studio/capabilities")
      .then((r) => {
        if (active) {
          setCapabilities(r.data);
          if (!methodChosen.current) setMethod(r.data.aiAvailable ? 'AI' : 'LOCAL');
        }
      })
      .catch(() => {
        if (active) setCapabilities(null);
      });
    return () => {
      active = false;
    };
  // The account-keyed editor remounts when its identity changes.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [token,embedded]);
  useEffect(() => {
    if(embedded)return;
    const unload = (e: BeforeUnloadEvent) => {
      if (dirty || lock.current || builderBusy) {
        e.preventDefault();
        e.returnValue = "";
      }
    };
    const navigate = (e: Event) => {
      if (
        lock.current || builderBusy ||
        (dirty && !window.confirm("Discard unsaved resume edits?"))
      )
        e.preventDefault();
    };
    window.addEventListener("beforeunload", unload);
    window.addEventListener("pathwise:navigate", navigate);
    return () => {
      window.removeEventListener("beforeunload", unload);
      window.removeEventListener("pathwise:navigate", navigate);
    };
  }, [dirty,embedded,builderBusy]);
  function canLeave() {
    return (
      !lock.current && !builderBusy &&
      (!dirty || window.confirm("Discard unsaved resume edits?"))
    );
  }
  async function action(label: string, work: () => Promise<void>) {
    if (lock.current) return;
    lock.current = true;
    setBusy(label);
    setError("");
    setNotice("");
    try {
      await work();
    } catch (e) {
      setError(message(e));
    } finally {
      lock.current = false;
      setBusy("");
    }
  }
  function chooseOriginal(r: ResumeDocument) {
    if (!canLeave()) return;
    setBase(r);
    setFormat(r?.format || "TEXT"); setSourceText(r?.latexSource || "");
    setStep(embedded?1:0);
    setContextOpen(true);
    setBaseTitle(r.title);
    setBaseText(r.content || "");
    setBaseDirty(false);
    setDraft(null);
    setDraftText("");
    setDraftTitle(embedded&&suggestedTitle?suggestedTitle.slice(0,255):`${r.title.slice(0, 235)} — tailored`);
    setDraftDirty(false);
    setContextDirty(false);
    setExplanation("");
    setNotice("");
    setError("");
  }
  function chooseVersion(v: WorkspaceItem) {
    if (!canLeave()) return;
    const r = originals.find((o) => o.id === v.resumeId) || null;
    setBase(r);
    setFormat(r?.format || "TEXT"); setSourceText(r?.latexSource || "");
    setBaseTitle(r?.title || "");
    setBaseText(r?.content || "");
    setBaseDirty(false);
    setStep(2);
    if(embedded)setContextOpen(false);
    setDraft(v);
    setDraftText(v.content);
    setDraftTitle(v.title);
    setDescription(v.jobDescription || "");
    setDraftDirty(false);
    setContextDirty(false);
    setExplanation("");
    setError("");
    setNotice("");
  }
  function rememberOriginal(r: ResumeDocument) {
    setOriginals((prev) => [r, ...prev.filter((o) => o.id !== r.id)]);
    setBase(r);
    setFormat(r?.format || "TEXT"); setSourceText(r?.latexSource || "");
    setBaseTitle(r.title);
    setBaseText(r.content);
    setBaseDirty(false);
  }
  function rememberBuiltOriginal(r:ResumeDocument){
    rememberOriginal(r);setDraft(null);setDraftText('');setDraftDirty(false);setContextDirty(false);
    setDraftTitle(`${r.title.slice(0,235)} — tailored`);setStep(0);setLibraryOpen(true);
    setNotice('Structured original saved. Existing tailored versions keep their own snapshots.');
  }
  function rememberVersion(v: WorkspaceItem) {
    setVersions((prev) => [v, ...prev.filter((o) => o.id !== v.id)]);
    setDraft(v);
    setDraftTitle(v.title);
    setDraftText(v.content);
    setDraftDirty(false);
    setContextDirty(false);
  }
  async function importFile(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (file) await importDocument(file);
  }
  async function importDocument(file: File) {
    if (lock.current || !canLeave()) return;
    await action("Importing and saving original…", async () => {
      const type = resumeImportType(file);
      const tex = type === "tex";
      const title=file.name.replace(/\.[^.]+$/, "").trim().slice(0,255)||"Imported resume";
      const importedPdf = type === "pdf" ? await workspaceAPI.importPdf(file,title) : undefined;
      const source = type === "pdf" ? "" : await readResumeImport(file,type);
      const text = importedPdf?.content ?? (tex ? LATEX_IMPORT_CONTENT : source);
      // Keep extracted text recoverable even if persistence fails. Imports never populate a proposed version.
      setBase(null);
      setBaseTitle(title);
      setBaseText(text);
      setBaseDirty(true);
      setDraft(null);
      setDraftText("");
      setDraftDirty(false);
      setContextDirty(false);
      setFormat(tex ? "LATEX" : "TEXT"); setSourceText(tex ? source : "");
      const saved = importedPdf ?? await workspaceAPI.saveResume({ title, content: text, format: tex ? "LATEX" : "TEXT", latexSource: tex ? source : undefined });
      rememberOriginal(saved);
      setDraftTitle(embedded&&suggestedTitle?suggestedTitle.slice(0,255):`${saved.title.slice(0, 235)} — tailored`);
      if(embedded)setStep(1);
      setExplanation("");
      setNotice(
        "Imported and saved as an original resume. Review the extracted text before tailoring.",
      );
    });
  }
  async function saveBase() {
    if (!baseTitle.trim() || !baseText.trim()) {
      setError("Give the original a title and add your resume text.");
      return;
    }
    await action("Saving original…", async () => {
      const saved = await workspaceAPI.saveResume(
        { title: baseTitle, content: baseText, revision: base?.revision, format, latexSource: format === "LATEX" ? sourceText : undefined },
        base?.id,
      );
      rememberOriginal(saved);
      if (!draftTitle) setDraftTitle(`${saved.title.slice(0, 235)} — tailored`);
      setNotice("Base resume saved.");
    });
  }
  async function removeOriginal(resume:ResumeDocument){
    if(!canLeave()||!window.confirm(`Delete original “${resume.title}”? This cannot be undone. Originals referenced by versions or application materials are protected.`))return;
    await action('Deleting original…',async()=>{
      await workspaceAPI.removeResume(resume.id);setOriginals(rows=>rows.filter(r=>r.id!==resume.id));
      if(base?.id===resume.id){setBase(null);setBaseTitle('');setBaseText('');setSourceText('');setFormat('TEXT');setBaseDirty(false);setDraft(null);setDraftDirty(false);setContextDirty(false);setStep(0);}
      setNotice('Original resume deleted. Other documents and application records were kept.');
    });
  }
  async function removeVersion(version:WorkspaceItem){
    if(!canLeave())return;
    await action('Moving version to recently deleted…',async()=>{
      await workspaceAPI.remove(version.id);setVersions(rows=>rows.filter(v=>v.id!==version.id));setTrash(rows=>[version,...rows.filter(v=>v.id!==version.id)]);setUndoId(version.id);
      if(draft?.id===version.id){setDraft(null);setDraftText('');setDraftDirty(false);setContextDirty(false);setStep(0);setLibraryOpen(true);}
      setNotice('Version moved to Recently deleted. Saved application attachments are unchanged.');
    });
  }
  async function restoreVersion(id:number){
    await action('Restoring version…',async()=>{const restored=await workspaceAPI.restore(id);setVersions(rows=>[restored,...rows.filter(v=>v.id!==id)]);setTrash(rows=>rows.filter(v=>v.id!==id));setUndoId(null);setNotice('Version restored with its saved text and LaTeX template.');});
  }
  async function generate() {
    if (!base || baseDirty) {
      setError("Save the original resume before tailoring.");
      return;
    }
    if (description.trim().length < 30) {
      setError("Paste at least 30 characters of the job description.");
      return;
    }
    if (
      draftDirty &&
      !window.confirm(
        "Create a new draft and discard unsaved edits to this version?",
      )
    )
      return;
    await action(
      method === "AI" ? "AI is preparing your draft…" : "Preparing your draft…",
      async () => {
        // A failed attempt must not leave an older draft looking like its result.
        // Previously saved versions remain available in the library.
        setDraft(null);setDraftText("");setDraftDirty(false);setPreview(false);setExplanation("");
        setStep(1);
        const result = await api.post<{
          draft: WorkspaceItem;
          explanation: string;
          warning?: string | null;
        }>(
          `/resume-studio/${base.id}/tailor`,
          {
            title:
              draftTitle.trim() || `${base.title.slice(0, 235)} — tailored`,
            jobDescription: description,
            method,
            consent,
          },
          { timeout: 105000 },
        );
        rememberVersion(result.data.draft);
        setDirection(1);setStep(2);setLibraryOpen(false);
        if(embedded)setContextOpen(false);
        setDescription(result.data.draft.jobDescription || description);
        setExplanation(result.data.explanation);
        setPreview(false);
        setNotice(result.data.warning ? "Partial AI draft saved. "+result.data.warning
          : "Tailored draft created and saved. Compare it with your original, then approve when ready.");
      },
    );
  }
  async function saveDraft() {
    if (!draft || !draftText.trim() || !draftTitle.trim()) {
      setError("A draft needs a title and resume content.");
      return;
    }
    await action("Saving draft…", async () => {
      const saved = await workspaceAPI.save(
        {
          kind: "RESUME_VERSION",
          title: draftTitle,
          content: draftText,
          resumeId: draft.resumeId,
          jobDescription: description,
          expectedOriginalContent: draft.originalContent,
          expectedRevision: draft.revision,
        },
        draft.id,
      );
      rememberVersion(saved);
      setNotice("Draft saved. Review this version before approving.");
    });
  }
  function download() {
    const url = URL.createObjectURL(
      new Blob([draftText], { type: "text/plain;charset=utf-8" }),
    );
    const a = document.createElement("a");
    a.href = url;
    a.download = `${draftTitle.replace(/[^\p{L}\p{N} _-]/gu, "").slice(0, 80) || "resume"}.txt`;
    a.click();
    URL.revokeObjectURL(url);
  }
  async function exportSource(kind: "pdf" | "tex" | "docx", previewPdf=false) {
    if(!draft) return;
    await action(kind === "pdf" ? "Rendering and validating the saved PDF…" : "Preparing the saved document…", async()=>{
      try {
        const result=await api.get(`/resume-studio/versions/${draft.id}/${kind}`, {params:{revision:draft.revision},responseType:"blob",timeout:100000});
        const url=URL.createObjectURL(result.data);
        if(previewPdf){setPdfFile(result.data);setPdfPreview(url);} else {const a=document.createElement("a");a.href=url;a.download=`tailored-resume-${draft.id}.${kind}`;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);}
        setNotice(kind === "pdf" ? draft.latexSource?"PDF compiled from this saved version. Page dimensions, page count and extracted bullet text were checked against the original. Review the visual preview before sending.":"PDF rendered from this saved version and checked for complete extractable text. Review the visual preview before sending.":kind==='docx'?"Saved editable DOCX downloaded. Review its layout in your document editor.":"Saved LaTeX source downloaded.");
      } catch(e) { const data=(e as {response?:{data?:Blob}})?.response?.data;if(data instanceof Blob){const body=JSON.parse(await data.text());throw new Error(body.message || "Export failed.");}throw e; }
    });
  }
  async function downloadOriginalPdf(){
    if(!base||baseDirty||!base.originalPdfAvailable)return;
    await action('Loading your original PDF…',async()=>{
      try{
        const response=await api.get(`/resumes/${base.id}/document/pdf`,{params:{revision:base.revision},responseType:'blob'});
        const url=URL.createObjectURL(response.data),link=document.createElement('a');link.href=url;link.download=`original-resume-${base.id}.pdf`;link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
        setNotice('Original PDF downloaded with its uploaded formatting and page count unchanged.');
      }catch(error){const data=(error as {response?:{data?:Blob}})?.response?.data;if(data instanceof Blob){const body=JSON.parse(await data.text());throw new Error(body.message||'Original PDF download failed.');}throw error;}
    });
  }
  if (!token)
    return (
      <section className="resume-studio">
        <h1>Resumes</h1>
        <p>Sign in to save your original and private tailored versions.</p>
        <button className="primary-button" onClick={signIn}>
          Sign in
        </button>
      </section>
    );
  if (loading)
    return (
      <section className="resume-studio" aria-busy="true">
        <h1>Resumes</h1>
        <p role="status">Loading your resume library…</p>
      </section>
    );
  if(builderOpen)return <ResumeBuilder initial={builderInitial} onSaved={rememberBuiltOriginal} onDirtyChange={setBuilderDirty} onBusyChange={setBuilderBusy} onClose={()=>{if(canLeave()){setBuilderOpen(false);setBuilderDirty(false);}}}/>;
  return (
    <section className={`resume-studio ${embedded?'embedded-resume':''}`} aria-busy={!!busy}>
      <header className="resume-heading">
        <div>
          <h1>{embedded?'Resume':'Resume studio'}</h1>
          <p>Tailor with confidence. Keep your original intact.</p>
        </div>
        <button
          className="secondary-button"
          disabled={!!busy}
          onClick={() => {
            if (canLeave()) {
              setStep(0);
              setBase(null);
              setBaseTitle("");
              setFormat("TEXT");setSourceText("");
              setBaseText("");
              setBaseDirty(false);
              setDraft(null);
              setDraftDirty(false);
              setContextDirty(false);
              setDraftTitle("");
              setExplanation("");
              setNotice("");
            }
          }}
        >
          New original
        </button>
      </header>
      <div className="resume-library-toolbar"><button className="secondary-button" aria-expanded={libraryOpen} aria-controls="resume-library" onClick={()=>setLibraryOpen(value=>!value)}>{libraryOpen?'Hide library':'Resume library'}</button><button className="primary-button" disabled={!!busy} onClick={()=>{if(canLeave()){setBuilderInitial(null);setBuilderOpen(true);}}}>Build a resume</button>{base&&format!=='LATEX'&&<button className="secondary-button" disabled={!!busy} onClick={()=>{if(canLeave()){setBuilderInitial(base);setBuilderOpen(true);}}}>{base.design?'Edit details & design':'Organize into sections'}</button>}</div>
      {!embedded&&<><ResumeProgress current={step} onSelect={goStep} saved={Boolean(base)&&!baseDirty} hasJob={description.trim().length>=30&&!contextDirty} generated={Boolean(draft)} reviewed={Boolean(draft?.reviewed)&&!draftDirty&&!contextDirty} />
      <ResumeTour account={account} onNavigate={next=>goStep(next,true)} /></>}
      {embedded&&<div className="embedded-resume-controls"><label>Original resume<select aria-label="Choose original resume" value={base?.id||''} disabled={!!busy} onChange={e=>{const selected=originals.find(r=>r.id===Number(e.target.value));if(selected)chooseOriginal(selected);}}><option value="">Import or choose a resume</option>{originals.map(r=><option key={r.id} value={r.id}>{r.title}</option>)}</select></label>
      <div role="group" aria-label="Resume editor view"><button className="secondary-button" aria-pressed={step===0} disabled={!!busy} onClick={()=>goStep(0)}>My resume</button><button className="secondary-button" aria-pressed={step>0} disabled={!!busy||!base||baseDirty} onClick={()=>goStep(1)}>Tailor for this role</button></div>
      {versions.some(v=>v.jobDescription===initialDescription)&&<label>Saved versions<select aria-label="Saved versions for this role" value={draft?.id||''} disabled={!!busy} onChange={e=>{const selected=versions.find(v=>v.id===Number(e.target.value));if(selected)chooseVersion(selected);}}><option value="">Choose a saved version</option>{versions.filter(v=>v.jobDescription===initialDescription).map(v=><option key={v.id} value={v.id}>{v.title}</option>)}</select></label>}</div>}
      {error && (
        <div className="resume-error" role="alert">
          {error}
        </div>
      )}
      {(busy || notice) && (
        <motion.div key={busy || notice} initial={{opacity:0,y:6}} animate={{opacity:1,y:0}} className={`resume-notice ${busy ? "operation-pending" : "operation-complete"}`} role="status">
          {busy && <span className="operation-spinner" aria-hidden="true"/>}{busy || notice}
        </motion.div>
      )}
      {undoId!==null&&<div className="resume-undo" role="status">Tailored version removed from the library.<button className="text-link" disabled={!!busy} onClick={()=>void restoreVersion(undoId)}>Undo deletion</button></div>}
      <div className={`resume-layout studio-stage-${step} ${libraryOpen?'library-open':'library-collapsed'}`} data-testid="resume-workspace" data-stage={step}>
        <aside className="resume-library" id="resume-library" aria-label="Resume library">
          <h2>
            Your originals <span>{originals.length}</span>
          </h2>
          <p>Your source of truth. Imports are saved here.</p>
          {!originals.length && (
            <p className="resume-empty">
              Import a resume or paste your text to get started.
            </p>
          )}
          {originals.map((r) => (
            <div className="resume-library-row" key={r.id}>
            <button
              disabled={!!busy}
              className={`document-row ${base?.id === r.id && !draft ? "selected" : ""}`}
              onClick={() => chooseOriginal(r)}
            >
              <strong>{r.title}</strong>
              <small>Original resume</small>
            </button>
            <button className="library-delete" aria-label={`Delete original ${r.title}`} title="Delete original" disabled={!!busy} onClick={()=>void removeOriginal(r)}><TrashIcon/></button>
            </div>
          ))}
          <h2>
            Tailored versions <span>{versions.length}</span>
          </h2>
          <p>
            Each version keeps its own original snapshot and job description.
          </p>
          {!versions.length && (
            <p className="resume-empty">Your saved drafts will appear here.</p>
          )}
          {versions.map((v) => (
            <div className="resume-library-row" key={v.id}>
            <button
              disabled={!!busy}
              className={`document-row ${draft?.id === v.id ? "selected" : ""}`}
              onClick={() => chooseVersion(v)}
            >
              <strong>{v.title}</strong>
              <small>
                {v.reviewed ? "Reviewed" : "Draft"} ·{" "}
                {new Date(v.updatedAt).toLocaleDateString()}
              </small>
            </button>
            <button className="library-delete" aria-label={`Delete tailored version ${v.title}`} title="Move to recently deleted" disabled={!!busy} onClick={()=>void removeVersion(v)}><TrashIcon/></button>
            </div>
          ))}
          <details className="resume-trash" onToggle={e=>{if(e.currentTarget.open)void workspaceAPI.trash().then(setTrash).catch(e=>setError(message(e)));}}><summary>Recently deleted</summary><p>Recover a version with its original text and LaTeX source. Application snapshots remain intact.</p>{trash.length?trash.map(v=><div className="resume-library-row" key={v.id}><span>{v.title}</span><button className="text-link" disabled={!!busy} onClick={()=>void restoreVersion(v.id)}>Restore<span className="sr-only"> {v.title}</span></button></div>):<p>No deleted versions.</p>}</details>
        </aside>
        <div className="resume-main">
          <AnimatePresence mode="wait" initial={false} custom={direction}>
          <motion.div key={step} custom={direction} variants={{enter:(d:number)=>({opacity:reduced?1:0,x:reduced?0:d*24}),center:{opacity:1,x:0},exit:(d:number)=>({opacity:reduced?1:0,x:reduced?0:-d*20})}} initial="enter" animate="center" exit="exit" transition={{duration:reduced?0:.32,ease:[.22,1,.36,1]}}>
          {step===0 && <>
          <section className="resume-panel" id="resume-original">
            <div className="resume-step">
              <span>01</span>
              <div>
                <h2>Original resume</h2>
                <p>
                  {baseDirty
                    ? "Unsaved changes — save before tailoring."
                    : base
                      ? "Saved to your account. This remains separate from tailored versions."
                      : "Importing creates and saves an original automatically."}
                </p>
              </div>
            </div>
            <fieldset disabled={!!busy}>
              <label className="resume-upload" onDragOver={e=>{e.preventDefault();e.dataTransfer.dropEffect=busy?'none':'copy';}} onDrop={e=>{e.preventDefault();if(e.dataTransfer.files.length!==1){setError('Drop one resume file at a time.');return;}void importDocument(e.dataTransfer.files[0]);}}>
                <span className="upload-title"><BrandIcon name="Resumes"/><strong>Import original (TEX, PDF or TXT)</strong></span>
                <span className="upload-hint">Drop your document here, or choose a file.</span>
                <input
                  aria-label="Import original resume"
                  type="file"
                  accept=".tex,.pdf,.txt"
                  onChange={(e) => void importFile(e)}
                />
                <small>
                  {RESUME_IMPORT_HINT}. Text-based PDFs only; review extraction before
                  use. Original PDFs keep their exact layout for unchanged downloads. Upload resumes manually on employer forms. Import .tex to preserve the template when tailoring.
                </small>
              </label>
              {base && <div className="imported-document" role="status"><BrandIcon name="Resumes"/><div><strong>{base.title}</strong><small>{format === 'LATEX' ? 'Original LaTeX template retained' : base.originalPdfAvailable ? `Original PDF retained · ${base.originalPdfPages} ${base.originalPdfPages===1?'page':'pages'}` : 'Text extracted · inspect the content below'} · {baseDirty ? 'Unsaved edits' : 'Saved to your library'}</small></div></div>}
              {base?.originalPdfAvailable&&<p className="field-help">Unchanged downloads use the exact uploaded PDF. Employer resume uploads are manual. Edited or tailored text needs a new PDF; upload the original .tex source to retain that template.</p>}
              <label>
                Document title
                <input
                  aria-label="Document title"
                  maxLength={255}
                  value={baseTitle}
                  onChange={(e) => {
                    setBaseTitle(e.target.value);
                    setBaseDirty(true);
                  }}
                  placeholder="e.g. My master resume"
                />
              </label>
              <label>
                Resume content
                <textarea
                  aria-label="Resume content"
                  readOnly={format === "LATEX"}
                  rows={10}
                  maxLength={100000}
                  value={baseText}
                  onChange={(e) => {
                    setBaseText(e.target.value);
                    setBaseDirty(true);
                  }}
                  placeholder="Paste your original resume here…"
                />
              </label>
              {format === "LATEX" && <details className="resume-ai-setup"><summary>Original LaTeX source · template retained</summary><textarea aria-label="Original LaTeX source" rows={12} value={sourceText} onChange={e=>{setSourceText(e.target.value);setBaseDirty(true);}} /><p>Source edits affect this original only after saving. Tailored versions keep their own source snapshots. Supported automatic edit regions: resumeItem arguments and item bullet text.</p></details>}
              <div className="resume-actions">
                <button
                  className="primary-button"
                  onClick={() => void saveBase()}
                  disabled={
                    !baseTitle.trim() ||
                    !baseText.trim() ||
                    (!!base && !baseDirty)
                  }
                >
                  Save resume
                </button>
                {base?.originalPdfAvailable&&<button className="secondary-button" disabled={!!busy||baseDirty} onClick={()=>void downloadOriginalPdf()}>Download original PDF</button>}
                <span>
                  {baseText.length.toLocaleString()} / 100,000 characters
                </span>
              </div>
            </fieldset>
          </section>
          <div className="studio-step-actions"><button className="primary-button" disabled={!!busy} onClick={()=>goStep(1)}>Continue to Job Description →</button></div>
          </>}
          {(step===1||embedded&&step>0) && <>
          <section className="resume-panel" id="resume-job">
            <div className="resume-step">
              <span>02</span>
              <div>
                <h2>Job description</h2>
                {embedded&&draft&&<button className="text-link" aria-expanded={contextOpen} onClick={()=>setContextOpen(value=>!value)}>{contextOpen?'Hide job details':'Edit job details'}</button>}
                <p>
                  Paste requirements from any role or industry. No job-board
                  selection needed.
                </p>
              </div>
            </div>
            <fieldset disabled={!!busy} hidden={embedded&&!!draft&&!contextOpen}>
              <label>
                Job description
                <textarea
                  aria-label="Job description"
                  rows={7}
                  maxLength={30000}
                  value={description}
                  onChange={(e) => {
                    setDescription(e.target.value);
                    setContextDirty(true);
                    if (draft) setDraftDirty(true);
                  }}
                  placeholder="Paste the role responsibilities, required skills and qualifications…"
                />
              </label>
              {draft?.analysis && !contextDirty && <aside className="requirements-panel"><h3>Detected requirements</h3><div>{draft.analysis.requiredTerms.map(term=><span key={term} className="requirement-chip">{term}</span>)}</div><p>Extracted from the saved job description. Term detection does not verify qualifications; compare each requirement with your original evidence.</p>{draft.analysis.unsupportedTerms.length>0 && <p role="alert">Terms in the edited version without original evidence: {draft.analysis.unsupportedTerms.join(', ')}. Verify and correct before approval.</p>}</aside>}
              <label>
                Version title
                <input
                  aria-label="Version title"
                  value={draftTitle}
                  maxLength={255}
                  onChange={(e) => {
                    setDraftTitle(e.target.value);
                    setContextDirty(true);
                    if (draft) setDraftDirty(true);
                  }}
                  placeholder="e.g. Operations coordinator — Acme"
                />
              </label>
              <ChoiceField label="Tailoring method" value={method} onChange={value=>{methodChosen.current=true;setMethod(value as 'LOCAL'|'AI');setConsent(false);}}
                options={[{value:'LOCAL',label:'Local refinement',hint:'Clarity, job terminology and evidence ordering'},{value:'AI',label:'AI tailoring',hint:capabilities?.aiAvailable?'Contextual rewriting and evidence review':'Setup required',disabled:!capabilities?.aiAvailable}]} />
              <p className="resume-help">
                {method === 'LOCAL' ? 'Local mode removes supported filler, clarifies work and prioritizes existing evidence. It does not perform open-ended semantic rewriting. An unchanged result will not create a duplicate draft.' : 'AI rewrites how your actual work, methods and evidenced results are explained for this job, then checks the edits against your original evidence. Missing qualifications are not added.'}{' '}
                Review every change against your original; missing qualifications must not be added.
                LaTeX versions keep bullet positions and template structure.
              </p>
              {!capabilities?.aiAvailable && (
                <details className="resume-ai-setup">
                  <summary>Set up optional AI tailoring</summary>
                  <p>
                    Create a Groq free-plan API key, then configure{" "}
                    <code>GROQ_API_KEY</code> and{" "}
                    <code>RESUME_AI_ENABLED=true</code> on the backend and
                    restart it. Keep the key out of your browser and Git. Quotas
                    apply; no key is needed for local tailoring.
                  </p>
                  <a
                    href="https://console.groq.com/keys"
                    target="_blank"
                    rel="noreferrer"
                  >
                    Get a Groq API key ↗
                  </a>
                </details>
              )}
              {method === "AI" && (
                <label className="resume-consent">
                  <input
                    type="checkbox"
                    checked={consent}
                    onChange={(e) => setConsent(e.target.checked)}
                  />
                  I agree to send my complete resume text and this job description to
                  Groq for this request. They may contain personal information.
                </label>
              )}
              <button
                className="primary-button"
                disabled={
                  !base ||
                  baseDirty ||
                  description.trim().length < 30 ||
                  (method === "AI" && !consent)
                }
                onClick={() => void generate()}
              >
                Create tailored draft
              </button>
              {(!base || baseDirty) && (
                <p className="resume-help">
                  Save your original above to enable tailoring.
                </p>
              )}
            </fieldset>
          </section>
          <div className="studio-step-actions"><button className="secondary-button" onClick={()=>goStep(0)}>← Back to Original</button>{draft&&<button className="secondary-button" onClick={()=>goStep(2)}>Return to Review →</button>}</div>
          </>}
          {(step===2||embedded&&step>0&&!!draft) && <>
          <section className="resume-panel resume-review" id="resume-review">
            <div className="resume-step">
              <span>03</span>
              <div>
                <h2>Review your tailored version</h2>
                <p>
                  {draft
                    ? draftDirty
                      ? "Unsaved changes. Save before approval or export."
                      : draft.reviewed
                        ? "Reviewed version · ready to export"
                        : "Saved draft · review required"
                    : "Your tailored draft will appear here after generation."}
                </p>
              </div>
            </div>
            {!draft ? (
              <div className="resume-empty">
                Your original is never replaced by a generated draft.
              </div>
            ) : (
              <>
                {draft.analysis && <section className="resume-score" aria-label="Job Relevance Improvement Score"><h3>Job Relevance Improvement Score</h3>{draftDirty || contextDirty ? <p>Save your changes to refresh the comparison. These edits have not been scored.</p> : <><motion.div key={`${draft.analysis.originalScore}-${draft.analysis.tailoredScore}`} initial={{opacity:.4}} animate={{opacity:1}} transition={{duration:.35}} className="resume-score-grid"><div>Original Resume Relevance<strong>{draft.analysis.originalScore === null ? "Unavailable" : `${draft.analysis.originalScore}/100`}</strong></div><div>Tailored Resume Relevance<strong>{draft.analysis.tailoredScore === null ? "Unavailable" : `${draft.analysis.tailoredScore}/100`}</strong></div><div>Improvement<strong>{draft.analysis.improvement === null ? "Unavailable" : `${draft.analysis.improvement > 0 ? "+" : ""}${draft.analysis.improvement} percentage points`}</strong></div></motion.div><p className="score-caveat">Internal relevance estimate, not an ATS score or hiring prediction. Clearer writing may keep the same score when the documented qualifications are unchanged.</p><details><summary>Requirements and change summary · {draft.analysis.changes.length} changed lines</summary><p>{draft.analysis.explanation}</p>{explanation&&<p className="resume-explanation">{explanation}</p>}<p>Required concepts: {draft.analysis.requiredTerms.join(", ") || "Not identified"}</p><p>Preferred concepts: {draft.analysis.preferredTerms.join(", ") || "None explicitly marked"}</p><p>{draft.analysis.unchangedLines} lines unchanged. Text changes: {draft.analysis.changes.length === 0 ? "None." : "Review the edits below; a changed line alone does not prove better writing."}</p>{draft.analysis.changes.map((c,i)=><article className="resume-change" key={i}><strong>{c.type} · line {c.line}</strong><div><del>{c.before || "(empty)"}</del></div><div><ins>{c.after || "(removed)"}</ins></div></article>)}</details></>}</section>}
                {draft.analysis && !draftDirty && !contextDirty && <>
                  <p className="resume-help"><strong>{draft.analysis.changes.length} changed lines.</strong>{' '}{draft.analysis.improvement!==null&&draft.analysis.improvement>0?'The increase comes from clearer requirement context or matching the job’s equivalent terminology.':draft.analysis.changes.length?'Wording changed; the measured match did not increase. A copy edit cannot create missing experience.':'No supported changes were found. Check the extracted PDF text and the missing evidence below.'}</p>
                  {!!draft.analysis.missingTerms?.length&&<p className="resume-help"><strong>Not evidenced in your original:</strong> {draft.analysis.missingTerms.join(', ')}. These requirements were not added to your resume.</p>}
                  <ResumeChanges analysis={draft.analysis} text={draftText} disabled={!!busy} onChange={text=>{setDraftText(text);setDraftDirty(true);setNotice("Original wording restored in this edit. Save the draft to persist your decision.");}} />
                </>}

                {!draft.originalContent && (
                  <p className="resume-help">
                    This older version has no stored snapshot. The comparison
                    uses the current original.
                  </p>
                )}
                <div className="resume-actions">
                  <button
                    className="secondary-button"
                    disabled={!!busy}
                    onClick={() => setPreview(!preview)}
                  >
                    {preview ? "Edit version" : "Preview version"}
                  </button>
                  <span>
                    {draftDirty
                      ? "Unsaved"
                      : draft.reviewed
                        ? "Reviewed"
                        : "Saved draft"}
                  </span>
                </div>
                {preview ? (
                  <article className="resume-paper">
                    <pre>{draftText}</pre>
                  </article>
                ) : (
                  <><div className="comparison-tabs" role="group" aria-label="Document comparison"><button className="secondary-button" aria-pressed={comparisonSide==='original'} onClick={()=>setComparisonSide('original')}>Original</button><button className="secondary-button" aria-pressed={comparisonSide==='proposed'} onClick={()=>setComparisonSide('proposed')}>Tailored</button></div><div className={`resume-comparison show-${comparisonSide}`}>
                    <label>
                      Original resume
                      <textarea
                        aria-label="Original resume"
                        readOnly
                        rows={18}
                        value={originalSnapshot}
                      />
                    </label>
                    <label>
                      Proposed version
                      <textarea
                        aria-label="Proposed version"
                        disabled={!!busy}
                        rows={18}
                        maxLength={100000}
                        value={draftText}
                        onChange={(e) => {
                          setDraftText(e.target.value);
                          setDraftDirty(true);
                        }}
                      />
                    </label>
                  </div></>
                )}
                <div className="resume-actions">
                  <button
                    className="primary-button"
                    disabled={
                      !!busy ||
                      !draftDirty ||
                      !draftText.trim() ||
                      !draftTitle.trim()
                    }
                    onClick={() => void saveDraft()}
                  >
                    Save draft version
                  </button>
                  <button
                    className="secondary-button"
                    disabled={
                      !!busy || draftDirty || contextDirty || draft.reviewed
                    }
                    onClick={() =>
                      void action("Approving version…", async () => {
                        rememberVersion(await workspaceAPI.approve(draft));
                        setNotice(
                          "Version approved. Any later edit requires review again.",
                        );
                      })
                    }
                  >
                    I reviewed this version — approve
                  </button>
                </div>

              </>
            )}
          </section>
          <div className="studio-step-actions"><button className="secondary-button" onClick={()=>goStep(1)}>← Back to Job Description</button><button className="primary-button" onClick={()=>goStep(3)} disabled={!!busy}>Continue to Export →</button></div>
          </>}
          {(step===3||embedded&&step>0&&draft?.reviewed&&!draftDirty&&!contextDirty) && <section className="resume-panel" id="resume-export"><div className="resume-step"><span>04</span><div><h2>Export your reviewed resume</h2><p>The saved, approved version is the source for every download.</p></div></div>
          {draft ? <>
          <article className="resume-paper"><pre>{draft.content}</pre></article>
                <motion.div key={String(draft.reviewed && !draftDirty)} initial={{opacity:.5,y:5}} animate={{opacity:1,y:0}} className={`export-readiness ${draft.reviewed&&!draftDirty ? "export-approved" : ""}`} role="status"><strong>{draft.reviewed && !draftDirty ? 'Reviewed version · ready to export' : 'Review required before export'}</strong><span>{draft.latexSource ? 'Original LaTeX template retained' : 'Text document · no original LaTeX template'}</span></motion.div>
                {pdfPreview && pdfFile && <div className="pdf-stage"><div className="pdf-stage-bar"><strong>Validated saved PDF</strong><a href={pdfPreview} target="_blank" rel="noopener noreferrer">Open full viewer ↗</a></div><Suspense fallback={<p role="status">Loading PDF viewer…</p>}><PdfDocument file={pdfFile} title="Validated saved resume PDF"/></Suspense></div>}
                {draft.latexSource && capabilities?.pdfAvailable === false && <p className="resume-help">PDF compilation is not enabled on this server. You can download the reviewed LaTeX source.</p>}
                {!draft.latexSource && <p className="resume-help">PDF and DOCX use this saved version. Structured originals retain their chosen template; other text originals use a clean single-column design.</p>}
                <div className="resume-actions">
                  <button
                    className="secondary-button"
                    disabled={!!busy || draftDirty || !draft.reviewed}
                    onClick={download}
                  >
                    Export text
                  </button>
                  <button
                    className="secondary-button"
                    disabled={!!busy || draftDirty || !draft.reviewed || !!draft.latexSource && capabilities?.pdfAvailable !== true}
                    onClick={() => void exportSource("pdf")}
                  >
                    {draft.latexSource ? "Download LaTeX PDF" : "Download PDF"}
                  </button>
                  {!draft.latexSource&&<><button className="secondary-button" disabled={!!busy||draftDirty||!draft.reviewed} onClick={()=>void exportSource('pdf',true)}>Preview saved PDF</button><button className="secondary-button" disabled={!!busy||draftDirty||!draft.reviewed} onClick={()=>void exportSource('docx')}>Download DOCX</button></>}
                  {draft.latexSource && <><button className="secondary-button" disabled={!!busy || draftDirty || !draft.reviewed || capabilities?.pdfAvailable !== true} onClick={()=>void exportSource("pdf",true)}>Preview validated PDF</button><button className="secondary-button" disabled={!!busy || draftDirty || !draft.reviewed} onClick={()=>void exportSource("tex")}>Download LaTeX source</button></>}
                  <button className="resume-delete" disabled={!!busy} onClick={()=>void removeVersion(draft)}>Delete version</button>
                </div>
          </> : <p>Create and review a tailored version to unlock export.</p>}
          <div className="studio-step-actions"><button className="secondary-button" onClick={()=>goStep(2,true)}>← Back to Review</button></div>
          </section>}
          </motion.div></AnimatePresence>
        </div>
        {embedded&&<aside className="resume-live-preview" aria-label="Live resume content preview"><div className="resume-live-preview-label"><strong>Content preview</strong><span>{(step===0?baseDirty:draftDirty||contextDirty)?'Unsaved edits':draft&&step>0?'Saved tailored version':'Original resume'}</span></div><article className="resume-content-paper">{(draft&&step>0?draftText:baseText).split(/\r?\n/).map((line,index)=>index===0?<h2 key={index}>{line}</h2>:/^(?:summary|profile|experience|work experience|education|projects|skills|technical skills|certifications|achievements|languages)\s*:?$/i.test(line.trim())?<h3 key={index}>{line}</h3>:<p className={/^\s*[-*•]/.test(line)?'resume-content-bullet':''} key={index}>{line||'\u00a0'}</p>)}{!baseText&&<p>Choose or import a resume to see your actual content here.</p>}</article><p className="field-help">This is a content preview. {format==='LATEX'?'Use the validated PDF preview for your retained LaTeX layout.':'Print / PDF uses the saved text layout.'}</p></aside>}
      </div>
    </section>
  );
}

function TrashIcon(){return <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" aria-hidden="true"><path d="M3 6h18M9 6V4h6v2M5 6l1 14h12l1-14M10 10v6M14 10v6"/></svg>}
