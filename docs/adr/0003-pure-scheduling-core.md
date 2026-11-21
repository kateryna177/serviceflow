# ADR 0003: Scheduling rules live in a pure Java core

Status: accepted (13 Nov 2026)

## Context
Whether a technician can do a job at a given time depends on skills, working hours, absences, other jobs
and driving time. The same decision is needed by the dispatcher (manual assignment, "find free slots")
and, later, by the automatic planner. A rule that exists in two places will eventually differ.

## Decision
The decision is made by `FeasibilityChecker` in `scheduling/core`, plain Java with no Spring and no
database access. It receives all inputs as data (`AssignmentProposal`) and returns hard violations and
soft warnings (`FeasibilityResult`). Services load the data, call the checker, and save only feasible
assignments. The database repeats the two most important guarantees (no overlapping visits of one
technician, one active visit per request) as constraints.

## Consequences
+ Every rule has a fast unit test without a database (23 tests run in milliseconds).
+ Manual assignment, slot suggestions and the future planner share one definition of "feasible".
+ The scenario in section 5.4 (experiments) can call the core directly.
- The service has to load all data for the check up front; for one technician and a few days this is cheap.

## Alternatives considered
Rules inside SQL queries (hard to test, hard to explain); rules inside entities (mixes persistence with
scheduling logic); validation only in the UI (not trustworthy).
