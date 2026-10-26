import { motion, useReducedMotion } from "motion/react";
export default function ResumeProgress({
  saved,
  hasJob,
  generated,
  reviewed,
  current, onSelect,
}: {
  saved: boolean;
  hasJob: boolean;
  generated: boolean;
  reviewed: boolean;
  current?: number;
  onSelect?: (step:number) => void;
}) {
  const reduced = useReducedMotion();
  const active = current ?? (!saved ? 0 : !hasJob ? 1 : !generated || !reviewed ? 2 : 3);
  const complete = [saved, hasJob && generated, reviewed, reviewed];
  return (
    <nav
      className="resume-path animated-resume-path"
      aria-label="Resume workflow"
      data-active-stage={active}
    >
      <div className="workflow-track" aria-hidden="true">
        <motion.div
          data-testid="resume-progress-line"
          initial={false}
          animate={{ scaleX: active / 3 }}
          transition={{
            duration: reduced ? 0 : 0.55,
            ease: [0.22, 1, 0.36, 1],
          }}
        />
      </div>
      {["Resume", "Job", "Review", "Export"].map((title, index) => (
        <a
          key={title}
          className={active === index ? "current-step" : ""}
          aria-current={active === index ? "step" : undefined}
          href={`#resume-${["original", "job", "review", "export"][index]}`}
          onClick={(event) => {
            event.preventDefault();
            if (onSelect) { onSelect(index); return; }
            document
              .getElementById(
                `resume-${["original", "job", "review", "export"][index]}`,
              )
              ?.scrollIntoView({
                block: "start",
                behavior: reduced ? "instant" : "smooth",
              });
          }}
        >
          <motion.span
            key={`${index}-${complete[index]}`}
            initial={reduced ? false : { scale: 0.8, opacity: 0.6 }}
            animate={{ scale: 1, opacity: 1 }}
            transition={{ duration: 0.25 }}
          >
            {complete[index] ? "✓" : `0${index + 1}`}
          </motion.span>
          <strong>{title}</strong>
          <small>
            {complete[index]
              ? index === 3
                ? "Ready"
                : "Complete"
              : active === index
                ? "Current step"
                : "To do"}
          </small>
        </a>
      ))}
    </nav>
  );
}
