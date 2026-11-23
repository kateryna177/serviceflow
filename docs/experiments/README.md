# Planning experiment (thesis section 5.4)

Compares three ways of distributing the same backlog of service requests among the same technicians:

| Method | What it does |
|---|---|
| `MANUAL` | Simulated dispatcher: requests in the order they arrived, the least loaded qualified technician, the first free time inside the customer's preferred window (otherwise the first free time). No route optimisation. |
| `FCFS` | The planner with the baseline strategy (`FIRST_COME_FIRST_SERVED`): arrival order, earliest possible start. |
| `HEURISTIC` | The planner with the default strategy (`PRIORITY_SLA`): priority and SLA ordering, full cost function. |

All three use `FeasibilityChecker`, so every plan obeys the same hard constraints (skills, working hours, absences,
no overlaps, driving time). The runner re-checks every visit independently; the column `hard_violations` must be 0.

## Data

Generated from a seed (`generate` in `PlanningExperiment.java`), so every number can be reproduced:

* two designs, 30 random data sets (seeds 1-30) for each:
  * **scaled fleet** (the main experiment, as planned in section 5.4): 50 requests / 5 technicians, 100 / 10, 200 / 20;
  * **fixed fleet** (a stress test): 50, 100 and 200 requests for the same 6 technicians (a light, a heavy and an overloaded period);
* service types, durations, base priorities, SLA hours and required skills as in the reference data (migration V2);
* urgency: 80 % normal, 15 % urgent, 5 % emergency (priority factor 1/3/9, SLA x1/x0.5/x0.25);
* every request is at most 24 hours old and at most half of its SLA window old when planning starts (Monday 23 Nov 2026, 08:00);
* 40 % of the customers name a preferred morning or afternoon in the next five working days;
* 80 % of the addresses in the city of Siauliai, 20 % in the surrounding district;
* technicians with six different skill profiles (repeated in a larger fleet), Monday-Friday 08:00-17:00, homes spread over the city (the same in every run);
* travel: 40 km/h, road factor 1.3; horizon 14 days; time step 15 minutes.

## Run

```bash
cd backend
mvn -q test-compile
java -cp target/test-classes:target/classes lt.vu.serviceflow.experiments.PlanningExperiment docs-out 30
```

On Windows use `;` instead of `:` in the class path. The first argument is the output folder, the second the number
of data sets per size. Running time is about two minutes. The class is not a JUnit test, so `mvn verify` does not run it.

## Results (`results/`)

| File | Content |
|---|---|
| `runs.csv` | One row per run (method, size, seed) with all indicators |
| `summary.csv` | Mean and standard deviation over the 30 runs, per size, fleet, method and indicator |
| `paired.csv` | In how many of the 30 data sets the heuristic is better / equal / worse than each other method |
| `sensitivity.csv` | The heuristic with one cost weight changed at a time |
| `exp_scaled.png`, `exp_fixed.png` | Figures for the thesis (scaled fleet, fixed fleet) |

Indicators: share of requests with the SLA met (visit starts before the deadline; unplaced requests count as missed),
the same for urgent and emergency requests only, weighted tardiness (priority weight x hours after the deadline),
mean wait from creation to visit start, driving minutes per visit (from home to the first job and between jobs),
share of visits inside the preferred window, standard deviation of booked hours between technicians, days until the
last visit, and computing time.

## Limits

* The "manual dispatcher" is a simple rule, not a measurement of real people.
* The data are synthetic; coordinates are random points around Siauliai, there is no real traffic.
* The heuristic has no workload-balance term, so booked hours are less even than with the dispatcher.
