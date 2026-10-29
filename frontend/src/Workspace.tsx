import {signOut} from './services/api';
import {AccountSecurity} from './AccountAccess';
import AccountDataControls from './AccountDataControls';
import ApplicationTracker from './ApplicationTracker';
import ApplicationProfile from './ApplicationProfile';
import {
  useCallback,
  useEffect,
  useState,
} from "react";
import InterviewPractice from "./InterviewPractice";
import { applicationsAPI } from "./services/applications";
import { jobsAPI } from "./services/jobs";
import { Application, Job } from "./types";
import {
  Profile,
  ResumeDocument,
  WorkspaceItem,
  workspaceAPI,
} from "./services/workspace";

export type WorkspaceView =
  | "Overview"
  | "Resumes"
  | "Applications"
  | "Profile"
  | "Saved searches"
  | "Cover letters"
  | "Interview prep"
  | "Settings";
type Props = {
  prepare: (jobId:number)=>void;
  view: WorkspaceView;
  token: string | null;
  signIn: () => void;
  navigate: (view: string) => void;
  targetJob: Job | null;
  discover: (filters: {
    keyword?: string;
    location?: string;
    company?: string;
    skill?: string;
    remote?: boolean;
    postedWithinDays?: string;
  }) => void;
};
const emptyProfile: Profile = {
  name: "",
  email: "",
  headline: "",
  summary: "",
  preferredRoles: "",
  preferredLocations: "",
  remotePreference: null,
  experienceYears: null,
  skills: [],
};
const label = (value: string) =>
  value
    .toLowerCase()
    .replace(/_/g, " ")
    .replace(/^./, (c) => c.toUpperCase());
function errorMessage(error: unknown) {
  return (
    (error as { response?: { data?: { message?: string } } })?.response?.data
      ?.message ||
    (error instanceof Error
      ? error.message
      : "Could not complete this action. Please retry.")
  );
}
function download(title: string, content: string) {
  const url = URL.createObjectURL(
    new Blob([content], { type: "text/plain;charset=utf-8" }),
  );
  const a = document.createElement("a");
  a.href = url;
  a.download = `${title.replace(/[^a-z0-9 -]/gi, "").slice(0, 80) || "resume"}.txt`;
  a.click();
  URL.revokeObjectURL(url);
}

