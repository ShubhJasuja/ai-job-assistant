# Reusable application details

Profile contains two distinct purposes: reusable employer-form details, and professional role/location/experience preferences. Contact fields are explicitly confirmed; names are never split or inferred. Importing PDF, text or single-file LaTeX saves a private original immediately. A default resume and the skills actually present in it can then be reviewed and confirmed.

`/api/v1/application-profile` is owner-scoped. Updates require the latest profile revision and the selected resume revision. Unsupported fields, unsafe links, unowned originals, unconfirmed details and stale writes are rejected. Clearing the reusable profile preserves account data, originals and applications. Export/deletion include it. V37 is applied locally and must not be edited.

Confirmed skills affect database relevance ordering before pagination and conservative match explanations. Aliases are deduplicated; no experience years, qualifications or achievements are inferred. Editing the default resume content suspends its matching evidence until reconfirmed. Template/title-only changes do not invent a content change. Ranking remains an internal relevance estimate, not a hiring probability.

Home links to setup/review. Job-centred Resume Studio selects the confirmed default while allowing another original. New legacy preparations can reuse confirmed details; existing drafts retain their exact saved values and snapshots. Prefill never grants review, fill or submission approval. Secure connected extension delivery remains a separate workstream.

Verification is recorded in PROJECT_REVIEW.md. First-session guidance, actual original import/save/reload, nontechnical skills, changed-resume suspension, failure recovery, concurrent-write conflict, dirty navigation, default selection among multiple originals and old-draft preservation have browser coverage. Local deployment and public certification remain separate.
