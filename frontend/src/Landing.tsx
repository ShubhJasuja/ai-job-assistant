import { useState } from "react";
import { motion, useReducedMotion } from "motion/react";
import {
  CareerStory,
  DiscoveryDemo,
  TailoringDemo,
  TrackingDemo,
  Reveal,
  cinematicEase,
} from "./LandingMotion";
import "./motion.css";
import BrandIcon from "./BrandIcon";
import ProductHeader from "./ProductHeader";
import HomePersonalization from "./HomePersonalization";

const stages = [
  {
    title: "Discover",
    icon: "Discover jobs",
    text: "Find relevant roles",
    detail:
      "Search employer-sourced listings. Inspect the requirements, freshness and evidence behind your fit.",
  },
  {
    title: "Tailor",
    icon: "Resumes",
    text: "Refine your resume",
    detail:
      "Start with your experience. Compare suggested wording against your original and review before export.",
  },
  {
    title: "Track",
    icon: "Applications",
    text: "See your progress",
    detail:
      "Keep application stages, notes and follow-up dates together. You decide when to take the next step.",
  },
];
export default function Landing({
  enter,
  signIn,
  token, accountName, navigate, signOut,
}: {
  enter: () => void;
  signIn: () => void;
  token: string | null; accountName: string; navigate: (route: string) => void; signOut: () => void;
}) {
  const [active, setActive] = useState(0);
  const reduced = useReducedMotion();
  const HeroHeading = token ? 'h2' : 'h1';
  const enterAt = (delay: number, y = 18) => ({
    initial: reduced ? (false as const) : { opacity: 0, transform: `translateY(${y}px)` },
    animate: { opacity: 1, transform: "none" },
    transition: {
      duration: reduced ? 0 : 0.65,
      delay: reduced ? 0 : delay,
      ease: cinematicEase,
    },
  });
  return (
    <div className={`landing cinematic-landing ${token ? 'authenticated-home' : ''}`}>
      <ProductHeader home authenticated={!!token} name={accountName} navigate={navigate} signIn={signIn} signOut={signOut} />
      <main id="landing-content" tabIndex={-1}>
        {token && <HomePersonalization token={token} name={accountName} navigate={navigate} />}
        <section className="landing-hero">
          <div className="hero-atmosphere" aria-hidden="true">
            <div className="hero-light" />
            <svg viewBox="0 0 1200 600" preserveAspectRatio="none">
              <path d="M-100 540 Q500 20 1300 420" />
            </svg>
          </div>
          <div className="hero-copy">
            <HeroHeading className="hero-title" aria-label="Your next opportunity. A clearer path to it.">
              <span className="headline-mask">
                <motion.span
                  className="headline-line"
                  aria-hidden="true"
                  data-testid="hero-line-1"
                  initial={reduced ? false : { transform: "translateY(110%)", opacity: 0 }}
                  animate={{ transform: "none", opacity: 1 }}
                  transition={{
                    duration: 0.8,
                    delay: 0.18,
                    ease: cinematicEase,
                  }}
                >
                  Your next opportunity.
                </motion.span>
              </span>
              <span className="headline-mask">
                <motion.span
                  className="headline-line headline-accent"
                  aria-hidden="true"
                  data-testid="hero-line-2"
                  initial={reduced ? false : { transform: "translateY(110%)", opacity: 0 }}
                  animate={{ transform: "none", opacity: 1 }}
                  transition={{
                    duration: 0.8,
                    delay: 0.34,
                    ease: cinematicEase,
                  }}
                >
                  A clearer path to it.
                </motion.span>
              </span>
            </HeroHeading>
            <motion.p className="hero-subtitle" {...enterAt(0.48)}>
              Discover jobs. Understand your fit. Tailor your resume.
              <br className="desktop-break" /> Move forward confidently.
            </motion.p>
            <motion.div className="hero-actions" {...enterAt(0.58, 12)}>
              <button className="primary-button" onClick={enter}>
                Discover opportunities <span aria-hidden="true">↗</span>
              </button>
              <a href="#how-it-works">
                See how it works <span aria-hidden="true">↓</span>
              </a>
            </motion.div>
            <motion.p className="hero-note" {...enterAt(0.68, 8)}>
              Your experience. Your decisions. One place to move forward.
            </motion.p>
          </div>
          <motion.div
            className="career-preview"
            id="product"
            {...enterAt(0.62, 36)}
          >
            <div className="preview-top">
              <span>
                <i /> Your career workspace
              </span>
              <span>Concept preview</span>
            </div>
            <div className="journey-visual">
              <svg
                className="journey-line"
                viewBox="0 0 900 230"
                preserveAspectRatio="none"
                aria-hidden="true"
              >
                <motion.path
                  d="M100 100 C250 100 240 170 450 120 S650 60 800 120"
                  initial={reduced ? false : { pathLength: 0 }}
                  animate={{ pathLength: 1 }}
                  transition={{
                    duration: 0.7,
                    delay: 0.65,
                    ease: cinematicEase,
                  }}
                />
              </svg>
              {stages.map((stage, index) => (
                <motion.button
                  {...enterAt(0.68 + index * 0.07, 20)}
                  whileHover={reduced ? {} : { transform: "translateY(-6px)" }}
                  key={stage.title}
                  className={`journey-card journey-${index} ${active === index ? "selected" : ""}`}
                  onClick={() => setActive(index)}
                  aria-pressed={active === index}
                >
                  <div className="journey-icon">
                    <BrandIcon name={stage.icon} />
                    <span>0{index + 1}</span>
                  </div>
                  <h2>{stage.title}</h2>
                  <p>{stage.text}</p>
                  <div className="illustration-lines" aria-hidden="true">
                    <i />
                    <i />
                    <i />
                  </div>
                  <span className="journey-card-footer">
                    {index === 0
                      ? "Explore the possibilities"
                      : index === 1
                        ? "Keep your original intact"
                        : "Make your next move"}{" "}
                    <b>↗</b>
                  </span>
                </motion.button>
              ))}
            </div>
            <div className="preview-caption" aria-live="polite">
              <strong>{stages[active].title}</strong>
              <p>{stages[active].detail}</p>
            </div>
            <small className="concept-note">
              Illustration of the workflow. No live jobs or candidate data
              shown.
            </small>
          </motion.div>
        </section>
        <Reveal className="landing-section problem-section">
          <p className="landing-eyebrow">LESS SCATTERED. MORE INTENTIONAL.</p>
          <h2>
            Your search deserves
            <br />
            more than another spreadsheet.
          </h2>
          <p>
            Job tabs, resume files, application notes. Bring the pieces together
            so you can spend less time organizing and more time making a
            considered next move.
          </p>
        </Reveal>
        <CareerStory />
        <Reveal className="landing-section showcase">
          <div>
            <p className="landing-eyebrow">01 / DISCOVER WITH CONTEXT</p>
            <h2>
              A role is more
              <br />
              than a job title.
            </h2>
            <p>
              Research requirements, source dates and work arrangements.
              Understand why a role may fit before preparing an application.
            </p>
            <button className="text-link" onClick={enter}>
              Explore job discovery ↗
            </button>
          </div>
          <DiscoveryDemo />
        </Reveal>
        <Reveal className="landing-section showcase reverse">
          <div>
            <p className="landing-eyebrow">02 / RESUME STUDIO</p>
            <h2>
              More relevant.
              <br />
              Still entirely you.
            </h2>
            <p>
              Keep your original intact. Compare wording changes, review the
              evidence and export a version you can stand behind.
            </p>
            <p>
              Have the original LaTeX source? Retain its supported template with
              validated PDF export where compilation is enabled.
            </p>
          </div>
          <TailoringDemo />
        </Reveal>
        <Reveal className="landing-section showcase">
          <div>
            <p className="landing-eyebrow">03 / KEEP MOVING</p>
            <h2>
              Every application.
              <br />A clear next action.
            </h2>
            <p>
              Record notes, follow-up dates and status changes in one place.
              Preparing a document does not mean an application has been
              submitted.
            </p>
          </div>
          <TrackingDemo />
        </Reveal>
        <Reveal className="landing-section trust-section">
          <span className="landing-eyebrow">CLARITY OVER PROMISES</span>
          <h2>
            Assistance you can question.
            <br />
            Decisions you control.
          </h2>
          <div>
            <p>
              Relevance is an estimate, not an ATS score or a hiring prediction.
              Read the evidence and make your own assessment.
            </p>
            <p>
              Review AI suggestions before using them. Submission is only marked
              confirmed when an authorized integration returns a receipt. Otherwise,
              complete the employer's application yourself.
            </p>
          </div>
        </Reveal>
        <Reveal className="landing-section final-cta">
          <span className="landing-eyebrow">YOUR NEXT CHAPTER STARTS HERE</span>
          <h2>Find your direction.</h2>
          <button className="primary-button" onClick={enter}>
            Discover opportunities ↗
          </button>
        </Reveal>
      </main>
      <footer className="landing-footer">
        <span className="landing-brand">↗ Pathwise</span>
        <p>A more intentional job search.</p>
        <button onClick={token ? ()=>navigate("Settings") : signIn}>{token ? "Your account →" : "Sign in →"}</button>
      </footer>
    </div>
  );
}
