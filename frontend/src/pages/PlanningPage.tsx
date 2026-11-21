import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, type Plan, type PlanStrategy } from '../api'
import { formatDateTime, formatTime } from '../format'

const STRATEGY_LABEL: Record<PlanStrategy, string> = {
  PRIORITY_SLA: 'Priority and SLA (the heuristic)',
  FIRST_COME_FIRST_SERVED: 'First come, first served (baseline for comparison)',
}

/**
 * Automatic planning (FR-07). The dispatcher first previews the plan and sees why every visit was placed where it
 * was, then applies it. Visits that already exist are never moved.
 */
export function PlanningPage() {
  const [horizonDays, setHorizonDays] = useState('14')
  const [strategy, setStrategy] = useState<PlanStrategy>('PRIORITY_SLA')
  const [replanUnlocked, setReplanUnlocked] = useState(false)
  const [plan, setPlan] = useState<Plan | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const days = Number(horizonDays)
  const validDays = Number.isInteger(days) && days >= 1 && days <= 60

  async function execute(apply: boolean) {
    setBusy(true)
    setError(null)
    try {
      const options = { horizonDays: days, strategy, replanUnlocked }
      setPlan(apply ? await api.runPlan(options) : await api.previewPlan(options))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  const empty = plan !== null && plan.placements.length === 0 && plan.unplaced.length === 0

  return (
    <>
      <section className="card stack">
        <h1>Auto planning</h1>
        <p className="muted">
          The planner takes every request that is new or waiting for a slot, most important first, and looks for the
          best free time among the qualified technicians. It never breaks the rules of manual assignment (skills,
          working hours, absences, no overlaps, time to drive) and never moves a visit that already exists.
          Preview the plan first; nothing is saved until you apply it.
        </p>
        <form className="actions" onSubmit={(e) => { e.preventDefault(); void execute(false) }}>
          <label>
            Look ahead (days)
            <input type="number" min={1} max={60} value={horizonDays} onChange={(e) => setHorizonDays(e.target.value)} />
          </label>
          <label>
            Strategy
            <select value={strategy} onChange={(e) => setStrategy(e.target.value as PlanStrategy)}>
              {(Object.keys(STRATEGY_LABEL) as PlanStrategy[]).map((s) => (
                <option key={s} value={s}>{STRATEGY_LABEL[s]}</option>
              ))}
            </select>
          </label>
          <button type="submit" disabled={busy || !validDays}>{busy ? 'Working…' : 'Preview plan'}</button>
        </form>
        <label className="check">
          <input type="checkbox" checked={replanUnlocked} onChange={(e) => setReplanUnlocked(e.target.checked)} />
          Also plan again the visits that earlier automatic runs created (visits fixed by hand and started jobs stay)
        </label>
        {!validDays && <p className="error" role="alert">Enter a whole number of days from 1 to 60.</p>}
        {error && <p className="error" role="alert">{error}</p>}
      </section>

      {plan && (
        <section className="card stack">
          <div className="actions spread">
            <h2>{plan.applied ? `Plan #${plan.runId} applied` : 'Preview (not saved)'}</h2>
            {!plan.applied && !empty && (
              <button type="button" disabled={busy} onClick={() => void execute(true)}>Apply this plan</button>
            )}
          </div>
          {plan.applied && (
            <p className="notice">
              The visits are saved and the requests are scheduled. The technicians can see them in My day.
            </p>
          )}
          {!plan.applied && !empty && (
            <p className="hint">
              The plan is calculated again when you apply it, so if someone changed the schedule in the meantime the
              saved result may differ slightly from this preview.
            </p>
          )}
          {empty && <p className="muted">There is nothing to plan: no request is new or waiting for a slot.</p>}

          {!empty && <Metrics plan={plan} />}

          {plan.placements.length > 0 && (
            <>
              <h3>Planned visits ({plan.placements.length})</h3>
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Request</th><th>Service</th><th>Weight</th><th>Technician</th><th>Visit</th>
                      <th>Driving</th><th>SLA</th><th>Why</th>
                    </tr>
                  </thead>
                  <tbody>
                    {plan.placements.map((p) => (
                      <tr key={p.requestId}>
                        <td><Link to={`/requests/${p.requestId}`}>#{p.requestId}</Link></td>
                        <td>{p.serviceType}<div className="hint">{p.city}</div></td>
                        <td>{p.priorityWeight}</td>
                        <td>{p.technicianName}</td>
                        <td>
                          {formatDateTime(p.startAt)}–{formatTime(p.endAt)}
                          {p.previousStartAt && (
                            <div className="hint">was {formatDateTime(p.previousStartAt)}, {p.previousTechnicianName}</div>
                          )}
                        </td>
                        <td>{p.travelMinutesBefore} min</td>
                        <td>
                          {p.slaMet ? 'Met' : <span className="error">Missed</span>}
                          <div className="hint">by {formatDateTime(p.slaDeadline)}</div>
                          {!p.inPreferredWindow && <div className="hint">outside the preferred window</div>}
                        </td>
                        <td className="wrap">
                          <details>
                            <summary>Explain</summary>
                            <p>{p.explanation}</p>
                          </details>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}

          {plan.unplaced.length > 0 && (
            <>
              <h3>Could not be planned ({plan.unplaced.length})</h3>
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr><th>Request</th><th>Service</th><th>Weight</th><th>Reason</th></tr>
                  </thead>
                  <tbody>
                    {plan.unplaced.map((u) => (
                      <tr key={u.requestId}>
                        <td><Link to={`/requests/${u.requestId}`}>#{u.requestId}</Link></td>
                        <td>{u.serviceType}<div className="hint">{u.city}</div></td>
                        <td>{u.priorityWeight}</td>
                        <td className="wrap">{u.message}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <p className="hint">These requests stay in the queue as “Waiting for a slot”; assign them by hand or plan again later.</p>
            </>
          )}
        </section>
      )}
    </>
  )
}

function Metrics({ plan }: { plan: Plan }) {
  const m = plan.metrics
  const items: [string, string][] = [
    ['Planned', `${m.placed} of ${m.requests}`],
    ['Not planned', String(m.unplaced)],
    ['SLA met / missed', `${m.slaMet} / ${m.slaMissed}`],
    ['Driving added', `${m.addedTravelMinutes} min`],
    ['Weighted lateness', `${m.weightedTardinessMinutes} min`],
    ['Outside preferred window', String(m.outsideWindow)],
  ]
  return (
    <dl className="metrics">
      {items.map(([label, value]) => (
        <div key={label}>
          <dt>{label}</dt>
          <dd>{value}</dd>
        </div>
      ))}
    </dl>
  )
}
