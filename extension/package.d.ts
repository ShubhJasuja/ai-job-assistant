export interface AutofillPackage {
  schemaVersion: number;
  draftId?: number;
  revision?: number;
  exportId?: string;
  profileRevision?: number;
  resumeId?: number | null;
  resumeRevision?: number | null;
  payloadHash: string;
  destination: string;
  employer: string;
  jobTitle: string;
  expiresAt: string;
  candidate: {name:string;email:string;phone:string;details:Record<string,string>};
  resume: {name:string;contentType:string;base64:string;sha256:string} | null;
  coverLetter: string|null;
  answers: Record<string,string>;
}
export function validatePackage(value:unknown):Promise<AutofillPackage>;
