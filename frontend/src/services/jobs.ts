import { api,setAccessToken,withSessionLock } from './api';
import { Job, JobMatch, JobStats } from '../types';

export interface JobSearchFilters {
  keyword?: string;
  company?: string;
  location?: string;
  remote?: boolean;
  employmentType?: string;
  skill?: string;
  state?: string;
  active?: boolean;
  postedWithinDays?: number;
  offset?: number;
  limit?: number;
  source?:string;
  arrangement?:string;
  experience?:string;
  capability?:string;
  pay?:string;
  sort?:'RECENT'|'RELEVANCE';
}

export type JobUserState = 'INTERESTED' | 'NOT_INTERESTED' | 'APPLIED' | 'NONE';

export interface JobRefreshSummary {
  fetched: number;
  added: number;
  updated: number;
  skipped: number;
  sources: { source: string; successful: boolean }[];
}

export interface JobSearchSuggestion {
  value: string;
  category: 'ROLE' | 'TECHNOLOGY' | 'COMPANY' | 'LOCATION';
  matches: number;
}

export type JobSuggestionField = 'keyword' | 'company' | 'skill' | 'location';

export interface JobSearchPage {
  items: Job[];
  totalElements: number;
  hasNext: boolean;
}

export const jobsAPI = {
  list: (filters?: JobSearchFilters) => api.get<Job[]>('/jobs', { params: filters }).then((r) => r.data),
  discover: (filters?: JobSearchFilters) => api.get<Job[]>('/discovery', { params: filters }).then((r) => r.data),
  searchPage: (filters?: JobSearchFilters) => api.get<JobSearchPage>('/jobs/search', { params: filters }).then((r) => r.data),
  discoverPage: (filters?: JobSearchFilters) => api.get<JobSearchPage>('/discovery/page', { params: filters }).then((r) => r.data),
  suggestions: (query: string, field: JobSuggestionField) =>
    api.get<JobSearchSuggestion[]>('/jobs/suggestions', { params: { query, field } }).then((r) => r.data),
  get: (id: number) => api.get<Job>(`/jobs/${id}`).then((r) => r.data),
  stats: () => api.get<JobStats>('/applications/stats').then((r) => r.data),
  create: (job: {
    title: string;
    company: string;
    location?: string;
    remoteStatus?: string;
    employmentType?: string;
    description?: string;
    applicationUrl?: string;
    skills?: string[];
  }) => api.post<Job>('/jobs', job).then((r) => r.data),
  updateState: (id: number, state: JobUserState) =>
    api.put<Job>(`/discovery/${id}/state`, { state }).then((r) => r.data),
  refreshSources: async () => {
    type Refresh={requestId:string;state:string;summary:JobRefreshSummary|null};
    let request=(await api.post<Refresh>('/job-sources/refresh/start')).data;
    for(let attempt=0;attempt<400;attempt++){
      if(request.state==='SUCCEEDED'&&request.summary)return request.summary;
      if(request.state==='FAILED')throw new Error('The catalog refresh stopped. Saved batches remain available; retry the refresh.');
      await new Promise(resolve=>window.setTimeout(resolve,1500));
      const next=(await api.get<Refresh>('/job-sources/refresh/status')).data;
      if(next.requestId!==request.requestId)throw new Error('A newer catalog refresh is running. Reopen source health for its result.');
      request=next;
    }
    throw new Error('Collection continues in the background. You can keep using Pathwise and return to source health later.');
  },
  authenticate: (email: string, password: string, register: boolean, profile?: {name: string; preferredRole: string; location: string}) =>
    withSessionLock(()=>api.post<{ accessToken: string; refreshToken?: string }>(`/auth/${register ? 'register' : 'login'}`, {
      email, password, ...(register ? profile : {timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone}),
    }).then((r) => {setAccessToken(r.data.accessToken,true);return r.data;})),
};

export const matchAPI = {
  recalc: () => api.post<JobMatch[]>('/match/recalc').then((r) => r.data),
  recalcMe: () => api.post<JobMatch[]>('/match/recalc/me').then((r) => r.data),
};
