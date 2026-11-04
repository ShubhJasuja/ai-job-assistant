import { motion } from "motion/react";
import { useEffect, useState } from "react";
import { ResumeAnalysis } from "./services/workspace";

export default function ResumeChanges({
  analysis,
  text,
  disabled,
  onChange,
}: {
  analysis: ResumeAnalysis;
  text: string;
  disabled: boolean;
  onChange: (text: string) => void;
}) {
  const [index, setIndex] = useState(0);
  useEffect(() => setIndex(0), [analysis]);
  const change = analysis.changes[index];
  if (!change)
    return (
      <div className="change-review">
        <strong>This version matches your original</strong>
        <p>
          No safe edits were applied. Local refinement aligns equivalent job terminology
          and prioritizes existing evidence; AI tailoring can restructure statements after a separate evidence review.
          Neither mode should add experience or promise a higher relevance score.
        </p>
      </div>
    );
  const lines = text.split(/\r?\n/);
  const canRestore =
    (change.type === "Reworded" || change.type === "Reordered and reworded") && lines[change.line - 1] === change.after;
  return (
    <motion.section
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      className="change-review"
      aria-label="Review individual changes"
    >
      <header>
        <strong>
          Change {index + 1} of {analysis.changes.length}
        </strong>
        <div>
          <button
            className="secondary-button"
            aria-label="Previous change"
            disabled={index === 0}
            onClick={() => setIndex(index - 1)}
          >
            ←
          </button>
          <button
            className="secondary-button"
            aria-label="Next change"
            disabled={index === analysis.changes.length - 1}
            onClick={() => setIndex(index + 1)}
          >
            →
          </button>
        </div>
      </header>
      <motion.article
        key={index}
        initial={{ opacity: 0.25, x: 6 }}
        animate={{ opacity: 1, x: 0 }}
        aria-live="polite"
      >
        <span className="change-kind">
          {change.type} · line {change.line} · verify accuracy
        </span>
        <div className="change-before">
          <small>ORIGINAL</small>
          <p>{change.before || "(No text)"}</p>
        </div>
        <div className="change-after">
          <small>PROPOSED</small>
          <p>{change.after || "(Removed)"}</p>
        </div>
      </motion.article>
      <button
        className="secondary-button"
        disabled={disabled || !canRestore}
        onClick={() => {
          lines[change.line - 1] = change.before;
          onChange(lines.join("\n"));
        }}
      >
        Restore original wording
      </button>
      <p className="field-help">
        Changes describe the last saved comparison. Save edits to refresh it,
        then approve the complete version. Reordered lines should be reviewed
        together in the full document.
      </p>
    </motion.section>
  );
}
