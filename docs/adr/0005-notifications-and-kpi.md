# ADR 0005: In-app notifications written with the change, and KPIs calculated by a pure class

Status: accepted (22 Nov 2026)

## Context
Customers and technicians must learn when a visit is planned, moved or cancelled (use case UC16, "Send
notifications"), and the dispatcher needs figures that show whether the schedule works (SLA kept, technicians
busy, time spent driving). Both features must stay correct when the planner changes many visits at once, and
the figures must be easy to explain and to test by hand.

## Decision

### Notifications
* A notification is a row in `notification` (`user_id`, `request_id`, `type`, `subject`, `body`, `status`,
  `created_at`, `sent_at`, `read_at`). Migration V5 added `request_id` and `read_at` to the table from V1.
* The channel is the application itself: a user sees their messages on the Notifications page, and the header
  shows the number of unread ones (polled every 30 seconds). An in-app message is delivered the moment it is
  saved, so it is created with status `SENT`. `PENDING` and `FAILED` stay in the schema for a channel that can
  fail, such as e-mail; adding one means a sender that reads the `PENDING` rows, not a change of the model.
* `NotificationService` is called by the services that change visits, inside their transaction:
  `AssignmentService` (manual assign, reassign, unassign), `RequestService` (cancel),
  `PlanningService` (new and moved visits of a plan, visits that found no new place) and, through it,
  `ReplanningService` (absence). A message is therefore saved together with the change it reports: if the
  plan is rolled back, no message is left behind, and a saved plan never lacks its messages.
* Rules: the customer and the technician of the visit are told; the user who caused the change is not; a visit
  planned again at exactly the same time and place sends nothing; a visit given to another technician tells the old
  technician that it is cancelled and the new one that it is new. When the planner releases a visit and cannot
  place it again, both are told that it was cancelled and a new time will follow.
* The wording lives in `NotificationTexts`, a class without database or clock, tested alone. Times are written
  in the business time zone.
* A user can read and mark only their own messages; a foreign id is answered as "not found".

### KPIs
* `KpiCalculator` is a pure class: facts in, figures out. `KpiService` only collects the facts for the chosen
  days (default: 7 days back and 7 days ahead). The definitions are written in the class and shown on the page:
  * SLA share = completed requests whose work finished before the SLA deadline / completed requests (by
    completion time, in the period);
  * planned too late = visits not finished yet that end after the SLA deadline of their request;
  * overdue = requests still new or waiting for a slot whose deadline has passed;
  * utilization = (work minutes + driving minutes) / available minutes of active technicians, where available
    time is the working hours in the period minus absences (overlapping absences are counted once);
  * average wait = request creation to start of the visit, over the visits that start in the period.
* A percentage or an average is `null` (shown as a dash) when there is nothing to divide by, instead of a
  misleading 0.
* Utilization above 100% is not cut off: it is a signal that a technician is booked beyond the working hours.

## Consequences
* Notification texts are English only, like the rest of the interface.
* Notifications contain names and addresses. They are personal data: the GDPR step must delete or anonymize
  them when an account is anonymized (`user_id` has no cascade on purpose).
* Polling every 30 seconds is simple and enough for this system; WebSocket or server-sent events would remove
  the delay but add a stateful connection to a stateless back end (ADR 0002).
* The KPI page reads the same data as the planner, so the experiments of chapter 5 can use the same figures.
