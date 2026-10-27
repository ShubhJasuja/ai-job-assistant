import { api } from './api';
import { Application } from '../types';

export const applicationsAPI = {
  recordStatus: (id:number,status:string) => api.patch<Application>(`/applications/${id}/tracking-status`,{status,confirmed:true}).then(r=>r.data),
  reportApplied: (jobId: number) => api.post<Application>('/applications/report-applied', {jobId, confirmed: true}).then(r => r.data),
  list: () => api.get<Application[]>('/applications').then((r) => r.data),
  create: (jobId: number) => api.post<Application>('/applications', null, { params: { jobId } }).then((r) => r.data),
  get: (id: number) => api.get<Application>(`/applications/${id}`).then((r) => r.data),
  updateStatus: (id: number, newStatus: string) => api.put<Application>(`/applications/${id}/status`, { newStatus }).then((r) => r.data),
  events: (id: number) => api.get(`/applications/${id}/events`).then((r) => r.data),
};