export default function Workspace({
  view,
  token,
  signIn,
  navigate,
  targetJob,
  discover,
  prepare,
}: Props) {
  const [profile, setProfile] = useState<Profile>(emptyProfile);
  const [resumes, setResumes] = useState<ResumeDocument[]>([]);
  const [items, setItems] = useState<WorkspaceItem[]>([]);
  const [applications, setApplications] = useState<Application[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [dirty, setDirty] = useState(false);
  const [identityDirty,setIdentityDirty]=useState(false);
  const [title, setTitle] = useState("");
  const [content, setContent] = useState("");
  const [job, setJob] = useState<Job | null>(targetJob);
  const [jobQuery, setJobQuery] = useState("");
  const [jobOptions, setJobOptions] = useState<Job[]>([]);
  const [editingItem, setEditingItem] = useState<WorkspaceItem | null>(null);
  const [dueDate, setDueDate] = useState("");
  const [searchName, setSearchName] = useState("");
  const [searchKeyword, setSearchKeyword] = useState("");
  const [searchLocation, setSearchLocation] = useState("");
  const [skillsText, setSkillsText] = useState("");
  const [preview, setPreview] = useState(false);
  const reload = useCallback(
    async (silent = false) => {
      if (!token) {
        setLoading(false);
        return;
      }
      if (!silent) setLoading(true);
      setError("");
      try {
        const [p, r, i, a] = await Promise.all([
          workspaceAPI.profile(),
          workspaceAPI.resumes(),
          workspaceAPI.items(),
          applicationsAPI.list(),
        ]);
        setProfile(p);
        setSkillsText(p.skills.join(", "));
        setResumes(r);
        setItems(i);
        setApplications(a);
      } catch (e) {
        setError(errorMessage(e));
      } finally {
        setLoading(false);
      }
    },
    [token],
  );
  useEffect(() => {
    void reload();
  }, [reload]);
  useEffect(() => {
    setJob(targetJob);
  }, [targetJob]);
  useEffect(() => {
    const listener = (e: BeforeUnloadEvent) => {
      if (dirty||identityDirty) e.preventDefault();
    };
    window.addEventListener("beforeunload", listener);
    return () => window.removeEventListener("beforeunload", listener);
  }, [dirty,identityDirty]);
  useEffect(() => {
    if (!jobQuery.trim()) {
      setJobOptions([]);
      return;
    }
    let cancelled = false;
    const timer = setTimeout(() => {
      void jobsAPI
        .searchPage({ keyword: jobQuery, active: true, limit: 6 })
        .then((p) => {
          if (!cancelled) setJobOptions(p.items);
        })
        .catch(() => {
          if (!cancelled) setError("Could not search jobs. Please retry.");
        });
    }, 300);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [jobQuery]);
  useEffect(() => {
    const listener = (e: Event) => {
      if ((dirty||identityDirty) && !window.confirm("Discard unsaved edits?"))
        e.preventDefault();
    };
    window.addEventListener("pathwise:navigate", listener);
    return () => window.removeEventListener("pathwise:navigate", listener);
  }, [dirty,identityDirty]);

  async function act(
    work: () => Promise<unknown>,
    message: string,
    refresh = true,
  ) {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await work();
      if (refresh) setDirty(false);
      setNotice(message);
      if (refresh) await reload(true);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  function newDocument() {
    if (dirty && !window.confirm("Discard unsaved edits?")) return;
    setEditingItem(null);
    setTitle("");
    setContent("");
    setDueDate("");
    setDirty(false);
  }
  function editItem(item: WorkspaceItem) {
    if (dirty && !window.confirm("Discard unsaved edits?")) return;
    setEditingItem(item);
    setTitle(item.title);
    setContent(item.content);
    setDueDate(item.dueDate || "");
    setDirty(false);
    if (item.jobId)
      void jobsAPI
        .get(item.jobId)
        .then(setJob)
        .catch((e) => setError(errorMessage(e)));
    else setJob(null);
  }
  const completion =
    [
      profile.name,
      profile.headline,
      profile.preferredLocations,
      profile.skills.length,
      resumes.length,
    ].filter(Boolean).length * 20;
  const openApplications = applications.filter(
    (a) => !["REJECTED", "WITHDRAWN"].includes(a.status),
  );
  const today = new Date().toLocaleDateString("en-CA");
  const due = applications.filter(
    (a) =>
      a.followUpDate &&
      a.followUpDate <= today &&
      !["REJECTED", "WITHDRAWN"].includes(a.status),
  );
  const pageDescriptions: Record<WorkspaceView, string> = {
    Overview:
      "Your search, connected. Know what to do next and keep every opportunity moving.",
    Resumes:
      "Build your base resume. Review changes against a role. Keep every approved version.",
    Applications:
      "A clear view of your pipeline, conversations, and next steps.",
    Profile:
      "Give your matches better context. You control what goes into your profile.",
    "Saved searches":
      "Keep your searches and follow-up reminders in one place.",
    "Cover letters":
      "Write a focused introduction, then review every claim before using it.",
    "Interview prep":
      "Prepare for the role with a focused question bank and your own evidence.",
    Settings:
      "Manage your workspace and understand which features are available.",
  };
  if (!token)
    return (
      <section className="workspace-page">
        <div className="workspace-hero">
          <span className="section-kicker">YOUR CAREER WORKSPACE</span>
          <h1>
            {view === "Overview" ? "A more intentional job search." : view}
          </h1>
          <p>{pageDescriptions[view]}</p>
          <button className="primary-button" onClick={signIn}>
            Create your workspace / sign in →
          </button>
        </div>
        <div className="feature-grid">
          {[
            ["Discover", "Find recent roles from employer job boards."],
            ["Prepare", "Build and review job-specific resume versions."],
            ["Progress", "Keep applications, notes, and follow-ups together."],
          ].map(([t, c], i) => (
            <article className="workspace-card" key={t}>
              <span className="step-number">0{i + 1}</span>
              <h2>{t}</h2>
              <p>{c}</p>
            </article>
          ))}
        </div>
        <button className="text-link" onClick={() => navigate("Discover jobs")}>
          Explore jobs without an account ↗
        </button>
      </section>
    );
  return (
    <section className="workspace-page">
      <div className="workspace-heading">
        <div>
          <h1>
            {view === "Overview"
              ? `Good ${new Date().getHours() < 12 ? 'morning' : new Date().getHours() < 18 ? 'afternoon' : 'evening'}${profile.name ? `, ${profile.name.split(" ")[0]}` : ""}.`
              : view}
          </h1>
          <p>{pageDescriptions[view]}</p>
        </div>
      </div>
      {error && (
        <div role="alert" className="workspace-alert error">
          {error} <button onClick={() => void reload()}>Retry loading</button>
        </div>
      )}
      {notice && (
        <div role="status" className="workspace-alert">
          {notice}
        </div>
      )}
      {loading ? (
        <div className="workspace-loading" role="status">
          Loading your workspace…
        </div>
      ) : (
        <>
          {view === "Overview" && (
            <>
              <div className="workspace-hero">
                <div>
                  <span className="section-kicker">NEXT STEP</span>
                  <h2>
                    {completion < 100
                      ? "Make your profile work for you."
                      : "Your next chapter starts with the right role."}
                  </h2>
                  <p>
                    {completion < 100
                      ? "Add your experience, skills, and base resume to prepare stronger applications."
                      : "Browse the latest opportunities, prepare your materials, and apply on your terms."}
                  </p>
                  <button
                    className="primary-button"
                    onClick={() =>
                      navigate(completion < 100 ? "Profile" : "Discover jobs")
                    }
                  >
                    {completion < 100
                      ? "Complete profile"
                      : "Find opportunities"}{" "}
                    →
                  </button>
                </div>
                <div className="completion-ring">
                  <strong>{completion}%</strong>
                  <span>workspace setup</span>
                </div>
              </div>
              <div className="workspace-metrics">
                {[
                  [openApplications.length, "Active applications"],
                  [
                    applications.filter((a) => a.status === "INTERVIEW").length,
                    "Interviews",
                  ],
                  [items.filter(i=>i.kind==='RESUME_VERSION').length, "Tailored resumes"],
                  [due.length, "Follow-ups due"],
                ].map(([n, t]) => (
                  <article key={t}>
                    <span>{t}</span>
                    <strong>{n}</strong>
                  </article>
                ))}
              </div>
              <div className="workspace-columns">
                <article className="workspace-card">
                  <div className="card-heading">
                    <h2>Application pipeline</h2>
                    <button
                      className="text-link"
                      onClick={() => navigate("Applications")}
                    >
                      View all →
                    </button>
                  </div>
                  {[
                    "DISCOVERED",
                    "SHORTLISTED",
                    "REVIEWING",
                    "APPLIED",
                    "INTERVIEW",
                    "OFFER",
                  ].map((status) => (
                    <div className="pipeline-row" key={status}>
                      <span>{label(status)}</span>
                      <div>
                        <i
                          style={{
                            width: `${applications.length ? (applications.filter((a) => a.status === status).length / applications.length) * 100 : 0}%`,
                          }}
                        />
                      </div>
                      <b>
                        {applications.filter((a) => a.status === status).length}
                      </b>
                    </div>
                  ))}
                </article>
                <article className="workspace-card">
                  <h2>Your next actions</h2>
                  {due.length ? (
                    due.map((a) => (
                      <button
                        className="action-row"
                        key={a.id}
                        onClick={() => navigate("Applications")}
                      >
                        <span>
                          Follow up · {a.company}
                          <small>{a.jobTitle}</small>
                        </span>
                        <span>{a.followUpDate}</span>
                      </button>
                    ))
                  ) : (
                    <p>
                      No overdue follow-ups. Add a next-action date in your
                      application tracker.
                    </p>
                  )}
                  <button
                    className="action-row"
                    onClick={() => navigate("Resumes")}
                  >
                    <span>
                      Prepare your application materials
                      <small>
                        {resumes.length} base resumes ·{" "}
                        {
                          items.filter((i) => i.kind === "RESUME_VERSION")
                            .length
                        }{" "}
                        tailored versions
                      </small>
                    </span>
                    ↗
                  </button>
                  <button
                    className="action-row"
                    onClick={() => navigate("Saved searches")}
                  >
                    <span>
                      Check saved searches
                      <small>Fresh matches and personal reminders</small>
                    </span>
                    ↗
                  </button>
                </article>
              </div>
            </>
          )}
          {view === "Profile" && (
            <><ApplicationProfile onDirty={setIdentityDirty}/>
            <form
              className="workspace-card workspace-form"
              onSubmit={(e) => {
                e.preventDefault();
                void act(
                  () =>
                    workspaceAPI.saveProfile({
                      ...profile,
                      skills: skillsText
                        .split(",")
                        .map((s) => s.trim())
                        .filter(Boolean),
                    }),
                  "Profile saved. Your next discovery results use these preferences.",
                );
              }}
            >
              <h2>Professional profile</h2>
              <div className="form-grid">
                <label>
                  Full name
                  <input
                    required
                    maxLength={120}
                    value={profile.name || ""}
                    onChange={(e) => {
                      setProfile({ ...profile, name: e.target.value });
                      setDirty(true);
                    }}
                  />
                </label>
                <label>
                  Email address
                  <input readOnly value={profile.email} />
                </label>
                <label>
                  Professional headline
                  <input
                    required
                    maxLength={255}
                    placeholder="Software engineer · Java & distributed systems"
                    value={profile.headline || ""}
                    onChange={(e) => {
                      setProfile({ ...profile, headline: e.target.value });
                      setDirty(true);
                    }}
                  />
                </label>
                <label>
                  Years of experience
                  <input
                    type="number"
                    min={0}
                    max={60}
                    value={profile.experienceYears ?? ""}
                    onChange={(e) => {
                      setProfile({
                        ...profile,
                        experienceYears: e.target.value === "" ? null : Number(e.target.value),
                      });
                      setDirty(true);
                    }}
                  />
                </label>
                <label>
                  Target roles
                  <input
                    maxLength={255}
                    value={profile.preferredRoles || ""}
                    onChange={(e) => {
                      setProfile({
                        ...profile,
                        preferredRoles: e.target.value,
                      });
                      setDirty(true);
                    }}
                  />
                </label>
                <label>
                  Preferred locations
                  <input
                    maxLength={255}
                    value={profile.preferredLocations || ""}
                    onChange={(e) => {
                      setProfile({
                        ...profile,
                        preferredLocations: e.target.value,
                      });
                      setDirty(true);
                    }}
                  />
                </label>
                <label>
                  Work preference
                  <select
                    value={
                      profile.remotePreference === null
                        ? "any"
                        : String(profile.remotePreference)
                    }
                    onChange={(e) => {
                      setProfile({
                        ...profile,
                        remotePreference:
                          e.target.value === "any"
                            ? null
                            : e.target.value === "true",
                      });
                      setDirty(true);
                    }}
                  >
                    <option value="any">Open to any arrangement</option>
                    <option value="true">Remote or hybrid</option>
                    <option value="false">On site</option>
                  </select>
                </label>
                <label>
                  Skills, separated by commas
                  <input
                    value={skillsText}
                    onChange={(e) => {
                      setSkillsText(e.target.value);
                      setDirty(true);
                    }}
                    placeholder="Java, React, PostgreSQL"
                  />
                </label>
              </div>
              <label>
                Professional summary
                <textarea
                  maxLength={5000}
                  rows={5}
                  value={profile.summary || ""}
                  onChange={(e) => {
                    setProfile({ ...profile, summary: e.target.value });
                    setDirty(true);
                  }}
                />
              </label>
              <div className="workspace-toolbar">
                <button className="primary-button" disabled={busy}>
                  Save profile
                </button>
                <button
                  type="button"
                  className="secondary-button"
                  onClick={() => navigate("Resumes")}
                >
                  Manage resumes →
                </button>
              </div>
            </form>
            </>
          )}
          {view === "Applications" && <ApplicationTracker key={token} applications={applications} resumes={resumes} items={items} reload={()=>reload(true)} navigate={navigate} prepare={prepare} onDirty={setDirty}/>}
          {view === "Saved searches" && (
            <>
              <div className="workspace-columns">
                <form
                  className="workspace-card workspace-form"
                  onSubmit={(e) => {
                    e.preventDefault();
                    void act(
                      () =>
                        workspaceAPI.save({
                          kind: "SAVED_SEARCH",
                          title: searchName,
                          content: JSON.stringify({
                            keyword: searchKeyword,
                            location: searchLocation,
                          }),
                        }),
                      "Search saved.",
                    );
                  }}
                >
                  <h2>Save a search</h2>
                  <label>
                    Search name
                    <input
                      required
                      maxLength={255}
                      value={searchName}
                      onChange={(e) => setSearchName(e.target.value)}
                      placeholder="Backend roles in Bengaluru"
                    />
                  </label>
                  <label>
                    Role or keywords
                    <input
                      value={searchKeyword}
                      onChange={(e) => setSearchKeyword(e.target.value)}
                    />
                  </label>
                  <label>
                    Location
                    <input
                      value={searchLocation}
                      onChange={(e) => setSearchLocation(e.target.value)}
                    />
                  </label>
                  <button className="primary-button" disabled={busy}>
                    Save search
                  </button>
                  <p className="field-help">
                    Saved searches run when you open them. Email and push
                    delivery are not configured.
                  </p>
                </form>
                <article className="workspace-card">
                  <h2>Your saved searches</h2>
                  {items
                    .filter((i) => i.kind === "SAVED_SEARCH")
                    .map((i) => (
                      <div className="saved-search-row" key={i.id}>
                        <div>
                          <strong>{i.title}</strong>
                          <small>
                            Saved {new Date(i.updatedAt).toLocaleDateString()}
                          </small>
                        </div>
                        <button
                          className="secondary-button"
                          onClick={() => {
                            try {
                              discover(JSON.parse(i.content));
                            } catch {
                              setError(
                                "This search could not be opened. Save it again.",
                              );
                            }
                          }}
                        >
                          View matches →
                        </button>
                        <button
                          className="icon-button"
                          aria-label={`Delete ${i.title}`}
                          onClick={() => {
                            if (window.confirm("Delete this saved search?"))
                              void act(
                                () => workspaceAPI.remove(i.id),
                                "Search removed.",
                              );
                          }}
                        >
                          ×
                        </button>
                      </div>
                    ))}
                  {!items.some((i) => i.kind === "SAVED_SEARCH") && (
                    <p>
                      Save a search to return to the roles that matter to you.
                    </p>
                  )}
                </article>
              </div>
              <div className="workspace-columns">
                <form
                  className="workspace-card workspace-form"
                  onSubmit={(e) => {
                    e.preventDefault();
                    void act(
                      () =>
                        workspaceAPI.save({
                          kind: "REMINDER",
                          title,
                          content,
                          dueDate,
                        }),
                      "Reminder saved.",
                    );
                  }}
                >
                  <h2>Personal reminders</h2>
                  <label>
                    Reminder title
                    <input
                      required
                      maxLength={255}
                      value={title}
                      onChange={(e) => setTitle(e.target.value)}
                    />
                  </label>
                  <label>
                    Due date
                    <input
                      required
                      type="date"
                      value={dueDate}
                      onChange={(e) => setDueDate(e.target.value)}
                    />
                  </label>
                  <label>
                    Details
                    <textarea
                      value={content}
                      onChange={(e) => setContent(e.target.value)}
                    />
                  </label>
                  <button className="primary-button" disabled={busy}>
                    Add reminder
                  </button>
                </form>
                <article className="workspace-card">
                  <h2>Upcoming reminders</h2>
                  {items
                    .filter((i) => i.kind === "REMINDER")
                    .sort((a, b) =>
                      (a.dueDate || "").localeCompare(b.dueDate || ""),
                    )
                    .map((i) => (
                      <div className="action-row" key={i.id}>
                        <span>
                          {i.title}
                          <small>{i.content}</small>
                        </span>
                        <b>{i.dueDate}</b>
                        <button
                          className="text-link"
                          onClick={() =>
                            void act(
                              () => workspaceAPI.remove(i.id),
                              "Reminder completed.",
                            )
                          }
                        >
                          Done
                        </button>
                      </div>
                    ))}
                </article>
              </div>
            </>
          )}
          {view === "Interview prep" && <InterviewPractice items={items} job={job} saved={()=>reload(true)} dirty={setDirty} jobPicker={<JobPicker job={job} query={jobQuery} options={jobOptions} change={setJobQuery} select={j=>{setJob(j);setJobQuery('');}}/>}/>}
          {view === "Cover letters" && (
            <>
              <div className="workspace-toolbar">
                <button
                  className="primary-button"
                  onClick={() => {
                    newDocument();
                    setPreview(false);
                  }}
                >
                  New cover letter
                </button>
                <span>
                  {items.filter((i) => i.kind === "COVER_LETTER").length} saved
                  letters
                </span>
              </div>
              <div className="letter-layout">
                <aside className="workspace-card document-library">
                  <h2>Letters</h2>
                  {items
                    .filter((i) => i.kind === "COVER_LETTER")
                    .map((i) => (
                      <button
                        className={`document-row ${editingItem?.id === i.id ? "selected" : ""}`}
                        key={i.id}
                        onClick={() => editItem(i)}
                      >
                        <strong>{i.title}</strong>
                        <small>
                          {i.reviewed ? "Reviewed" : "Draft"} ·{" "}
                          {i.jobTitle || "No linked role"}
                        </small>
                      </button>
                    ))}
                  {!items.some((i) => i.kind === "COVER_LETTER") && (
                    <p>
                      Create a letter for a specific role. Your saved drafts
                      appear here.
                    </p>
                  )}
                </aside>
                <form
                  className="workspace-card letter-editor"
                  onSubmit={(e) => {
                    e.preventDefault();
                    void act(
                      async () =>
                        setEditingItem(
                          await workspaceAPI.save(
                            {
                              kind: "COVER_LETTER",
                              title,
                              content,
                              jobId: job?.id,
                            },
                            editingItem?.id,
                          ),
                        ),
                      "Letter saved.",
                    );
                  }}
                >
                  <div className="card-heading">
                    <h2>
                      {editingItem ? "Edit letter" : "Write a cover letter"}
                    </h2>
                    <span className="workspace-badge">
                      {dirty
                        ? "Unsaved"
                        : editingItem?.reviewed
                          ? "Reviewed"
                          : "Draft"}
                    </span>
                  </div>
                  <label>
                    Letter name
                    <input
                      required
                      maxLength={255}
                      placeholder="Company · Role"
                      value={title}
                      onChange={(e) => {
                        setTitle(e.target.value);
                        setDirty(true);
                      }}
                    />
                  </label>
                  <JobPicker
                    job={job}
                    query={jobQuery}
                    options={jobOptions}
                    change={setJobQuery}
                    select={(j) => {
                      setJob(j);
                      setJobQuery("");
                      setDirty(true);
                      if (!title) setTitle(`${j.company} · ${j.title}`);
                    }}
                  />
                  <div className="editor-tabs">
                    <button
                      type="button"
                      className={!preview ? "selected" : ""}
                      onClick={() => setPreview(false)}
                    >
                      Write
                    </button>
                    <button
                      type="button"
                      className={preview ? "selected" : ""}
                      onClick={() => setPreview(true)}
                    >
                      Letter preview
                    </button>
                    <span className="word-count">
                      {content.trim() ? content.trim().split(/\s+/).length : 0}{" "}
                      words
                    </span>
                  </div>
                  {preview ? (
                    <article className="letter-paper">
                      <header>
                        <strong>{profile.name}</strong>
                        <span>{profile.email}</span>
                      </header>
                      {job && (
                        <p>
                          Hiring team · {job.company}
                          <br />
                          {job.title}
                        </p>
                      )}
                      <div>
                        {content ||
                          "Your letter will appear here as you write."}
                      </div>
                    </article>
                  ) : (
                    <label className="letter-body">
                      Letter body
                      <textarea
                        required
                        rows={18}
                        maxLength={100000}
                        placeholder="Dear hiring team,

Introduce yourself and explain why this role interests you. Connect one or two relevant examples to the job requirements.

Close with a brief thank-you."
                        value={content}
                        onChange={(e) => {
                          setContent(e.target.value);
                          setDirty(true);
                        }}
                      />
                    </label>
                  )}
                  <div className="workspace-toolbar">
                    <button className="primary-button" disabled={busy}>
                      Save letter
                    </button>
                    {editingItem && (
                      <button
                        type="button"
                        className="secondary-button"
                        disabled={busy || dirty || editingItem.reviewed}
                        onClick={() =>
                          void act(
                            async () =>
                              setEditingItem(
                                await workspaceAPI.approve(editingItem),
                              ),
                            "Letter marked reviewed.",
                          )
                        }
                      >
                        {editingItem.reviewed ? "Reviewed ✓" : "Mark reviewed"}
                      </button>
                    )}
                    <button
                      type="button"
                      className="secondary-button"
                      disabled={!content}
                      onClick={() =>
                        download(
                          title,
                          `${profile.name}\n${profile.email}\n\n${content}`,
                        )
                      }
                    >
                      Export letter
                    </button>
                  </div>
                </form>
                <aside className="letter-guidance">
                  <h3>Make it relevant</h3>
                  <p>A concise letter should answer three questions.</p>
                  <ol>
                    <li>
                      <strong>Why this role?</strong>
                      <p>Be specific about the work that interests you.</p>
                    </li>
                    <li>
                      <strong>Why you?</strong>
                      <p>Connect a real example to the employer’s needs.</p>
                    </li>
                    <li>
                      <strong>What next?</strong>
                      <p>Close clearly and invite a conversation.</p>
                    </li>
                  </ol>
                  <hr />
                  <h3>Before you use it</h3>
                  <p>
                    Check names, remove placeholders, and verify every claim.
                    Mark the saved letter reviewed when it is ready.
                  </p>
                  {job && (
                    <div className="selected-job">
                      <strong>Role requirements</strong>
                      <div className="skill-chips">
                        {(job.skills || []).slice(0, 8).map((skill) => (
                          <span key={skill}>{skill}</span>
                        ))}
                      </div>
                    </div>
                  )}
                </aside>
              </div>
            </>
          )}
          {view === "Settings" && (
            <div className="workspace-columns settings-columns">
              <article className="workspace-card">
                <h2>Account & privacy</h2>
                <p>
                  {profile.name} · {profile.email}
                </p>
                <p>
                  Your resumes, drafts, notes, and reminders are tied to your
                  signed-in account.
                </p>
                <button
                  className="secondary-button"
                  onClick={() => navigate("Profile")}
                >
                  Edit profile
                </button>
                <hr />
                <AccountSecurity/>
                <AccountDataControls/>
                <hr/>
                <h3>Session</h3>
                <p>
                  Your session renews securely while you work. You can sign out of this browser or all devices.
                </p>
                <div className="account-session-actions"><button
                  className="secondary-button"
                  onClick={() => void signOut()}
                >
                  Sign out
                </button>
                <button className="secondary-button" onClick={()=>{if(window.confirm('Sign out of all devices, including this one?'))void signOut(true);}}>Sign out of all devices</button>
                </div>
              </article>
              <article className="workspace-card">
                <h2>Workspace capabilities</h2>
                <div className="capability-row">
                  <span>AI suggestions</span>
                  <b>Off by default</b>
                </div>
                <p>
                  Manual editing and reviewed versions work without AI. Provider
                  activation requires separate configuration.
                </p>
                <div className="capability-row">
                  <span>Application submission</span>
                  <b>Employer site</b>
                </div>
                <p>
                  Pathwise prepares and tracks applications. Final submission
                  happens on the employer’s site under your control.
                </p>
                <div className="capability-row">
                  <span>Notifications</span>
                  <b>In workspace</b>
                </div>
                <p>
                  Saved searches and reminders are stored here. Email delivery
                  has not been enabled.
                </p>
              </article>
            </div>
          )}
        </>
      )}
    </section>
  );
}

function JobPicker({
  job,
  query,
  options,
  change,
  select,
}: {
  job: Job | null;
  query: string;
  options: Job[];
  change: (v: string) => void;
  select: (j: Job) => void;
}) {
  return (
    <div className="job-picker">
      <label>
        Target job
        <input
          placeholder="Search a role or company"
          value={query}
          onChange={(e) => change(e.target.value)}
        />
      </label>
      {options.length > 0 && (
        <div className="job-picker-results">
          {options.map((j) => (
            <button key={j.id} type="button" onClick={() => select(j)}>
              <strong>{j.title}</strong>
              <small>
                {j.company} · {j.location}
              </small>
            </button>
          ))}
        </div>
      )}
      {job && (
        <div className="selected-job">
          <b>{job.title}</b>
          <span>
            {job.company} · {job.location}
          </span>
        </div>
      )}
    </div>
  );
}
