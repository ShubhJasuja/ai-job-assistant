import {useEffect,useState} from 'react';
import type {Job} from './types';

const DAY=86_400_000;
function dateOnly(value?:string|null){if(!value||!/^\d{4}-\d{2}-\d{2}$/.test(value))return;const date=new Date(value+'T12:00:00');if(Number.isNaN(date.getTime())||date.getFullYear()!==Number(value.slice(0,4))||date.getMonth()+1!==Number(value.slice(5,7))||date.getDate()!==Number(value.slice(8,10)))return;return date;}
function precise(value?:string|null){if(!value||!/(?:Z|[+-]\d{2}:\d{2})$/i.test(value)||!dateOnly(value.slice(0,10)))return;const date=new Date(value);return Number.isNaN(date.getTime())?undefined:date;}
function relative(date:Date,now:number){const age=now-date.getTime();if(age<0)return;const minutes=Math.floor(age/60000);return age<60000?'just now':minutes<60?`${minutes}m ago`:age<DAY?`${Math.floor(age/3600000)}h ago`:age<14*DAY?`${Math.floor(age/DAY)}d ago`:date.toLocaleDateString(undefined,{day:'numeric',month:'short',year:'numeric'});}
export function freshness(job:Job,now=Date.now()){
  const published=precise(job.publishedAt);
  if(published){const text=relative(published,now);if(text)return {text:`Posted ${text}`,title:`Published: ${published.toLocaleString()}`,dateTime:published.toISOString()};return {text:'Publication time unverified',title:'The provider supplied a future publication timestamp.'};}
  const basis=job.publicationBasis||(job.source==='lever'?'CREATED':'DATE');
  const day=dateOnly(job.postedDate);
  if(day&&['DATE','PUBLISHED'].includes(basis)){
    const today=new Date(now);if(day.toLocaleDateString()===today.toLocaleDateString()||day.getTime()<now)return {text:`Posted on ${day.toLocaleDateString(undefined,{day:'numeric',month:'short',year:'numeric'})}`,title:'Source supplies a publication date only; time is not available.',dateTime:job.postedDate!};
    return {text:'Publication date unverified',title:'The source publication date is in the future.'};
  }
  const created=precise(job.sourceCreatedAt);
  if(created&&relative(created,now))return {text:`Created ${relative(created,now)}`,title:`Source creation: ${created.toLocaleString()}. Publication time is not supplied.`,dateTime:created.toISOString()};
  if(basis==='CREATED'&&day)return {text:`Created on ${day.toLocaleDateString(undefined,{day:'numeric',month:'short',year:'numeric'})}`,title:'Legacy source creation date; publication time is not supplied.',dateTime:job.postedDate!};
  // Existing update fields lack an offset in their API contract. Do not invent minute precision.
  const updated=dateOnly(job.sourceUpdatedAt?.slice(0,10));
  if(updated)return {text:`Updated on ${updated.toLocaleDateString(undefined,{day:'numeric',month:'short',year:'numeric'})}`,title:'Employer update date; original publication time is not supplied.'};
  return {text:'Posting date not supplied',title:'Refresh and discovery times are not publication times.'};
}
export function JobFreshness({job}:{job:Job}){const [now,setNow]=useState(Date.now);useEffect(()=>{const timer=window.setInterval(()=>setNow(Date.now()),60000);return()=>window.clearInterval(timer);},[]);const value=freshness(job,now);return <time className="job-freshness" title={value.title} dateTime={value.dateTime}>{value.text}</time>;}
export function internship(job:Job){return /intern(?:ship)?/i.test(job.employmentType||'')||/\bintern(?:ship)?\b/i.test(job.title);}
export function payLabel(job:Job){return internship(job)?'Stipend / pay':'Pay';}
export function JobPay({job}:{job:Job}){
  const [primary,...notes]=(job.salaryDisplay||'').split('Employer note:');const conditions=notes.join('Employer note:').trim();
  return <div className={`job-pay ${job.salaryDisplay?'disclosed':'undisclosed'}`}>{job.salaryDisplay?<><small>{payLabel(job)}</small><strong>{primary.trim()}</strong>{conditions&&<details className="job-pay-conditions"><summary>{/\bOTE\b|on.target earnings|sales commissions|sales bonuses/i.test(conditions)?'OTE / commission conditions':'Employer pay conditions'}</summary><p>{conditions}</p></details>}</>:job.source==='greenhouse'&&!job.compensationCheckedAt?(internship(job)?'Stipend not retrieved':'Pay not retrieved'):internship(job)?'Stipend not disclosed':'Pay not disclosed'}</div>;
}
