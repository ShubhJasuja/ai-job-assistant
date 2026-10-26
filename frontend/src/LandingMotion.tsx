import { ReactNode, useRef, useState } from "react";
import {
  AnimatePresence,
  motion,
  MotionValue,
  useMotionValueEvent,
  useReducedMotion,
  useScroll,
  useTransform,
} from "motion/react";
import BrandIcon from "./BrandIcon";
export const cinematicEase = [0.22, 1, 0.36, 1] as const;

export function Reveal({
  children,
  className = "",
  id,
}: {
  children: ReactNode;
  className?: string;
  id?: string;
}) {
  const reduced = useReducedMotion();
  return (
    <motion.section
      id={id}
      className={className}
      initial={false}
      whileInView={reduced ? {} : { opacity: [0.65, 1], y: [24, 0] }}
      viewport={{ once: true, amount: 0.15 }}
      transition={{ duration: 0.65, ease: cinematicEase }}
    >
      {children}
    </motion.section>
  );
}
const journey = [
  [
    "Discover",
    "Find a possibility.",
    "Search by role, location and skills. Start with the employer’s actual requirements.",
    "Discover jobs",
  ],
  [
    "Understand",
    "See the evidence.",
    "Look beyond a number. Read the match explanation and identify what is not evidenced.",
    "Saved searches",
  ],
  [
    "Tailor",
    "Make your experience clear.",
    "Refine supported wording, compare with the original and review the complete version.",
    "Resumes",
  ],
  [
    "Apply",
    "Take the next step yourself.",
    "Open the employer’s site. You review and submit; Pathwise does not claim to apply for you.",
    "Cover letters",
  ],
  [
    "Track",
    "Keep your momentum.",
    "Record your application stage, notes and next action. Know where to return.",
    "Applications",
  ],
];
function StoryStage({
  index,
  progress,
  reduced,
}: {
  index: number;
  progress: MotionValue<number>;
  reduced: boolean;
}) {
  const point = index / 4;
  const opacity = useTransform(
    progress,
    [point - 0.22, point, point + 0.26],
    [index === 0 ? 1 : 0.85, 1, index === 4 ? 1 : 0.85],
  );
  const x = useTransform(
    progress,
    [point - 0.2, point],
    [index === 0 ? 0 : 12, 0],
  );
  const scale = useTransform(progress, [point - 0.2, point], [0.98, 1]);
  return (
    <motion.article
      className="story-stage"
      style={reduced ? {} : { opacity, x, scale }}
    >
      <span className="story-number">0{index + 1}</span>
      <div>
        <span className="story-label">{journey[index][0]}</span>
        <h3>{journey[index][1]}</h3>
        <p>{journey[index][2]}</p>
      </div>
      <BrandIcon name={journey[index][3]} />
    </motion.article>
  );
}
export function CareerStory() {
  const target = useRef<HTMLElement>(null);
  const reduced = useReducedMotion();
  const { scrollYProgress } = useScroll({
    target,
    offset: ["start 65%", "end 80%"],
  });
  const [active, setActive] = useState(0);
  useMotionValueEvent(scrollYProgress, "change", (value) => {
    const next = Math.min(4, Math.floor(value * 5));
    setActive((old) => (old === next ? old : next));
  });
  return (
    <section
      ref={target}
      id="how-it-works"
      className="career-story"
      data-active-stage={active}
    >
      <div className="story-sticky">
        <div className="story-heading">
          <p className="landing-eyebrow">FIVE STEPS. YOUR DIRECTION.</p>
          <h2>
            From possibility
            <br />
            to progress.
          </h2>
          <p>
            One connected journey.
            <br />
            Every decision stays yours.
          </p>
          <div className="story-current" aria-hidden="true">
            <span>0{active + 1}</span>
            <AnimatePresence mode="wait">
              <motion.strong
                key={active}
                initial={reduced ? false : { opacity: 0, y: 8 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: reduced ? 0 : -8 }}
                transition={{ duration: 0.18 }}
              >
                {journey[active][0]}
              </motion.strong>
            </AnimatePresence>
          </div>
          <span className="scroll-cue">SCROLL TO FOLLOW THE PATH ↓</span>
        </div>
        <div className="story-steps">
          <svg
            className="story-svg"
            viewBox="0 0 60 600"
            preserveAspectRatio="none"
            aria-hidden="true"
          >
            <path
              className="story-track"
              d="M30 30 C30 80 50 90 30 150 S10 210 30 270 S50 330 30 390 S10 450 30 570"
            />
            <motion.path
              data-testid="career-path"
              d="M30 30 C30 80 50 90 30 150 S10 210 30 270 S50 330 30 390 S10 450 30 570"
              style={{ pathLength: reduced ? 1 : scrollYProgress }}
            />
          </svg>
          {journey.map((_, index) => (
            <StoryStage
              key={index}
              index={index}
              progress={scrollYProgress}
              reduced={Boolean(reduced)}
            />
          ))}
        </div>
      </div>
    </section>
  );
}

