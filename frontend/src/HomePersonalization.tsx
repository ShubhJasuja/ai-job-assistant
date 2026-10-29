import {applicationProfileAPI,ApplicationProfileDetails} from './services/applicationProfile';
import { useEffect, useState } from 'react';
import { applicationsAPI } from './services/applications';
import { jobsAPI } from './services/jobs';
import { workspaceAPI, WorkspaceItem } from './services/workspace';
import { Application, Job } from './types';

export default function HomePersonalization({token,name,navigate}:{token:string;name:string;navigate:(route:string)=>void}) {
  const [data,setData]=useState<{applications:Application[];saved:Job[];savedCount:number;items:WorkspaceItem[];identity:ApplicationProfileDetails}|null>(null);
  const [error,setError]=useState(''); const [retry,setRetry]=useState(0);
  useEffect(()=>{let current=true;setData(null);setError('');
    Promise.all([applicationsAPI.list(),jobsAPI.discoverPage({state:'SAVED',offset:0,limit:3}),workspaceAPI.items(),applicationProfileAPI.get()])
      .then(([applications,saved,items,identity])=>{if(current)setData({applications,saved:saved.items,savedCount:saved.totalElements,items,identity});})
      .catch(()=>{if(current)setError('Your activity could not be loaded. Please retry.');});
    return()=>{current=false;};
  },[token,retry]);
  const reminders=data?[...data.applications.filter(a=>a.followUpDate).map(a=>({title:`Follow up: ${a.jobTitle}`,date:a.followUpDate!,route:'Applications'})),...data.items.filter(i=>i.kind==='REMINDER'&&i.dueDate).map(i=>({title:i.title,date:i.dueDate!,route:'Applications'}))].sort((a,b)=>a.date.localeCompare(b.date)).slice(0,3):[];
  const drafts=data?.items.filter(i=>i.kind==='RESUME_VERSION'&&!i.reviewed)||[];
  return <section className="home-personal" aria-label="Your career activity">
    <div className="home-personal-heading"><div><span className="landing-eyebrow">YOUR NEXT CHAPTER</span><h2>Welcome back{name?`, ${name.split(' ')[0]}`:''}.</h2><p>Your opportunities, preparation and next actions—in one place.</p></div><button className="primary-button" onClick={()=>navigate(drafts.length?'Resumes':'Discover jobs')}>{drafts.length?'Review your latest resume':'Find your next opportunity'} ↗</button></div>
    {error?<div role="alert">{error} <button onClick={()=>setRetry(v=>v+1)}>Retry</button></div>:!data?<div className="home-stats" aria-busy="true" aria-label="Loading your activity">{[0,1,2,3].map(n=><div key={n} className="skeleton-card"/>)}</div>:<>
      <article className="home-onboarding"><div><h3>{data.identity.revision===null?'Start with a resume you trust.':data.identity.resumeStatus==='CHANGED'?'Your resume changed. Review your matching evidence.':'Your application essentials'}</h3><p>{data.identity.revision===null?'Import a resume, confirm your details and choose the skills to use for your matches.':data.identity.resumeStatus==='READY'?`Default resume: ${data.identity.defaultResumeTitle}. ${data.identity.skills.length} confirmed skills available for matching.`:'Your contact details are saved. Add a default resume when you are ready.'}</p></div><button className="secondary-button" onClick={()=>navigate('Profile')}>{data.identity.revision===null?'Set up application details':'Review application details'} →</button></article>
      <div className="home-stats">{[['Saved roles',data.savedCount,'Saved jobs'],['Active applications',data.applications.filter(a=>!['REJECTED','WITHDRAWN','OFFER'].includes(a.status)).length,'Applications'],['Interviews',data.applications.filter(a=>a.status==='INTERVIEW').length,'Applications'],['Tailored resumes',data.items.filter(i=>i.kind==='RESUME_VERSION').length,'Resumes']].map(([label,value,route])=><button key={label} onClick={()=>navigate(String(route))}><strong>{value}</strong><span>{label}</span></button>)}</div>
      <div className="home-activity-grid"><article><h3>From your shortlist</h3>{data.saved.length?data.saved.map(job=><button className="home-activity-row" key={job.id} onClick={()=>navigate('Saved jobs')}><strong>{job.title}</strong><span>{job.company} · {job.location}</span></button>):<p>Save a role while exploring to return to it here.</p>}</article><article><h3>Your next actions</h3>{drafts.length>0&&<button className="home-activity-row" onClick={()=>navigate('Resumes')}><strong>{drafts.length} resume {drafts.length===1?'draft needs':'drafts need'} review</strong><span>Check every change before approving.</span></button>}{reminders.map((r,i)=><button className="home-activity-row" key={i} onClick={()=>navigate(r.route)}><strong>{r.title}</strong><span>{r.date}</span></button>)}{!drafts.length&&!reminders.length&&<p>No follow-ups scheduled. Add a next action in your application tracker.</p>}</article></div>
    </>}
  </section>;
}
