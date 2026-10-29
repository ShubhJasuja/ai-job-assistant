import {api} from './api';

export interface ApplicationProfileDetails {
  name:string; email:string; phone:string; details:Record<string,string>;
  defaultResumeId:number|null; defaultResumeTitle:string|null; defaultResumeRevision:number|null;
  resumeStatus:'READY'|'CHANGED'|'NOT_SELECTED'; skills:string[]; revision:number|null;
}
export const applicationProfileAPI={get:()=>api.get<ApplicationProfileDetails>('/application-profile').then(response=>response.data)};
