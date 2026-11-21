# ADR 0004: The automatic planner is a deterministic constructive heuristic

Status: accepted (22 Nov 2026)

## Context
Requirement FR-07 asks for automatic distribution of requests among technicians. The dispatcher must be
able to understand and trust the result, the same input must give the same plan (the experiments in
chapter 5 compare plans), and a plan must never break a rule that manual assignment obeys.

## Decision
`ConstructiveScheduler` in `scheduling/core` builds the plan greedily:

1. Requests are sorted by priority weight (descending), then SLA deadline (ascending), then id.
2. For each request every active technician with all required skills is searched for the cheapest free
   slot inside the planning horizon (14 days by default). Candidate start times are a 15-minute grid plus
   "tight" times (right after the previous visit, right before the next one, straight from home at the
   start of the day). Each candidate is accepted only if `FeasibilityChecker` reports no violation.
3. The cost of a slot is `1 * waiting minutes + 2 * added driving minutes + 2880 if outside the customer's
   preferred window + 5 * minutes after the SLA deadline`. The technician with the lowest cost wins; ties
   are broken by earlier start, then by technician id.
4. The chosen visit is inserted into that technician's day, so the next request sees it.
5. A request with no feasible slot is reported with the reason (no qualified technician, or the most
   frequent obstacles) and stays "waiting for a slot".

`PlanningService` loads the data, runs the core, and either only returns the plan (preview) or saves
visits, work orders and request statuses in one transaction (run). Visits that already exist, manual ones
included, are never moved. The run is recorded in `schedule_run`; its visits are CONFIRMED and not locked.
Start times that depend on driving (right after the previous visit) are rounded to 5 minutes.

Re-planning (step 3.2) uses the same planner. With `replanUnlocked` the visits that an earlier automatic run
created (CONFIRMED, not locked, not started) are cancelled and planned again together with the open requests;
manual visits are locked and never move. When an absence is added, `ReplanningService` releases the
automatic visits that fall into it and plans exactly those requests again; manual visits that fall into the
absence are only reported ("needs attention"), because the dispatcher decided them. A cancelled visit is
flushed to the database before the new one is written, so the constraints never see two active visits of
one request.

A baseline strategy (first come, first served, earliest slot, no driving cost) is available for the
experiments.

## Consequences
+ Fast (200 requests and 8 technicians in well under a second) and explainable: every visit carries a
  sentence that says who was chosen, why, and who was the next best.
+ Deterministic and covered by unit tests, including a test that re-checks every placement with the
  same checker that manual assignment uses.
- A greedy method gives no optimality guarantee; an earlier choice can block a better later one.
  An optional solver (OR-Tools) could be compared with it after the deadline.
- The weights are engineering choices. The preferred window is a soft goal with a large penalty
  (the thesis must say this consistently).

## Alternatives considered
Exact optimisation / CP-SAT (stronger but harder to explain and to run in the same service, kept as an
optional extension); random or genetic search (not reproducible); planning per day only (misses the
SLA of requests that cannot be served today).
