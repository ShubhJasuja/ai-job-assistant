import { api } from "./api";
export type ItemKind =
  | "RESUME_VERSION"
  | "COVER_LETTER"
  | "INTERVIEW"
  | "SAVED_SEARCH"
  | "REMINDER";
export interface ResumeAnalysis {
  matchedTerms?: string[]; missingTerms?: string[];
  originalScore: number | null; tailoredScore: number | null; improvement: number | null; algorithm: string; explanation: string; requiredTerms: string[]; preferredTerms: string[]; unsupportedTerms: string[]; unchangedLines: number; changes: {type: string; line: number; before: string; after: string}[];
}
export interface WorkspaceItem {
  id: number;
  kind: ItemKind;
  title: string;
  content: string;
  jobId?: number;
  jobTitle?: string;
  resumeId?: number;
  dueDate?: string;
  originalContent?: string;
  latexSource?: string;
  analysis?: ResumeAnalysis;
  jobDescription?: string;
  expectedOriginalContent?: string;
  expectedRevision?: number;
  revision?: number;
  reviewed: boolean;
  updatedAt: string;
}
export interface ResumeDocument {
  originalPdfAvailable?: boolean;
  originalPdfPages?: number | null;
  design?: ResumeDesign | null;
  id: number;
  title: string;
  content: string;
  isBase: boolean;
  format?: "TEXT" | "LATEX";
  latexSource?: string;
  revision?: number;
}
export interface ResumeDesign {template:'CLASSIC'|'MODERN'|'COMPACT';fullName:string;headline:string;contact:string;sections:{heading:string;body:string}[]}
export interface Profile {
  name: string;
  email: string;
  headline: string;
  summary: string;
  preferredRoles: string;
  preferredLocations: string;
  remotePreference: boolean | null;
  experienceYears: number | null;
  skills: string[];
}
export interface ApplicationEvent {
  id: number;
  fromStatus?: string;
  toStatus: string;
  notes?: string;
  createdAt: string;
}
export type ItemInput = Omit<
  WorkspaceItem,
  "id" | "reviewed" | "updatedAt" | "jobTitle"
>;
export const workspaceAPI = {
  profile: () => api.get<Profile>("/workspace/profile").then((r) => r.data),
  saveProfile: (profile: Profile) =>
    api.put<Profile>("/workspace/profile", profile).then((r) => r.data),
  items: () => api.get<WorkspaceItem[]>("/workspace/items").then((r) => r.data),
  save: (item: ItemInput, id?: number) =>
    (id
      ? api.put<WorkspaceItem>(`/workspace/items/${id}`, item)
      : api.post<WorkspaceItem>("/workspace/items", item)
    ).then((r) => r.data),
  approve: (item: WorkspaceItem) =>
    api
      .post<WorkspaceItem>(`/workspace/items/${item.id}/approve`, {
        content: item.content,
        revision: item.revision,
      })
      .then((r) => r.data),
  remove: (id: number) => api.delete(`/workspace/items/${id}`),
  trash: () => api.get<WorkspaceItem[]>('/workspace/trash').then(r=>r.data),
  restore: (id:number) => api.post<WorkspaceItem>(`/workspace/items/${id}/restore`).then(r=>r.data),
  removeResume: (id:number) => api.delete(`/resumes/${id}`),
  resumes: () => api.get<ResumeDocument[]>("/resumes").then((r) => r.data),
  importPdf: (file: File, title?: string) => {
    const form = new FormData(); form.append('file', file); if (title) form.append('title', title);
    return api.post<ResumeDocument>('/resumes/import', form, {headers:{'Content-Type':undefined},timeout:45000}).then(r=>r.data);
  },
  saveResume: (
    resume: { title: string; content: string; revision?: number; format?: "TEXT" | "LATEX"; latexSource?: string;design?:ResumeDesign },
    id?: number,
  ) =>
    (id
      ? api.put<ResumeDocument>(`/resumes/${id}`, resume)
      : api.post<ResumeDocument>("/resumes", resume)
    ).then((r) => r.data),
  tailor: (resume: number, job: number) =>
    api
      .post<{
        tailoredResume: string;
        diffExplanation: string;
      }>(`/ai/tailor-local/${resume}/${job}`)
      .then((r) => r.data),
};
export function safeExternalUrl(value?: string | null) {
  try {
    const url = new URL(value || "");
    return ["https:", "http:"].includes(url.protocol) ? url.href : undefined;
  } catch {
    return undefined;
  }
}
