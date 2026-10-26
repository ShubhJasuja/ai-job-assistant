import { motion, useReducedMotion } from "motion/react";
import { useEffect, useRef, useState } from "react";

const steps = [
  {
    target: "resume-original",
    title: "Start with your original",
    text: "Import a document or paste your resume. Check the extracted text before tailoring. Your original stays separate.",
  },
  {
    target: "resume-job",
    title: "Bring the job description",
    text: "Paste the actual requirements. Choose local or configured AI tailoring and review the sharing consent.",
  },
  {
    target: "resume-review",
    title: "Review the evidence",
    text: "Compare the saved original with the proposed version. Save edits and approve only when the content is accurate.",
  },
  {
    target: "resume-export",
    title: "Export a reviewed version",
    text: "Export controls unlock after review. Original-template PDF export also requires LaTeX source and an enabled compiler.",
  },
];
export default function ResumeTour({ account, onNavigate }: { account: string; onNavigate?:(step:number)=>void }) {
  const navigate=useRef(onNavigate);navigate.current=onNavigate;
  const reduced = useReducedMotion();
  const key = `pathwise.resume-tour.v1.${account}`;
  const [step, setStep] = useState<number | null>(() =>
    localStorage.getItem(key) ? null : 0,
  );
  const [rect, setRect] = useState<DOMRect | null>(null);
  const replay = useRef<HTMLButtonElement>(null);
  const close = () => {
    localStorage.setItem(key, "seen");
    setStep(null);
    replay.current?.focus();
  };
  useEffect(() => {
    if (step === null) return;
    navigate.current?.(step);
    let element = document.getElementById(steps[step].target);
    element?.scrollIntoView({ behavior: "instant", block: "center" });
    let frame = 0;
    const update = () => {
      if (frame) return;
      frame = requestAnimationFrame(() => {
        frame = 0;
        element = document.getElementById(steps[step].target);
        setRect(element?.getBoundingClientRect() || null);
      });
    };
    setRect(element?.getBoundingClientRect() || null);
    const observer = new ResizeObserver(update);
    if (element) observer.observe(element);
    const mountObserver=new MutationObserver(update);
    const studio=document.querySelector('.resume-main');
    if(studio)mountObserver.observe(studio,{childList:true,subtree:true});
    window.addEventListener("resize", update);
    window.addEventListener("scroll", update, true);
    const keydown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        localStorage.setItem(key, "seen");
        setStep(null);
        replay.current?.focus();
      }
    };
    window.addEventListener("keydown", keydown);
    return () => {
      cancelAnimationFrame(frame);
      observer.disconnect();
      mountObserver.disconnect();
      window.removeEventListener("resize", update);
      window.removeEventListener("scroll", update, true);
      window.removeEventListener("keydown", keydown);
    };
  }, [step, key]);
  return (
    <>
      <button
        ref={replay}
        className="text-link tour-replay"
        onClick={() => setStep(0)}
      >
        Replay tour
      </button>
      {step !== null && (
        <>
          {rect && (
            <motion.div
              className="tour-outline"
              aria-hidden="true"
              initial={false}
              transition={{
                duration: reduced ? 0 : 0.28,
                ease: [0.22, 1, 0.36, 1],
              }}
              animate={{
                top: rect.top - 4,
                left: rect.left - 4,
                width: rect.width + 8,
                height: rect.height + 8,
              }}
            />
          )}
          <motion.aside
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            className="tour-card"
            role="dialog"
            aria-modal="false"
            aria-labelledby="tour-title"
          >
            <div className="tour-top">
              <span>
                QUICK TOUR · {step + 1} / {steps.length}
              </span>
              <button aria-label="Skip tour" onClick={close}>
                ×
              </button>
            </div>
            <h2 id="tour-title">{steps[step].title}</h2>
            <p>{steps[step].text}</p>
            <div>
              <button className="text-link" onClick={close}>
                Skip
              </button>
              <span />
              <button
                className="secondary-button"
                disabled={step === 0}
                onClick={() => setStep(step - 1)}
              >
                Back
              </button>
              <button
                className="primary-button"
                onClick={() =>
                  step === steps.length - 1 ? close() : setStep(step + 1)
                }
              >
                {step === steps.length - 1 ? "Done" : "Next"}
              </button>
            </div>
          </motion.aside>
        </>
      )}
    </>
  );
}