export function DiscoveryDemo() {
  const [selected, setSelected] = useState<number | null>(null);
  const reduced = useReducedMotion();
  return (
    <motion.div
      className="marketing-panel discovery-demo"
      initial={false}
      whileInView="show"
      viewport={{ once: true, amount: 0.4 }}
    >
      <span className="example-label">
        Interactive illustration · fictional roles
      </span>
      <motion.div
        className="demo-search"
        variants={{
          show: { opacity: [0.4, 1], y: reduced ? [0, 0] : [14, 0] },
        }}
        transition={{ duration: 0.5 }}
      >
        <BrandIcon name="Discover jobs" /> Product engineering{" "}
        <span>India</span>
      </motion.div>
      {["Product engineer", "Platform engineer"].map((title, i) => (
        <motion.button
          layout
          className={`demo-job ${selected === i ? "selected" : ""}`}
          key={title}
          variants={{
            show: { opacity: [0.25, 1], y: reduced ? [0, 0] : [18, 0] },
          }}
          transition={{
            delay: 0.12 + i * 0.12,
            duration: 0.5,
            ease: cinematicEase,
          }}
          onClick={() => setSelected(selected === i ? null : i)}
          aria-expanded={selected === i}
        >
          <span className="demo-company">{i ? "N" : "S"}</span>
          <span>
            <strong>{title}</strong>
            <small>
              {i ? "Northstar Labs" : "Studio Example"} · Illustrative company
            </small>
          </span>
          <span>↗</span>
        </motion.button>
      ))}
      <AnimatePresence initial={false}>
        {selected !== null && (
          <motion.div
            key={selected}
            className="demo-job-detail"
            initial={{ opacity: 0, height: reduced ? "auto" : 0 }}
            animate={{ opacity: 1, height: "auto" }}
            exit={{ opacity: 0, height: reduced ? "auto" : 0 }}
            transition={{ duration: 0.3, ease: cinematicEase }}
          >
            <div>
              <span className="example-label">Example explanation</span>
              <h3>Why this role may fit</h3>
              <p className="evidence-good">
                ✓ Relevant engineering project experience
              </p>
              <p>Needs review: production deployment evidence</p>
              <small>
                Illustrative only. Real matches depend on your profile.
              </small>
            </div>
          </motion.div>
        )}
      </AnimatePresence>
      <p className="demo-instruction">
        Select a role to explore the explanation. No live search runs.
      </p>
    </motion.div>
  );
}
export function TailoringDemo() {
  const [proposed, setProposed] = useState(false);
  const reduced = useReducedMotion();
  return (
    <div className="marketing-panel tailoring-demo">
      <span className="example-label">
        Interactive illustration · sample text
      </span>
      <div className="demo-documents">
        <article>
          <span>ORIGINAL</span>
          <div className="demo-paper-lines" aria-hidden="true" />
          <p>Responsible for maintaining project documentation.</p>
          <div className="demo-paper-lines" aria-hidden="true" />
        </article>
        <span className="demo-document-arrow" aria-hidden="true">
          →
        </span>
        <article>
          <span>PROPOSED · REVIEW REQUIRED</span>
          <div className="demo-paper-lines" aria-hidden="true" />
          <AnimatePresence mode="wait" initial={false}>
            <motion.p
              key={String(proposed)}
              className={proposed ? "edited-sample" : ""}
              initial={{ opacity: 0, y: reduced ? 0 : 8 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: reduced ? 0 : -6 }}
              transition={{ duration: 0.22 }}
            >
              {proposed
                ? "Maintained project documentation."
                : "Responsible for maintaining project documentation."}
            </motion.p>
          </AnimatePresence>
          <div className="demo-paper-lines" aria-hidden="true" />
        </article>
      </div>
      <button
        className="demo-action"
        onClick={() => setProposed(!proposed)}
        aria-pressed={proposed}
      >
        {proposed ? "Reset comparison" : "Reveal wording change"}{" "}
        <span>↗</span>
      </button>
      <small>
        Clearer wording. No additional claim. This demonstration does not edit a
        resume.
      </small>
    </div>
  );
}
export function TrackingDemo() {
  const [stage, setStage] = useState(0);
  const reduced = useReducedMotion();
  return (
    <div className="marketing-panel tracking-demo">
      <span className="example-label">
        Interactive illustration · no application is submitted
      </span>
      <div className="demo-board">
        {["Preparing", "Applied", "Interviewing"].map((name, i) => (
          <div className="demo-column" key={name}>
            <button aria-pressed={stage === i} onClick={() => setStage(i)}>
              {name}
            </button>
            {stage === i && (
              <motion.article
                layoutId="illustrative-application"
                transition={{
                  duration: reduced ? 0 : 0.55,
                  ease: cinematicEase,
                }}
              >
                <span className="demo-company">S</span>
                <strong>Product engineer</strong>
                <small>Studio Example</small>
                <span className="demo-status">{name}</span>
              </motion.article>
            )}
          </div>
        ))}
      </div>
      <button className="demo-action" onClick={() => setStage((stage + 1) % 3)}>
        Move example card <span>→</span>
      </button>
      <small>
        Choose a stage to see the transition. Your actual tracker changes only
        after a valid saved update.
      </small>
    </div>
  );
}
