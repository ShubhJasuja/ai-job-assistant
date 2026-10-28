export interface Job {
  id: number;
  title: string;
  company: string;
  location: string;
  remoteStatus?: string | null;
  employmentType?: string | null;
  countryCode?:string|null;
  descriptionSnippet?:boolean;
  description: string;
  source?: string | null;
  postedDate?: string | null;
  publishedAt?:string|null;
  sourceCreatedAt?:string|null;
  publicationBasis?:string|null;
  sourceUpdatedAt?: string | null;
  lastSeenAt?: string | null;
  ingestedAt?: string | null;
  isActive?: boolean;
  lastCheckedAt?:string|null;
  compensationCheckedAt?:string|null;
  salaryDisplay?:string|null;
  experienceLevel?:string|null;
  applicationCapability?:string;
  provenance?:{source:string;sourceJobId:string;applicationUrl?:string;available:boolean;authoritative:boolean;firstSeenAt:string;lastSeenAt?:string}[];
  applicationUrl?: string | null;
  skills?: string[];
  matchScore?: number | null;
  explanation?: string | null;
  matchedSkills?: string[];
  missingSkills?: string[];
  userState?: string;
}

export interface JobMatch {
  id: number;
  job: Job;
  score: number;
  explanation: string;
}

export interface Application {
  submissionMethod?:string;
  submissionReceipt?:string;
  submissionConfirmed?:boolean;
  id: number;
  jobId: number;
  status: string;
  notes?: string;
  followUpDate?: string;
  recruiter?: string;
  tags?: string;
  createdAt: string;
  updatedAt?: string;
  jobTitle: string;
  company: string;
  location?: string;
  applicationUrl?: string;
}

export interface Resume {
  id: number;
  userId: number;
  name: string;
  content: string;
  versions?: Resume[];
}

export interface UserProfile {
  id: number;
  email: string;
  name?: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken?: string;
}

export interface JobStats {
  total: number;
  newJobs: number;
  shortlisted: number;
  readyToApply: number;
  applied: number;
  offers: number;
}
