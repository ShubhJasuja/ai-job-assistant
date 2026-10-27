import { AnimatePresence, motion } from 'motion/react';
import { lazy, Suspense, Fragment, FormEvent, KeyboardEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { applicationsAPI } from './services/applications';
import { JobSearchSuggestion, JobSuggestionField, JobUserState, jobsAPI } from './services/jobs';
import { Application, Job } from './types';
import './styles.css';
import type { WorkspaceView } from './Workspace';
const Workspace = lazy(() => import('./Workspace'));
import { workspaceAPI } from './services/workspace';
import './workspace.css';
import './resume-studio.css';
const ResumeStudio = lazy(() => import('./ResumeStudio'));
const ApplicationPreparation=lazy(()=>import('./ApplicationPreparation'));
const Landing = lazy(() => import('./Landing'));
import BrandIcon from './BrandIcon';
import './design-system.css';
import './motion.css';
import ProductHeader from './ProductHeader';
import './product.css';
import './workflow.css';
import SourceStatus from './SourceStatus';
import EmployerHandoff, {useEmployerHandoff} from './EmployerHandoff';
import {employerUrl} from './services/employer';

type View = WorkspaceView | 'Discover jobs' | 'Saved jobs';
type SuggestionField = JobSuggestionField;

const navigation: { label: View; icon: string }[] = [
  { label: 'Overview', icon: '◫' },
  { label: 'Discover jobs', icon: '⌕' },
  { label: 'Saved jobs', icon: '♡' },
  { label: 'Applications', icon: '▤' },
  { label: 'Saved searches', icon: '⌁' },
  { label: 'Resumes', icon: '▧' },
  { label: 'Cover letters', icon: '✎' },
  { label: 'Interview prep', icon: '◈' },
  { label: 'Profile', icon: '◎' },
  { label: 'Settings', icon: '⚙' },
];

const JOBS_PAGE_SIZE = 24;
const navigationGroups:Record<string,string>={'Discover jobs':'Jobs','Resumes':'Resume','Interview prep':'Prepare','Profile':'Account'};

function getErrorMessage(error: unknown) {
  if (typeof error === 'object' && error !== null && 'response' in error) {
    const response = (error as { response?: { data?: { message?: string } } }).response;
    if (response?.data?.message) return response.data.message;
  }
  return error instanceof Error ? error.message : 'Something went wrong. Please try again.';
}

function formatDate(date?: string | null) {
  if (!date) return 'Posting date unavailable';
  const parsed = new Date(date);
  if (Number.isNaN(parsed.getTime())) return 'Posting date unavailable';
  const days = Math.max(0, Math.floor((Date.now() - parsed.getTime()) / 86_400_000));
  if (days === 0) return 'Today';
  if (days === 1) return 'Yesterday';
  if (days < 7) return `${days} days ago`;
  return parsed.toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
}

function initials(company?: string) {
  return (company || 'J')
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join('');
}

export default function App() {
  const [landing, setLanding] = useState(() => !window.location.hash || ['#home', '#overview', '#product', '#how-it-works'].includes(window.location.hash.toLowerCase()));
  const [view, changeView] = useState<View>(() => { let route = ''; try { route = decodeURIComponent(window.location.hash.slice(1)); } catch { /* Invalid URL falls back to discovery. */ } const next = navigation.find(n => n.label.toLowerCase() === route.toLowerCase() || route.toLowerCase()==='resume studio'&&n.label==='Resumes')?.label || 'Discover jobs'; return localStorage.getItem('jwt_token') || ['Overview','Discover jobs','Saved jobs'].includes(next) ? next : 'Discover jobs'; });
  const [requestedView, setRequestedView] = useState<View | null>(null);
  function setView(next: View) {
    if (!localStorage.getItem('jwt_token') && !['Overview', 'Discover jobs', 'Saved jobs'].includes(next)) { setRequestedView(next); setRegisterMode(false); setAuthOpen(true); return; }
    const event = new Event('pathwise:navigate', { cancelable: true });
    if (window.dispatchEvent(event)) { setPreparationJobId(null); setLanding(next === 'Overview'); changeView(next); const hash=next==='Overview'?'Home':encodeURIComponent(next); if(window.location.hash !== `#${hash}`) window.history.pushState(null, '', `#${hash}`); window.scrollTo({top:0,behavior:'instant'}); }
  }
  useEffect(() => {
    const restoreRoute = () => {
      let route = ''; try { route = decodeURIComponent(window.location.hash.slice(1)); } catch { return; }
      if (['overview','home','product','how-it-works'].includes(route.toLowerCase()) || !route) { if (window.dispatchEvent(new Event('pathwise:navigate',{cancelable:true}))) setLanding(true); else window.history.pushState(null,'',`#${encodeURIComponent(view)}`); return; }
      const next = navigation.find(n=>n.label.toLowerCase()===route.toLowerCase() || route.toLowerCase()==='resume studio'&&n.label==='Resumes')?.label || 'Discover jobs';
      if (!window.dispatchEvent(new Event('pathwise:navigate',{cancelable:true}))) { window.history.pushState(null,'',`#${encodeURIComponent(view)}`); return; }
      if (!localStorage.getItem('jwt_token') && !['Overview','Discover jobs','Saved jobs'].includes(next)) { setRequestedView(next);setAuthOpen(true);return; }
      changeView(next);
      setLanding(false);
    };
    window.addEventListener('popstate',restoreRoute);
    return ()=>window.removeEventListener('popstate',restoreRoute);
  },[view]);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [preparationJobId,setPreparationJobId]=useState<number|null>(null);
  const [pendingPreparationJobId,setPendingPreparationJobId]=useState<number|null>(null);
  const [targetJob, setTargetJob] = useState<Job | null>(null);
  const [sourceFilter,setSourceFilter]=useState('');
  const [arrangementFilter,setArrangementFilter]=useState('');
  const [employmentFilter,setEmploymentFilter]=useState('');
  const [experienceFilter,setExperienceFilter]=useState('');
  const [capabilityFilter,setCapabilityFilter]=useState('');
  const [sortMode,setSortMode]=useState<'RECENT'|'RELEVANCE'>('RECENT');
  const [postedWithinDays, setPostedWithinDays] = useState('');
  const [fullName, setFullName] = useState('');
  const [preferredRole, setPreferredRole] = useState('');
  const [homeLocation, setHomeLocation] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [jobs, setJobs] = useState<Job[]>([]);
  const [totalJobCount, setTotalJobCount] = useState(0);
  const [hasMoreJobs, setHasMoreJobs] = useState(false);
  const [applications, setApplications] = useState<Application[]>([]);
  const [applicationsError, setApplicationsError] = useState('');
  const [applicationsLoading, setApplicationsLoading] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [query, setQuery] = useState('');
  const [keywordSuggestions, setKeywordSuggestions] = useState<JobSearchSuggestion[]>([]);
  const [companySuggestions, setCompanySuggestions] = useState<JobSearchSuggestion[]>([]);
  const [skillSuggestions, setSkillSuggestions] = useState<JobSearchSuggestion[]>([]);
  const [locationSuggestions, setLocationSuggestions] = useState<JobSearchSuggestion[]>([]);
  const [activeSuggestionField, setActiveSuggestionField] = useState<SuggestionField | null>(null);
  const [activeSuggestionIndex, setActiveSuggestionIndex] = useState(-1);
  const [companyQuery, setCompanyQuery] = useState('');
  const [locationQuery, setLocationQuery] = useState('India');
  const [skillQuery, setSkillQuery] = useState('');
  const [stateFilter, setStateFilter] = useState('ALL');
  const [remoteOnly, setRemoteOnly] = useState(false);
  const [authToken, setAuthToken] = useState(() => localStorage.getItem('jwt_token'));
  const isAdmin = (() => { try { return authToken ? JSON.parse(atob(authToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))).role === 'ADMIN' : false; } catch { return false; } })();
  const [accountName, setAccountName] = useState('');
  useEffect(() => {
    let active = true;
    if (!authToken) { setAccountName(''); return; }
    void workspaceAPI.profile().then(p => { if (active) setAccountName(p.name || 'My account'); }).catch(() => undefined);
    return () => { active = false; };
  }, [authToken]);
  const [pendingState, setPendingState] = useState<JobUserState | null>(null);
  const [expandedJobIds, setExpandedJobIds] = useState<number[]>([]);
  const [manualJobOpen, setManualJobOpen] = useState(false);
  const [manualJobBusy, setManualJobBusy] = useState(false);
  const [refreshBusy, setRefreshBusy] = useState(false);
  const [manualJobError, setManualJobError] = useState('');
  const jobRequestSequence = useRef(0);
  const [manualJob, setManualJob] = useState({
    title: '',
    company: '',
    location: '',
    remoteStatus: '',
    employmentType: '',
    applicationUrl: '',
    skills: '',
    description: '',
  });
  const [savedIds, setSavedIds] = useState<number[]>(() => {
    try {
      return JSON.parse(localStorage.getItem('saved_job_ids') || '[]') as number[];
    } catch {
      return [];
    }
  });
  const [selectedJob, setSelectedJob] = useState<Job | null>(null);
  const [authOpen, setAuthOpen] = useState(false);

  useEffect(() => {
    if (localStorage.getItem('jwt_token')) return;
    let route='';try{route=decodeURIComponent(window.location.hash.slice(1)).toLowerCase();}catch{return;}
    const next=navigation.find(n=>n.label.toLowerCase()===route||route==='resume studio'&&n.label==='Resumes')?.label;
    if(next&&!['Overview','Discover jobs','Saved jobs'].includes(next)){setRequestedView(next);setAuthOpen(true);}
  },[]);

  useEffect(() => {
    if (!authOpen && !manualJobOpen && !selectedJob) return;
    const previous = document.activeElement as HTMLElement | null;
    const dialogs = document.querySelectorAll<HTMLElement>('[role="dialog"]');
    const dialog = dialogs[dialogs.length - 1];
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const controls = () => Array.from(dialog?.querySelectorAll<HTMLElement>('button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), a[href]') || []);
    controls()[0]?.focus();
    const keydown = (event: globalThis.KeyboardEvent) => {
      if (event.key === 'Escape') { setAuthOpen(false); setManualJobOpen(false); setSelectedJob(null); }
      if (event.key !== 'Tab') return;
      const nodes = controls(); const first = nodes[0]; const last = nodes[nodes.length - 1];
      if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last?.focus(); }
      else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first?.focus(); }
    };
    document.addEventListener('keydown', keydown);
    return () => { document.body.style.overflow = overflow; document.removeEventListener('keydown', keydown); previous?.focus(); };
  }, [authOpen, manualJobOpen, selectedJob]);
  const [registerMode, setRegisterMode] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [authError, setAuthError] = useState('');
  const [authBusy, setAuthBusy] = useState(false);
  const [toast, setToast] = useState('');
  const token = authToken;
  const handoff = useEmployerHandoff(token);
  const [reportBusy, setReportBusy] = useState(false);
  const [reportError, setReportError] = useState('');
  function employerOpened(job: Job) { setReportError(''); handoff.opened(job); }
  async function confirmEmployerSubmission() {
    const job = handoff.pending;
    if (!job || reportBusy) return;
    if (!token) { handoff.dismiss(job.id); setSelectedJob(job); setPendingState('APPLIED'); setRegisterMode(false); setAuthOpen(true); return; }
    setReportBusy(true); setReportError('');
    try {
      const result = await applicationsAPI.reportApplied(job.id);
      if (localStorage.getItem('jwt_token') !== token) return;
      updateLocalJobState(job, 'APPLIED'); handoff.dismiss(job.id);
      setToast(result.submissionConfirmed ? 'An employer confirmation is already recorded in your tracker.' : result.submissionMethod==='USER_REPORTED' ? 'Recorded as user-reported. No employer receipt has been verified.' : 'This application is already in your tracker.');
      void loadApplications();
    } catch (error) { setReportError(getErrorMessage(error)); }
    finally { setReportBusy(false); }
  }
  const returnPrompt = handoff.pending && <EmployerHandoff job={handoff.pending} authenticated={!!token} busy={reportBusy} error={reportError}
    confirm={()=>void confirmEmployerSubmission()} dismiss={()=>{if(handoff.pending)handoff.dismiss(handoff.pending.id);setReportError('');}}/>;
  useEffect(() => { const expired=()=>{setAuthToken(null);setAuthError('Your session expired. Sign in again to continue.');setAuthOpen(true);};window.addEventListener('pathwise:session-expired',expired);return()=>window.removeEventListener('pathwise:session-expired',expired);}, []);
  const jobsRef = useRef(jobs);
  const jobCountRef = useRef(jobs.length);

  const loadJobs = useCallback(async (append = false) => {
    const requestSequence = ++jobRequestSequence.current;
    if (append) setLoadingMore(true);
    else {
      setLoading(true);
      setLoadingMore(false);
      setLoadError('');
    }
    try {
      const filters = {
        keyword: query.trim() || undefined,
        source:sourceFilter||undefined,arrangement:arrangementFilter||undefined,employmentType:employmentFilter||undefined,experience:experienceFilter||undefined,capability:capabilityFilter||undefined,sort:sortMode,
        postedWithinDays: postedWithinDays ? Number(postedWithinDays) : undefined,
        company: companyQuery.trim() || undefined,
        location: locationQuery.trim() || undefined,
        skill: skillQuery.trim() || undefined,
        remote: remoteOnly ? true : undefined,
        state: view === 'Saved jobs' && token ? 'SAVED' : stateFilter,
        offset: append ? jobCountRef.current : 0,
        limit: JOBS_PAGE_SIZE,
      };
      const result = token
        ? await jobsAPI.discoverPage(filters)
        : await jobsAPI.searchPage({ ...filters, active: true });
      if (requestSequence !== jobRequestSequence.current) return;
      const updatedJobs = append ? [...jobsRef.current, ...result.items] : result.items;
      jobsRef.current = updatedJobs;
      jobCountRef.current = updatedJobs.length;
      setJobs(updatedJobs);
      setTotalJobCount(result.totalElements);
      setHasMoreJobs(result.hasNext);
      if (token) {
        const pageSavedIds = result.items.filter((job) => job.userState === 'INTERESTED').map((job) => job.id);
        setSavedIds((current) => Array.from(new Set([...current, ...pageSavedIds])));
      }
    } catch (error) {
      if (requestSequence !== jobRequestSequence.current) return;
      if (append) setToast(getErrorMessage(error));
      else setLoadError(getErrorMessage(error));
    } finally {
      if (requestSequence === jobRequestSequence.current) {
        if (append) setLoadingMore(false);
        else setLoading(false);
      }
    }
  }, [token, companyQuery, locationQuery, query, remoteOnly, skillQuery, stateFilter, view, postedWithinDays,sourceFilter,arrangementFilter,employmentFilter,experienceFilter,capabilityFilter,sortMode]);

  async function loadApplications() {
    setApplicationsLoading(true);
    setApplicationsError('');
    try {
      setApplications(await applicationsAPI.list());
    } catch (error) {
      setApplicationsError(getErrorMessage(error));
    } finally {
      setApplicationsLoading(false);
    }
  }

  async function refreshJobSources() {
    if (!token) {
      openAuth();
      return;
    }
    setRefreshBusy(true);
    try {
      const summary = await jobsAPI.refreshSources();
      await loadJobs();
      const failedSources = summary.sources.filter((source) => !source.successful).map((source) => source.source);
      setToast(failedSources.length
        ? `Some sources were unavailable: ${failedSources.join(', ')}`
        : `Job refresh complete: ${summary.added} new, ${summary.updated} updated`);
    } catch (error) {
      setToast(getErrorMessage(error));
    } finally {
      setRefreshBusy(false);
    }
  }

  useEffect(() => {
    if (landing) return;
    const timeout = window.setTimeout(() => void loadJobs(), 250);
    return () => window.clearTimeout(timeout);
  }, [loadJobs, landing]);

  useEffect(() => {
    const value = query.trim();
    if (!value) {
      setKeywordSuggestions([]);
      return;
    }
    let cancelled = false;
    const timeout = window.setTimeout(() => {
      void jobsAPI.suggestions(value, 'keyword')
        .then((result) => { if (!cancelled) setKeywordSuggestions(result); })
        .catch((error) => { if (!cancelled) console.error('Could not load search suggestions:', error); });
    }, 160);
    return () => {
      cancelled = true;
      window.clearTimeout(timeout);
    };
  }, [query]);

  useEffect(() => {
    const value = locationQuery.trim();
    if (!value) {
      setLocationSuggestions([]);
      return;
    }
    let cancelled = false;
    const timeout = window.setTimeout(() => {
      void jobsAPI.suggestions(value, 'location')
        .then((result) => { if (!cancelled) setLocationSuggestions(result); })
        .catch((error) => { if (!cancelled) console.error('Could not load location suggestions:', error); });
    }, 160);
    return () => {
      cancelled = true;
      window.clearTimeout(timeout);
    };
  }, [locationQuery]);

  useEffect(() => {
    const value = companyQuery.trim();
    if (!value) {
      setCompanySuggestions([]);
      return;
    }
    let cancelled = false;
    const timeout = window.setTimeout(() => {
      void jobsAPI.suggestions(value, 'company')
        .then((result) => { if (!cancelled) setCompanySuggestions(result); })
        .catch((error) => { if (!cancelled) console.error('Could not load company suggestions:', error); });
    }, 160);
    return () => {
      cancelled = true;
      window.clearTimeout(timeout);
    };
  }, [companyQuery]);

  useEffect(() => {
    const value = skillQuery.trim();
    if (!value) {
      setSkillSuggestions([]);
      return;
    }
    let cancelled = false;
    const timeout = window.setTimeout(() => {
      void jobsAPI.suggestions(value, 'skill')
        .then((result) => { if (!cancelled) setSkillSuggestions(result); })
        .catch((error) => { if (!cancelled) console.error('Could not load skill suggestions:', error); });
    }, 160);
    return () => {
      cancelled = true;
      window.clearTimeout(timeout);
    };
  }, [skillQuery]);

  useEffect(() => {
    if (token) void loadApplications();
    else setApplications([]);
  }, [token]);

  useEffect(() => {
    if (!token) localStorage.setItem('saved_job_ids', JSON.stringify(savedIds));
  }, [savedIds, token]);

  useEffect(() => {
    if (!toast) return;
    const timeout = window.setTimeout(() => setToast(''), 3200);
    return () => window.clearTimeout(timeout);
  }, [toast]);

  const filteredJobs = useMemo(() => {
    // The API owns keyword synonyms, multi-term matching, and remote filters.
    // Only anonymous bookmarks need an additional local filter.
    return jobs.filter((job) => job.isActive !== false &&
      (token || view !== 'Saved jobs' || savedIds.includes(job.id)));
  }, [jobs, savedIds, token, view]);

  const remoteCount = jobs.filter((job) => /remote/i.test(`${job.remoteStatus || ''} ${job.location || ''}`)).length;
  const companiesCount = new Set(jobs.map((job) => job.company).filter(Boolean)).size;

  function updateLocalJobState(job: Job, state: JobUserState) {
    setJobs((current) => {
      const updatedJobs = current.map((item) => item.id === job.id ? { ...item, userState: state } : item);
      jobsRef.current = updatedJobs;
      return updatedJobs;
    });
    if (state === 'INTERESTED') setSavedIds((current) => current.includes(job.id) ? current : [...current, job.id]);
    else setSavedIds((current) => current.filter((id) => id !== job.id));
  }

  async function updateJobState(job: Job, state: JobUserState) {
    if (!token) {
      setSelectedJob(job);
      setPendingState(state);
      setAuthError('');
      setAuthOpen(true);
      return;
    }
    try {
      if (state === 'APPLIED') await applicationsAPI.reportApplied(job.id);
      else await jobsAPI.updateState(job.id, state);
      updateLocalJobState(job, state);
      if (state === 'APPLIED') await loadApplications();
      setToast(state === 'INTERESTED' ? 'Saved to your shortlist' : state === 'NOT_INTERESTED' ? 'We’ll show fewer roles like this' : state === 'APPLIED' ? 'Marked as applied and added to your tracker' : 'Removed from your saved roles');
      if (state !== 'APPLIED') await loadJobs();
    } catch (error) {
      setToast(getErrorMessage(error));
    }
  }

  function toggleSaved(job: Job) {
    const isSaved = savedIds.includes(job.id);
    if (!token) {
      setSavedIds((current) => isSaved ? current.filter((id) => id !== job.id) : [...current, job.id]);
      setToast(isSaved ? 'Removed from your saved jobs' : 'Saved to your shortlist');
      return;
    }

    void updateJobState(job, isSaved ? 'NONE' : 'INTERESTED');
  }

  function chooseSuggestion(field: SuggestionField, value: string) {
    if (field === 'keyword') setQuery(value);
    else if (field === 'company') setCompanyQuery(value);
    else if (field === 'skill') setSkillQuery(value);
    else setLocationQuery(value);
    setActiveSuggestionField(null);
    setActiveSuggestionIndex(-1);
  }

  function handleSuggestionKeyDown(
    event: KeyboardEvent<HTMLInputElement>,
    field: SuggestionField,
    suggestions: JobSearchSuggestion[],
  ) {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      setActiveSuggestionField(field);
      setActiveSuggestionIndex((index) => {
        if (suggestions.length === 0) return -1;
        const direction = event.key === 'ArrowDown' ? 1 : -1;
        if (index < 0) return direction > 0 ? 0 : suggestions.length - 1;
        return (index + direction + suggestions.length) % suggestions.length;
      });
    } else if (event.key === 'Enter' && activeSuggestionField === field && activeSuggestionIndex >= 0) {
      event.preventDefault();
      const suggestion = suggestions[activeSuggestionIndex];
      if (suggestion) chooseSuggestion(field, suggestion.value);
    } else if (event.key === 'Escape') {
      setActiveSuggestionField(null);
      setActiveSuggestionIndex(-1);
    }
  }

  async function submitApplication(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAuthError('');
    setAuthBusy(true);
    try {
      if (registerMode && password !== confirmPassword) throw new Error('Passwords do not match.');
      const result = await jobsAPI.authenticate(email, password, registerMode, { name: fullName, preferredRole, location: homeLocation });
      localStorage.setItem('jwt_token', result.accessToken);
      if (result.refreshToken) localStorage.setItem('refresh_token', result.refreshToken);
      setAuthToken(result.accessToken);
      setAuthOpen(false);
      setPassword('');
      setToast(registerMode ? 'Your workspace is ready. Complete your profile to improve matches.' : 'Welcome back');
      if(pendingPreparationJobId!==null){setView('Applications');setPreparationJobId(pendingPreparationJobId);setPendingPreparationJobId(null);}else setView(requestedView || 'Overview'); setRequestedView(null);
      if (selectedJob && pendingState) {
        const job = selectedJob;
        const state = pendingState;
        setPendingState(null);
        try {
          if (state === 'APPLIED') await applicationsAPI.reportApplied(job.id);
          else await jobsAPI.updateState(job.id, state);
          if (state === 'APPLIED') await loadApplications();
          setToast(state === 'INTERESTED' ? 'Saved to your shortlist' : state === 'NOT_INTERESTED' ? 'We’ll show fewer roles like this' : 'Marked as applied and added to your tracker');
        } catch (error) {
          setToast(getErrorMessage(error));
        }
        setSelectedJob(null);
      } else if (selectedJob) {
        try {
          await applicationsAPI.create(selectedJob.id);
          await loadApplications();
          setToast('Job added to your application tracker');
        } catch (error) {
          setToast(getErrorMessage(error));
        }
      }
    } catch (error) {
      setAuthError(getErrorMessage(error));
    } finally {
      setAuthBusy(false);
    }
  }

  function openAuth() {
    setSelectedJob(null);
    setPendingState(null);
    setAuthError('');
    setAuthOpen(true);
  }

  async function submitManualJob(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setManualJobError('');
    if (!token) {
      setManualJobError('Sign in to add a job to the shared job board.');
      setAuthOpen(true);
      return;
    }
    setManualJobBusy(true);
    try {
      await jobsAPI.create({
        title: manualJob.title.trim(),
        company: manualJob.company.trim(),
        location: manualJob.location.trim() || undefined,
        remoteStatus: manualJob.remoteStatus || undefined,
        employmentType: manualJob.employmentType.trim() || undefined,
        applicationUrl: manualJob.applicationUrl.trim() || undefined,
        skills: manualJob.skills.split(',').map((skill) => skill.trim()).filter(Boolean),
        description: manualJob.description.trim() || undefined,
      });
      setManualJobOpen(false);
      setManualJob({ title: '', company: '', location: '', remoteStatus: '', employmentType: '', applicationUrl: '', skills: '', description: '' });
      setToast('Job added to the discovery feed');
      await loadJobs();
    } catch (error) {
      setManualJobError(getErrorMessage(error));
    } finally {
      setManualJobBusy(false);
    }
  }

  function prepareApplication(jobId:number) {
    setSelectedJob(null);
    if(!token){setPendingPreparationJobId(jobId);setRequestedView('Applications');openAuth();return;}
    setView('Applications');setPreparationJobId(jobId);
  }
  function toggleExplanation(jobId: number) {
    setExpandedJobIds((current) => current.includes(jobId)
      ? current.filter((id) => id !== jobId)
      : [...current, jobId]);
  }

  return (
    <div className={`app-shell ${landing ? 'show-landing' : ''}`}>
      <a className="skip-link" href={landing ? '#landing-content' : '#workspace-content'}>Skip to content</a>
      {landing && <Suspense fallback={<div className="landing-loading" role="status">↗ Pathwise</div>}><Landing token={token} accountName={accountName} navigate={next=>setView(next as View)} signOut={()=>{localStorage.removeItem('jwt_token');localStorage.removeItem('refresh_token');window.location.hash='Home';window.location.reload();}} enter={() => setView('Discover jobs')} signIn={() => { setRegisterMode(false); openAuth(); }} /></Suspense>}
      {!landing && <div>
      <ProductHeader authenticated={!!token} name={accountName} navigate={next=>setView(next as View)} signIn={openAuth} signOut={()=>{localStorage.removeItem('jwt_token');localStorage.removeItem('refresh_token');window.location.hash='Home';window.location.reload();}} />
      {!selectedJob && !authOpen && returnPrompt}
      <aside className="sidebar">
        <a className="brand" href="#Overview" onClick={e => { e.preventDefault(); setView('Overview'); }} aria-label="Pathwise home">
          <span className="brand-mark"><span /></span>
          <span className="brand-name">pathwise<span>.</span></span>
        </a>

        <div className="workspace-label">YOUR JOB SEARCH</div>
        <nav className="sidebar-nav" aria-label="Main navigation">
          {navigation.map((item) => (
            <Fragment key={item.label}>
            {navigationGroups[item.label]&&<div className="nav-section">{navigationGroups[item.label]}</div>}
            <button
              className={`nav-item ${view === item.label ? 'active' : ''}`}
              data-route={item.label}
              aria-current={view === item.label ? 'page' : undefined}
              onClick={() => setView(item.label)}
            >
              {view === item.label && <motion.span className="nav-active-indicator" layoutId="active-navigation" transition={{duration:.28,ease:[.22,1,.36,1]}} />}
              <span className="nav-icon" aria-hidden="true"><BrandIcon name={item.label} /></span>
              <span>{item.label==='Overview'?'Home':item.label==='Resumes'?'Resume Studio':item.label}</span>
              {item.label === 'Saved jobs' && savedIds.length > 0 && <span className="nav-count">{savedIds.length}</span>}
            </button>
            </Fragment>
          ))}
        </nav>

        <div className="sidebar-spacer" />
        <div className="sidebar-tip">
          <span className="tip-spark">✳</span>
          <p className="tip-title">Your next step, on your terms.</p>
          <p className="tip-copy">Compare the evidence. Review your materials. You decide when to apply.</p>
        </div>
        <div className="sidebar-footer">
          <span className="avatar avatar-small">{token?initials(accountName):'P'}</span>
          <span className="profile-copy"><strong>{token ? accountName || 'My account' : 'Explore Pathwise'}</strong><small>{token ? 'Account connected' : 'Personal job search'}</small></span>
          <button className="more-button" aria-label="Account options" onClick={token ? () => { localStorage.removeItem('jwt_token'); localStorage.removeItem('refresh_token'); window.location.reload(); } : openAuth}>
            {token ? '↪' : '···'}
          </button>
        </div>
      </aside>

      <main className="main-area" id="workspace-content" tabIndex={-1}>
        <header className="topbar">
          <button aria-label="Search jobs" className="global-search" onClick={() => setView('Discover jobs')}><span aria-hidden="true">⌕</span><span>Find your next opportunity</span><kbd>Search jobs</kbd></button>
          <div className="topbar-actions">
            <span className="today-date">{new Date().toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' })}</span>
            <span className="topbar-divider" />
            {token ? (
              <button className="user-chip" onClick={() => setView('Settings')}>
                <span className="avatar avatar-top">{initials(accountName)}</span><span>{accountName || 'My account'}</span><span className="chevron">⌄</span>
              </button>
            ) : (
              <><button className="sign-in-button" onClick={() => { setRegisterMode(false); openAuth(); }}>Sign in</button><button className="primary-button" onClick={() => { openAuth(); setRegisterMode(true); }}>Create account →</button></>
            )}
          </div>
        </header>

        <div className="page-content"><Suspense fallback={<div className="workspace-loading" role="status">Loading your workspace…</div>}>
          {view === 'Applications' && preparationJobId!==null && token ? <ApplicationPreparation key={`${token}-${preparationJobId}`} jobId={preparationJobId} done={()=>{setPreparationJobId(null);void loadApplications();}} tailor={job=>{setTargetJob(job);setView('Resumes');}} /> : view === 'Resumes' ? <ResumeStudio token={token} signIn={openAuth} initialDescription={targetJob?.description || ''} /> : !['Discover jobs', 'Saved jobs'].includes(view) ? <Workspace prepare={prepareApplication} key={view} view={view as WorkspaceView} token={token} signIn={openAuth} navigate={next => setView(next as View)} targetJob={targetJob} discover={filters => { setQuery(filters.keyword || ''); setLocationQuery(filters.location || ''); setCompanyQuery(filters.company || ''); setSkillQuery(filters.skill || ''); setRemoteOnly(Boolean(filters.remote)); setPostedWithinDays(filters.postedWithinDays || ''); setStateFilter('ALL'); setView('Discover jobs'); }} /> : <>
          {view === 'Overview' && (
            <>
              <section className="welcome-row">
                <div>
                  <div className="eyebrow"><span className="eyebrow-dot" /> YOUR CAREER, IN GOOD COMPANY</div>
                  <h1>Make your next move<br /><em>your best one.</em></h1>
                  <p className="welcome-copy">A calmer, smarter way to find work that fits the life you want.</p>
                </div>
                <div className="welcome-art" aria-hidden="true">
                  <div className="art-orbit orbit-one" /><div className="art-orbit orbit-two" />
                  <div className="art-sun" /><div className="art-hill hill-back" /><div className="art-hill hill-front" />
                  <span className="art-star star-one">✳</span><span className="art-star star-two">✦</span>
                  <div className="art-note"><span>✦</span> Your next chapter awaits</div>
                </div>
              </section>

              <section className="stats-grid" aria-label="Job search summary">
                <article className="stat-card">
                  <div className="stat-top"><span className="stat-icon icon-lilac">⌕</span><span className="stat-label">OPEN OPPORTUNITIES</span></div>
                  <div className="stat-value">{loading ? '—' : totalJobCount}</div>
                  <div className="stat-foot"><span className="stat-dot dot-violet" /> Roles in your discovery feed</div>
                </article>
                <article className="stat-card">
                  <div className="stat-top"><span className="stat-icon icon-peach">✳</span><span className="stat-label">COMPANIES TO EXPLORE</span></div>
                  <div className="stat-value">{loading ? '—' : companiesCount}</div>
                  <div className="stat-foot"><span className="stat-dot dot-orange" /> Across your current listings</div>
                </article>
                <article className="stat-card">
                  <div className="stat-top"><span className="stat-icon icon-mint">⌁</span><span className="stat-label">REMOTE-FRIENDLY</span></div>
                  <div className="stat-value">{loading ? '—' : remoteCount}</div>
                  <div className="stat-foot"><span className="stat-dot dot-green" /> Roles with location flexibility</div>
                </article>
                <article className="stat-card stat-highlight">
                  <div className="stat-top"><span className="stat-icon icon-white">♡</span><span className="stat-label">YOUR SHORTLIST</span></div>
                  <div className="stat-value">{savedIds.length}</div>
                  <button className="stat-link" onClick={() => setView('Saved jobs')}>Review saved roles <span>→</span></button>
                </article>
              </section>
            </>
          )}

          <section className="jobs-section">
            <div className="section-heading">
              <div>
                <div className="section-kicker">{view === 'Saved jobs' ? 'KEEP YOUR FAVORITES CLOSE' : 'EMPLOYER JOB BOARDS'}</div>
                <h2>{view === 'Saved jobs' ? 'Your shortlist' : view === 'Discover jobs' ? 'Discover jobs' : view === 'Applications' ? 'Your application journey' : 'A few places to start'}</h2>
                <p>{view === 'Saved jobs' ? 'The roles you have saved for a closer look.' : view === 'Applications' ? 'Keep your applications moving, one thoughtful step at a time.' : 'Search active openings, compare requirements, and prepare your application.'}</p>
              </div>
              <div className="section-heading-actions">
                {view !== 'Applications' && <label className="freshness-control">Listing date<select aria-label="Posted within" value={postedWithinDays} onChange={e=>setPostedWithinDays(e.target.value)}><option value="">All dates · newest first</option><option value="1">Past 24 hours</option><option value="7">Past 7 days</option><option value="30">Past 30 days</option></select></label>}
                {view !== 'Applications' && isAdmin && <button className="secondary-button" onClick={() => void refreshJobSources()} disabled={refreshBusy}>{refreshBusy ? 'Refreshing…' : '↻ Refresh jobs'}</button>}
                {view !== 'Applications' && token && <button className="secondary-button" onClick={() => void workspaceAPI.save({ kind: 'SAVED_SEARCH', title: query || 'My job search', content: JSON.stringify({keyword:query,location:locationQuery,company:companyQuery,skill:skillQuery,remote:remoteOnly,postedWithinDays}) }).then(()=>setToast('Search saved to your workspace')).catch(error=>setToast(getErrorMessage(error)))}>Save search</button>}
                {view !== 'Applications' && isAdmin && <button className="secondary-button add-job-button" onClick={() => setManualJobOpen(true)}>＋ Add a job</button>}
                {view !== 'Discover jobs' && <button className="text-link" onClick={() => setView('Discover jobs')}>Browse all roles <span>↗</span></button>}
              </div>
            </div>

            {view === 'Applications' ? (
              !token ? (
                <div className="empty-state application-empty">
                  <div className="empty-illustration">▤</div>
                  <h3>Your journey starts with one application</h3>
                  <p>Sign in to see your applications, keep track of next steps, and make the process feel a little more manageable.</p>
                  <button className="primary-button" onClick={openAuth}>Sign in to get started <span>→</span></button>
                </div>
              ) : applicationsLoading ? (
                <div className="job-list">
                  {[0, 1].map((item) => <div className="job-skeleton" key={item}><span /><div><i /><i /><i /></div></div>)}
                </div>
              ) : applicationsError ? (
                <div className="empty-state error-state">
                  <div className="empty-illustration">!</div>
                  <h3>We couldn’t load your application tracker</h3>
                  <p>{applicationsError}</p>
                  <button className="secondary-button" onClick={() => void loadApplications()}>Try again <span>↻</span></button>
                </div>
              ) : applications.length === 0 ? (
                <div className="empty-state application-empty">
                  <div className="empty-illustration">▤</div>
                  <h3>Your journey starts with one application</h3>
                  <p>Track roles you’re pursuing, keep your next steps in one place, and make the process feel a little more manageable.</p>
                  <button className="primary-button" onClick={() => setView('Discover jobs')}>Discover roles <span>→</span></button>
                </div>
              ) : (
                <div className="application-list">
                  {applications.map((application) => (
                    <article className="application-card" key={application.id}>
                      <div className="company-mark company-2">{initials(application.company)}</div>
                      <div className="application-main">
                        <strong>{application.jobTitle}</strong>
                        <span>{application.company} <i>·</i> {application.location || 'Location flexible'}</span>
                        {application.notes && <small>{application.notes}</small>}
                      </div>
                      <div className={`application-status status-${application.status.toLowerCase()}`}>{application.status.replace(/_/g, ' ')}</div>
                      <span className="application-date">Added {formatDate(application.createdAt)}</span>
                      {application.applicationUrl && <a className="application-link" href={application.applicationUrl} target="_blank" rel="noreferrer" aria-label={`Open ${application.jobTitle} application page`}>↗</a>}
                    </article>
                  ))}
                </div>
              )
            ) : (
              <>
                <div className="discovery-search-row">
                  <div className="autocomplete-field search-autocomplete">
                    <label className="search-box">
                      <span className="search-icon">⌕</span>
                      <input
                        role="combobox"
                        aria-label="Search jobs by role, technology, or company"
                        aria-autocomplete="list"
                        aria-expanded={activeSuggestionField === 'keyword' && keywordSuggestions.length > 0}
                        aria-controls="keyword-suggestions"
                        aria-activedescendant={activeSuggestionField === 'keyword' && activeSuggestionIndex >= 0
                          ? `keyword-suggestion-${activeSuggestionIndex}` : undefined}
                        value={query}
                        onFocus={() => { setActiveSuggestionField('keyword'); setActiveSuggestionIndex(-1); }}
                        onBlur={() => { setActiveSuggestionField(null); setActiveSuggestionIndex(-1); }}
                        onChange={(event) => { setQuery(event.target.value); setKeywordSuggestions([]); setActiveSuggestionIndex(-1); }}
                        onKeyDown={(event) => handleSuggestionKeyDown(event, 'keyword', keywordSuggestions)}
                        placeholder="Search roles, technologies, companies..."
                      />
                      {query && <button type="button" aria-label="Clear search" onClick={() => { setQuery(''); setActiveSuggestionIndex(-1); }}>×</button>}
                    </label>
                    {activeSuggestionField === 'keyword' && keywordSuggestions.length > 0 && (
                      <div className="suggestion-list" id="keyword-suggestions" role="listbox" aria-label="Search suggestions">
                        {keywordSuggestions.map((suggestion, index) => (
                          <button
                            type="button"
                            role="option"
                            id={`keyword-suggestion-${index}`}
                            aria-selected={index === activeSuggestionIndex}
                            className="suggestion-option"
                            key={`${suggestion.category}-${suggestion.value}`}
                            onMouseDown={(event) => event.preventDefault()}
                            onClick={() => chooseSuggestion('keyword', suggestion.value)}
                          >
                            <span>{suggestion.value}</span>
                            <small>{suggestion.category.toLowerCase()}</small>
                          </button>
                        ))}
                      </div>
                    )}
                  </div>
                  <div className="autocomplete-field filter-autocomplete location-autocomplete">
                    <input
                      role="combobox"
                      aria-label="Filter by location"
                      aria-autocomplete="list"
                      aria-expanded={activeSuggestionField === 'location' && locationSuggestions.length > 0}
                      aria-controls="location-suggestions"
                      aria-activedescendant={activeSuggestionField === 'location' && activeSuggestionIndex >= 0
                        ? `location-suggestion-${activeSuggestionIndex}` : undefined}
                      value={locationQuery}
                      onFocus={() => { setActiveSuggestionField('location'); setActiveSuggestionIndex(-1); }}
                      onBlur={() => { setActiveSuggestionField(null); setActiveSuggestionIndex(-1); }}
                      onChange={(event) => { setLocationQuery(event.target.value); setLocationSuggestions([]); setActiveSuggestionIndex(-1); }}
                      onKeyDown={(event) => handleSuggestionKeyDown(event, 'location', locationSuggestions)}
                      placeholder="Location"
                    />
                    {activeSuggestionField === 'location' && locationSuggestions.length > 0 && (
                      <div className="suggestion-list" id="location-suggestions" role="listbox" aria-label="Location suggestions">
                        {locationSuggestions.map((suggestion, index) => (
                          <button
                            type="button"
                            role="option"
                            id={`location-suggestion-${index}`}
                            aria-selected={index === activeSuggestionIndex}
                            className="suggestion-option"
                            key={suggestion.value}
                            onMouseDown={(event) => event.preventDefault()}
                            onClick={() => chooseSuggestion('location', suggestion.value)}
                          >
                            <span>{suggestion.value}</span>
                            <small>{suggestion.matches} jobs</small>
                          </button>
                        ))}
                      </div>
                    )}
                  </div>
                </div>
                <div className="job-toolbar">
                  <button className={`filter-button ${remoteOnly ? 'filter-active' : ''}`} onClick={() => setRemoteOnly((value) => !value)}>
                    <span>☷</span> Remote friendly <span className="filter-toggle">{remoteOnly ? '✓' : '+'}</span>
                  </button>
                  <button className="quick-filter" aria-pressed={employmentFilter==='INTERNSHIP'} onClick={()=>setEmploymentFilter(value=>value==='INTERNSHIP'?'':'INTERNSHIP')}>Internships</button>
                  <button className="quick-filter" aria-pressed={experienceFilter==='ENTRY_LEVEL'} onClick={()=>setExperienceFilter(value=>value==='ENTRY_LEVEL'?'':'ENTRY_LEVEL')}>Entry level</button>
                  <button className="quick-filter" aria-pressed={postedWithinDays==='7'} onClick={()=>setPostedWithinDays(value=>value==='7'?'':'7')}>Past week</button>
                  {token && <label className="state-filter-label">Show
                    <select value={stateFilter} onChange={(event) => setStateFilter(event.target.value)}>
                      <option value="ALL">All jobs</option>
                      <option value="INTERESTED">Interested</option>
                      <option value="NOT_INTERESTED">Not interested</option>
                      <option value="APPLIED">Applied</option>
                    </select>
                  </label>}
                  <div className="results-count">
                    {loading ? 'Finding roles...' : totalJobCount > filteredJobs.length
                      ? `${filteredJobs.length} of ${totalJobCount} roles`
                      : `${totalJobCount} ${totalJobCount === 1 ? 'role' : 'roles'}`}
                  </div>
                  <label className="sort-results">Sort by<select aria-label="Sort results" title="Relevance orders keyword matches and your saved profile terms; it is separate from the fit estimate." value={sortMode} onChange={e=>setSortMode(e.target.value as 'RECENT'|'RELEVANCE')}><option value="RECENT">Newest first</option><option value="RELEVANCE">Relevance</option></select></label>
                </div>
                <button className="text-link filter-disclosure" aria-expanded={filtersOpen} aria-controls="discovery-filters" onClick={()=>setFiltersOpen(!filtersOpen)}>{filtersOpen ? "Hide filters" : "Show filters"} · Company, skills & preferences</button>
                {Boolean(companyQuery||skillQuery||sourceFilter||arrangementFilter||employmentFilter||experienceFilter||capabilityFilter||remoteOnly||postedWithinDays||stateFilter!=='ALL')&&<div className="active-search-filters" role="region" aria-label="Active search filters">
                  {[companyQuery&&`Company: ${companyQuery}`,skillQuery&&`Skill: ${skillQuery}`,sourceFilter&&`Source: ${sourceFilter}`,arrangementFilter&&`Work: ${arrangementFilter.replace(/_/g,' ').toLowerCase()}`,employmentFilter&&`Type: ${employmentFilter.toLowerCase().replace(/_/g,' ')}`,experienceFilter&&`Level: ${experienceFilter.replace(/_/g,' ').toLowerCase()}`,capabilityFilter&&'Application method selected',remoteOnly&&'Remote',postedWithinDays&&`Past ${postedWithinDays} days`,stateFilter!=='ALL'&&`Show: ${stateFilter.toLowerCase().replace(/_/g,' ')}`].filter(Boolean).map(value=><span key={String(value)}>{value}</span>)}
                  <button className="text-link" onClick={()=>{setCompanyQuery('');setSkillQuery('');setSourceFilter('');setArrangementFilter('');setEmploymentFilter('');setExperienceFilter('');setCapabilityFilter('');setRemoteOnly(false);setPostedWithinDays('');setStateFilter('ALL');}}>Reset filters</button>
                </div>}
                <div className="discovery-filters" id="discovery-filters" hidden={!filtersOpen}>
<label>Job source<select aria-label="Job source" value={sourceFilter} onChange={e=>setSourceFilter(e.target.value)}><option value="">All sources</option><option value="greenhouse">Greenhouse</option><option value="lever">Lever</option><option value="ashby">Ashby</option><option value="jooble">Jooble</option><option value="rss">RSS</option><option value="manual">Manual</option></select></label>
<label>Work arrangement<select aria-label="Work arrangement" value={arrangementFilter} onChange={e=>setArrangementFilter(e.target.value)}><option value="">Any arrangement</option><option value="ON_SITE">On-site</option><option value="HYBRID">Hybrid</option><option value="REMOTE">Remote</option></select></label>
<label>Employment type<select aria-label="Employment type" value={employmentFilter} onChange={e=>setEmploymentFilter(e.target.value)}><option value="">All employment types</option><option value="FULL_TIME">Full time</option><option value="PART_TIME">Part time</option><option value="INTERNSHIP">Internship</option><option value="CONTRACT">Contract</option></select></label>
<label>Experience level · explicit seniority<select aria-label="Experience level" value={experienceFilter} onChange={e=>setExperienceFilter(e.target.value)}><option value="">Any experience</option><option value="ENTRY_LEVEL">Entry level</option><option value="MID_LEVEL">Mid level</option><option value="SENIOR">Senior</option><option value="UNKNOWN">Not supplied</option></select></label>
<label>Application capability<select aria-label="Application capability" value={capabilityFilter} onChange={e=>setCapabilityFilter(e.target.value)}><option value="">All methods</option><option value="EXTERNAL_APPLY">Employer-site application</option><option value="DIRECT_APPLY">Authorized Direct Apply</option><option value="ASSISTED_APPLY">Authorized Assisted Apply</option><option value="UNAVAILABLE">Unavailable</option></select></label>

                  <div className="autocomplete-field filter-autocomplete company-autocomplete">
                    <input
                      role="combobox"
                      aria-label="Filter by company"
                      aria-autocomplete="list"
                      aria-expanded={activeSuggestionField === 'company' && companySuggestions.length > 0}
                      aria-controls="company-suggestions"
                      value={companyQuery}
                      onFocus={() => { setActiveSuggestionField('company'); setActiveSuggestionIndex(-1); }}
                      onBlur={() => { setActiveSuggestionField(null); setActiveSuggestionIndex(-1); }}
                      onChange={(event) => { setCompanyQuery(event.target.value); setCompanySuggestions([]); setActiveSuggestionIndex(-1); }}
                      onKeyDown={(event) => handleSuggestionKeyDown(event, 'company', companySuggestions)}
                      placeholder="Company"
                    />
                    {activeSuggestionField === 'company' && companySuggestions.length > 0 && (
                      <div className="suggestion-list" id="company-suggestions" role="listbox" aria-label="Company suggestions">
                        {companySuggestions.map((suggestion, index) => (
                          <button
                            type="button"
                            role="option"
                            id={`company-suggestion-${index}`}
                            aria-selected={index === activeSuggestionIndex}
                            className="suggestion-option"
                            key={suggestion.value}
                            onMouseDown={(event) => event.preventDefault()}
                            onClick={() => chooseSuggestion('company', suggestion.value)}
                          >
                            <span>{suggestion.value}</span>
                            <small>{suggestion.matches} jobs</small>
                          </button>
                        ))}
                      </div>
                    )}
                  </div>
                  <div className="autocomplete-field filter-autocomplete skill-autocomplete">
                    <input
                      role="combobox"
                      aria-label="Filter by skill"
                      aria-autocomplete="list"
                      aria-expanded={activeSuggestionField === 'skill' && skillSuggestions.length > 0}
                      aria-controls="skill-suggestions"
                      value={skillQuery}
                      onFocus={() => { setActiveSuggestionField('skill'); setActiveSuggestionIndex(-1); }}
                      onBlur={() => { setActiveSuggestionField(null); setActiveSuggestionIndex(-1); }}
                      onChange={(event) => { setSkillQuery(event.target.value); setSkillSuggestions([]); setActiveSuggestionIndex(-1); }}
                      onKeyDown={(event) => handleSuggestionKeyDown(event, 'skill', skillSuggestions)}
                      placeholder="Skill"
                    />
                    {activeSuggestionField === 'skill' && skillSuggestions.length > 0 && (
                      <div className="suggestion-list" id="skill-suggestions" role="listbox" aria-label="Skill suggestions">
                        {skillSuggestions.map((suggestion, index) => (
                          <button
                            type="button"
                            role="option"
                            id={`skill-suggestion-${index}`}
                            aria-selected={index === activeSuggestionIndex}
                            className="suggestion-option"
                            key={suggestion.value}
                            onMouseDown={(event) => event.preventDefault()}
                            onClick={() => chooseSuggestion('skill', suggestion.value)}
                          >
                            <span>{suggestion.value}</span>
                            <small>{suggestion.matches} jobs</small>
                          </button>
                        ))}
                      </div>
                    )}
                  </div>
                  {(companyQuery || locationQuery || skillQuery || sourceFilter || arrangementFilter || employmentFilter || experienceFilter || capabilityFilter || stateFilter !== 'ALL') &&
                    <button className="clear-filters-button" onClick={() => { setCompanyQuery(''); setLocationQuery(''); setSkillQuery(''); setStateFilter('ALL');setSourceFilter('');setArrangementFilter('');setEmploymentFilter('');setExperienceFilter('');setCapabilityFilter(''); }}>Clear filters</button>}
                </div>

                {loadError ? (
                  <div className="empty-state error-state">
                    <div className="empty-illustration">!</div>
                    <h3>We couldn’t load your opportunities</h3>
                    <p>{loadError.includes('Network Error') ? 'Check that the job assistant API is running, then try again.' : loadError}</p>
                    <button className="secondary-button" onClick={() => void loadJobs()}>Try again <span>↻</span></button>
                  </div>
                ) : loading ? (
                  <div className="job-list">
                    {[0, 1, 2].map((item) => <div className="job-skeleton" key={item}><span /><div><i /><i /><i /></div></div>)}
                  </div>
                ) : filteredJobs.length === 0 ? (
                  <div className="empty-state">
                    <div className="empty-illustration">{view === 'Saved jobs' ? '♡' : '⌕'}</div>
                    <h3>{view === 'Saved jobs' ? 'Your shortlist is a blank canvas' : 'No roles found just yet'}</h3>
                    <p>{view === 'Saved jobs' ? 'Save interesting opportunities as you browse, and they’ll be waiting here.' : 'Try another search, or check back soon as new roles are added.'}</p>
                    {view === 'Saved jobs' && <button className="secondary-button" onClick={() => setView('Discover jobs')}>Discover jobs <span>→</span></button>}
                  </div>
                ) : (
                  <div className="job-list">
                    {filteredJobs.slice(0, view === 'Overview' ? 4 : undefined).map((job, index) => (
                      <article className="job-card" key={job.id}>
                        <div className={`company-mark company-${index % 5}`}>{initials(job.company)}</div>
                        <div className="job-main">
                          <div className="job-title-row">
                            <button className="job-title" onClick={() => setSelectedJob(job)}>{job.title || 'Opportunity'}</button>
                            <span className="job-posted">{formatDate(job.postedDate)}</span>
                          </div>
                          <div className="job-company">{job.company || 'Company'} <span>·</span> {job.location || job.remoteStatus || 'Location flexible'}</div>
                          <div className="job-tags">
                            {job.employmentType && <span className="job-tag">{job.employmentType}</span>}
                            {job.remoteStatus && <span className="job-tag tag-green">{job.remoteStatus.replace(/_/g, ' ')}</span>}
                            {job.source && <span className="job-tag tag-muted">via {[...new Set([job.source,...(job.provenance||[]).map(p=>p.source)])].join(' · ')}</span>}
                            {(job.isActive===false||job.applicationCapability==='UNAVAILABLE')&&<span className="job-tag tag-muted">Applications unavailable</span>}
                            {job.salaryDisplay&&<span className="job-tag">{job.salaryDisplay}</span>}
                            <small className="job-checked">Last checked: {(job.lastCheckedAt||job.lastSeenAt)?new Date((job.lastCheckedAt||job.lastSeenAt)!).toLocaleDateString():'Not recorded'}{job.lastSeenAt && Date.now()-new Date(job.lastSeenAt).getTime()>7*86400000?' · Availability needs a fresh check':''}</small>
                            {job.skills?.slice(0, 3).map((skill) => <span className="job-tag" key={skill}>{skill}</span>)}
                          </div>
                          <div className="job-card-meta">
                            {job.matchScore !== undefined && job.matchScore !== null && <span className="match-score">{job.matchScore}/100 evidence fit</span>}
                            {job.explanation && <button className="explanation-toggle" onClick={() => toggleExplanation(job.id)}>{expandedJobIds.includes(job.id) ? 'Hide match details' : 'Why this match?'}</button>}
                          </div>
                          {expandedJobIds.includes(job.id) && (
                            <div className="match-explanation">
                              <p>{job.explanation}</p>
                              {Boolean(job.matchedSkills?.length) && <div><strong>Matching skills</strong><div className="job-tags">{job.matchedSkills?.map((skill) => <span className="job-tag tag-green" key={skill}>{skill}</span>)}</div></div>}
                              {Boolean(job.missingSkills?.length) && <div><strong>Not evidenced in your profile</strong><div className="job-tags">{job.missingSkills?.map((skill) => <span className="job-tag tag-muted" key={skill}>{skill}</span>)}</div></div>}
                              <div className="match-state-actions">
                                <button onClick={() => void updateJobState(job, 'NOT_INTERESTED')}>Not interested</button>
                                <button onClick={() => void updateJobState(job, 'APPLIED')}>Mark as applied</button>
                              </div>
                            </div>
                          )}
                        </div>
                        <div className="job-actions">
                          <button className={`save-button ${savedIds.includes(job.id) ? 'is-saved' : ''}`} aria-label={savedIds.includes(job.id) ? 'Remove saved role' : 'Save role'} onClick={() => toggleSaved(job)}>
                            {savedIds.includes(job.id) ? '♥' : '♡'}
                          </button>
                          {employerUrl(job) && <a className="primary-button job-apply-button" aria-label={job.source==='jooble'?'Open original listing ↗':'Apply on employer site ↗'} href={employerUrl(job)} target="_blank" rel="noopener noreferrer" onClick={()=>employerOpened(job)}>{job.source==='jooble'?'Open listing ↗':'Apply ↗'}</a>}
                          <button className="view-job-button" onClick={() => setSelectedJob(job)}>View role <span>↗</span></button>
                        </div>
                      </article>
                    ))}
                  </div>
                )}
                {view === 'Overview' && totalJobCount > 4 && (
                  <button className="load-more-button" onClick={() => setView('Discover jobs')}>Explore all {totalJobCount} opportunities <span>→</span></button>
                )}
                {view !== 'Overview' && hasMoreJobs && !loadError && (
                  <button className="load-more-button" onClick={() => void loadJobs(true)} disabled={loadingMore}>
                    {loadingMore ? 'Loading more roles…' : `Show more roles (${filteredJobs.length} of ${totalJobCount})`}
                  </button>
                )}
              </>
            )}
          </section>

          <SourceStatus />
          <details className="external-fallbacks"><summary>Other places to search</summary><p>These sites are external fallbacks. Their listings are not ingested into Pathwise.</p><a href="https://www.linkedin.com/jobs/" target="_blank" rel="noopener noreferrer">LinkedIn ↗</a><a href="https://internshala.com/" target="_blank" rel="noopener noreferrer">Internshala ↗</a></details>
          <footer className="page-footer"><span>Employer-sourced listings. You decide the next step.</span><span>Pathwise</span></footer>
          </>}
        </Suspense></div>
      </main>
      </div>}

      <AnimatePresence>{selectedJob && !authOpen && (
        <motion.div initial={{opacity:0}} animate={{opacity:1}} exit={{opacity:0}} transition={{duration:.18}} className="modal-backdrop job-drawer-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelectedJob(null); }}>
          <section className="detail-modal" role="dialog" aria-modal="true" aria-labelledby="detail-title">
            <button className="modal-close" aria-label="Close job details" onClick={() => setSelectedJob(null)}>×</button>
            <div className="detail-company-mark">{initials(selectedJob.company)}</div>
            <div className="section-kicker">AN OPPORTUNITY TO EXPLORE</div>
            <h2 id="detail-title">{selectedJob.title || 'Opportunity'}</h2>
            <p className="detail-subtitle">{selectedJob.company || 'Company'} <span>·</span> {selectedJob.location || selectedJob.remoteStatus || 'Location flexible'}</p>
            <div className="job-tags detail-tags">
              {selectedJob.employmentType && <span className="job-tag">{selectedJob.employmentType}</span>}
              {selectedJob.remoteStatus && <span className="job-tag tag-green">{selectedJob.remoteStatus.replace(/_/g, ' ')}</span>}
              <span className="job-tag tag-muted">{formatDate(selectedJob.postedDate)}</span>
            </div>
            {selectedJob.matchScore !== undefined && selectedJob.matchScore !== null && (
              <section className="detail-match">
                <strong>{selectedJob.matchScore}/100 evidence fit</strong>
                <p>{selectedJob.explanation || 'Your profile has not been matched against this role yet.'}</p>
                {Boolean(selectedJob.matchedSkills?.length) && <div><b>Matched skills:</b> {selectedJob.matchedSkills?.join(', ')}</div>}
                {Boolean(selectedJob.missingSkills?.length) && <div><b>Potential gaps:</b> {selectedJob.missingSkills?.join(', ')}</div>}
              </section>
            )}
            {!!selectedJob.provenance?.length&&<details className="source-provenance"><summary>Source provenance and availability</summary>{selectedJob.provenance.map(origin=><p key={`${origin.source}:${origin.sourceJobId}`}>{origin.source} · {origin.available?'Present in source':'No longer present in source'}{origin.authoritative?' · employer feed':''}<br/><small>Last observed: {origin.lastSeenAt?new Date(origin.lastSeenAt).toLocaleString():'Not recorded'}</small></p>)}</details>}
            <p className="field-help">Last checked by Pathwise: {(selectedJob.lastCheckedAt||selectedJob.lastSeenAt) ? new Date((selectedJob.lastCheckedAt||selectedJob.lastSeenAt)!).toLocaleString() : 'Not yet confirmed'} · An older posting can still be open.</p>
            {selectedJob.descriptionSnippet&&<p className="source-warning">Search snippet from {selectedJob.source}. Open the original listing for complete requirements. Provider updates are not verified publication dates.</p>}
            <div className="detail-description">{selectedJob.description || 'No additional description was provided for this opportunity.'}</div>
            <div className="detail-actions">
              {employerUrl(selectedJob) && <a className="primary-button" href={employerUrl(selectedJob)} target="_blank" rel="noopener noreferrer" onClick={()=>employerOpened(selectedJob)}>{selectedJob.source==='jooble'?'Open original Jooble listing ↗':'Apply on employer site ↗'}</a>}
              <button className="secondary-button" onClick={() => prepareApplication(selectedJob.id)}>Prepare application</button>
              <button className="secondary-button" onClick={()=>{setTargetJob(selectedJob);setSelectedJob(null);setView('Resumes');}}>Tailor resume</button>
              <button className="secondary-button" onClick={() => void updateJobState(selectedJob, 'APPLIED')}>Mark as applied <span>→</span></button>
              <button className={`secondary-button ${savedIds.includes(selectedJob.id) ? 'saved-secondary' : ''}`} onClick={() => toggleSaved(selectedJob)}>{savedIds.includes(selectedJob.id) ? '♥ Saved' : '♡ Save role'}</button>

            </div>
            {!authOpen && returnPrompt}
            <p className="detail-note">Marking this as applied updates your tracker only. It does not submit an application to the employer.</p>
          </section>
        </motion.div>
      )}</AnimatePresence>

      <AnimatePresence>{manualJobOpen && (
        <motion.div initial={{opacity:0}} animate={{opacity:1}} exit={{opacity:0}} transition={{duration:.18}} className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setManualJobOpen(false); }}>
          <section className="manual-job-modal" role="dialog" aria-modal="true" aria-labelledby="manual-job-title">
            <button className="modal-close" aria-label="Close add job form" onClick={() => setManualJobOpen(false)}>×</button>
            <div className="section-kicker">ADD AN OPPORTUNITY</div>
            <h2 id="manual-job-title">Add a job to discover</h2>
            <p>Save a role you found elsewhere and keep it with your research.</p>
            <form className="manual-job-form" onSubmit={(event) => void submitManualJob(event)}>
              <label>Job title<input required value={manualJob.title} onChange={(event) => setManualJob({ ...manualJob, title: event.target.value })} /></label>
              <label>Company<input required value={manualJob.company} onChange={(event) => setManualJob({ ...manualJob, company: event.target.value })} /></label>
              <label>Location<input value={manualJob.location} onChange={(event) => setManualJob({ ...manualJob, location: event.target.value })} /></label>
              <label>Work arrangement
                <select value={manualJob.remoteStatus} onChange={(event) => setManualJob({ ...manualJob, remoteStatus: event.target.value })}>
                  <option value="">Not specified</option><option value="REMOTE">Remote</option><option value="HYBRID">Hybrid</option><option value="ON_SITE">On-site</option>
                </select>
              </label>
              <label>Employment type<input placeholder="Full-time, contract..." value={manualJob.employmentType} onChange={(event) => setManualJob({ ...manualJob, employmentType: event.target.value })} /></label>
              <label>Application URL<input type="url" value={manualJob.applicationUrl} onChange={(event) => setManualJob({ ...manualJob, applicationUrl: event.target.value })} /></label>
              <label className="manual-job-wide">Skills, separated by commas<input value={manualJob.skills} onChange={(event) => setManualJob({ ...manualJob, skills: event.target.value })} /></label>
              <label className="manual-job-wide">Description<textarea rows={4} value={manualJob.description} onChange={(event) => setManualJob({ ...manualJob, description: event.target.value })} /></label>
              {manualJobError && <div className="form-error manual-job-wide">{manualJobError}</div>}
              <div className="manual-job-actions manual-job-wide">
                <button type="button" className="secondary-button" onClick={() => setManualJobOpen(false)}>Cancel</button>
                <button className="primary-button" disabled={manualJobBusy}>{manualJobBusy ? 'Adding job...' : 'Add job'}</button>
              </div>
            </form>
          </section>
        </motion.div>
      )}</AnimatePresence>

      <AnimatePresence>{authOpen && (
        <motion.div initial={{opacity:0}} animate={{opacity:1}} exit={{opacity:0}} transition={{duration:.18}} className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setAuthOpen(false); }}>
          <section className="auth-modal" role="dialog" aria-modal="true" aria-labelledby="auth-title">
            <button className="modal-close" aria-label="Close sign in" onClick={() => setAuthOpen(false)}>×</button>
            <span className="brand-mark auth-mark"><span /></span>
            <div className="section-kicker">{registerMode ? 'START YOUR NEXT CHAPTER' : 'GOOD TO HAVE YOU BACK'}</div>
            <h2 id="auth-title">{registerMode ? 'Create your space' : 'Welcome back'}</h2>
            <p>{selectedJob && pendingState ? `Sign in to update your status for ${selectedJob.title}.` : selectedJob ? `Sign in to add ${selectedJob.title} to your tracker.` : 'Sign in to keep your search and applications together.'}</p>
            <form className="auth-form" onSubmit={(event) => void submitApplication(event)}>
              {registerMode && <><label>Full name<input required maxLength={120} autoComplete="name" value={fullName} onChange={e=>setFullName(e.target.value)} /></label><label>Target role<input required maxLength={255} placeholder="e.g. Backend engineer" value={preferredRole} onChange={e=>setPreferredRole(e.target.value)} /></label><label>Preferred location<input required maxLength={255} autoComplete="address-level2" placeholder="e.g. Bengaluru or Remote" value={homeLocation} onChange={e=>setHomeLocation(e.target.value)} /></label></>}
              <label>Email address<input type="email" autoComplete="email" required value={email} onChange={(event) => setEmail(event.target.value)} placeholder="you@example.com" /></label>
              <label>Password<input type="password" autoComplete={registerMode ? 'new-password' : 'current-password'} required minLength={8} value={password} onChange={(event) => setPassword(event.target.value)} placeholder="At least 8 characters" /></label>
              {registerMode && <label>Confirm password<input required type="password" autoComplete="new-password" value={confirmPassword} onChange={e=>setConfirmPassword(e.target.value)} /></label>}
              {authError && <div className="form-error">{authError}</div>}
              <button className="primary-button auth-submit" disabled={authBusy}>{authBusy ? 'One moment...' : registerMode ? 'Create account' : 'Sign in'} <span>→</span></button>
            </form>
            <div className="auth-switch">{registerMode ? 'Already have an account?' : 'New to Pathwise?'} <button onClick={() => { setRegisterMode((mode) => !mode); setAuthError(''); }}>{registerMode ? 'Sign in' : 'Create an account'}</button></div>
          </section>
        </motion.div>
      )}</AnimatePresence>

      <AnimatePresence>{toast && <motion.div key={toast} role="status" className="toast-message" initial={{opacity:0,y:12,scale:.98}} animate={{opacity:1,y:0,scale:1}} exit={{opacity:0,y:6}}><span>✦</span>{toast}</motion.div>}</AnimatePresence>
    </div>
  );
}
