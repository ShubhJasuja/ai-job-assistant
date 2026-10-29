import {JobSearchFilters} from './jobs';

export type SavedJobFilters=Omit<JobSearchFilters,'offset'|'limit'|'active'|'state'>;
export const savedFilterOptions:Record<string,string[]>={
  arrangement:['REMOTE','HYBRID','ON_SITE'],employmentType:['FULL_TIME','PART_TIME','CONTRACT','INTERNSHIP','TEMPORARY'],
  experience:['ENTRY_LEVEL','MID_LEVEL','SENIOR','UNKNOWN'],capability:['EXTERNAL_APPLY','DIRECT_APPLY','ASSISTED_APPLY','MANUAL_COMPLETION_REQUIRED','UNAVAILABLE'],
  pay:['DISCLOSED','INTERNSHIP_WITH_PAY'],sort:['RECENT','RELEVANCE'],
};
export function parseSavedSearch(content:string):SavedJobFilters{
  const value:unknown=JSON.parse(content);
  if(!value||typeof value!=='object'||Array.isArray(value))throw new Error('Invalid saved search.');
  const raw=value as Record<string,unknown>,result:Record<string,unknown>={};
  for(const key of ['keyword','company','location','skill','source'])if(raw[key]!==undefined&&raw[key]!==''){
    if(typeof raw[key]!=='string'||(raw[key] as string).length>255)throw new Error('Invalid search text.');result[key]=raw[key];
  }
  for(const [key,options]of Object.entries(savedFilterOptions))if(raw[key]!==undefined&&raw[key]!==''){
    if(typeof raw[key]!=='string'||!options.includes(raw[key] as string))throw new Error('Unsupported saved filter.');result[key]=raw[key];
  }
  if(raw.remote!==undefined){if(typeof raw.remote!=='boolean')throw new Error('Invalid remote preference.');result.remote=raw.remote;}
  if(raw.postedWithinDays!==undefined&&raw.postedWithinDays!==''){
    const days=Number(raw.postedWithinDays);if(!Number.isInteger(days)||days<1||days>365)throw new Error('Invalid posting window.');result.postedWithinDays=days;
  }
  return result as SavedJobFilters;
}
