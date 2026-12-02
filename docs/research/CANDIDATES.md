# Improvement candidates (gated, awaiting owner approval)

Each candidate passes the integration gate before it is proposed. The gate checks:
- user value, with evidence;
- fit with existing flows, without creating a parallel concept;
- whether it works locally and offline;
- AI cost per active user;
- size impact;
- cross-platform portability;
- maintenance and security risk;
- commercial differentiation.

Approved items move to `docs/BACKLOG.md` with an `R-` id.

| Id | Idea | Source (evidence) | Gate verdict | Owner decision |
|---|---|---|---|---|
| R-HC1 | Derive resting HR / nightly HR trend from raw heart-rate samples when Samsung Health doesn't write RestingHeartRate/HRV | Real S24 check, 2 Dec (O) | Pass: improves readiness for all Samsung users, local, no cost | Queued in backlog |
| R-AUTH1 | Help text when Google sign-in replaces an unverified password account | Firebase docs (D) | Pass: small | Queued in backlog |
