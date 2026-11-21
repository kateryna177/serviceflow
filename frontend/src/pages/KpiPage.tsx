import { useCallback, useEffect, useState } from 'react'
import { api, errorMessage, type Kpi } from '../api'
import { STATUS_LABEL, shiftDay, todayIso } from '../format'

const hours = (minutes: number) => `${(minutes / 60).toFixed(1)} h`
const percent = (value: number | null) => (value === null ? '—' : `${value.toFixed(1)} %`)

/**
 * Key performance indicators for the dispatcher: are the SLAs kept, how busy are the technicians, how much time goes
 * into driving. The numbers come from the server; the definitions are shown under the figures so nobody has to guess.
 */
export function KpiPage() {
  const [from, setFrom] = useState(shiftDay(todayIso(), -7))
  const [to, setTo] = useState(shiftDay(todayIso(), 7))
  const [kpi, setKpi] = useState<Kpi | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async () => {
    setBusy(true)
    setError(null)
    try {
      setKpi(await api.getKpi(from, to))
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }, [from, to])
  // The first load uses the default period; later loads happen when the dispatcher presses "Show".
  useEffect(() => { void load() }, []) // eslint-disable-line react-hooks/exhaustive-deps

  const validPeriod = from !== '' && to !== '' && from <= to

  return (
    <>
      <section className="card stack">
        <h1>KPI</h1>
        <p className="muted">
          How well the schedule works for the chosen days. Choose a period and press Show; by default it is the last
          seven and the next seven days.
        </p>
        <form className="actions" onSubmit={(e) => { e.preventDefault(); void load() }}>
          <label>From<input type="date" value={from} onChange={(e) => setFrom(e.target.value)} /></label>
          <label>To<input type="date" value={to} onChange={(e) => setTo(e.target.value)} /></label>
          <button type="submit" disabled={busy || !validPeriod}>{busy ? 'Loading…' : 'Show'}</button>
        </form>
        {!validPeriod && <p className="error" role="alert">The end date must not be before the start date.</p>}
        {error && <p className="error" role="alert">{error}</p>}
      </section>

      {kpi && (
        <>
          <section className="card stack">
            <h2>Service level (SLA)</h2>
            <dl className="metrics big">
              <Tile label="Completed in time" value={percent(kpi.sla.share)}
                    sub={`${kpi.sla.completedInSla} of ${kpi.sla.completed} completed`} />
              <Tile label="Planned too late" value={String(kpi.sla.plannedLate)} sub="visit ends after the SLA deadline" />
              <Tile label="Overdue, no visit" value={String(kpi.sla.overdue)} sub="waiting requests past the deadline" />
              <Tile label="Average wait" value={kpi.workload.averageWaitHours === null ? '—' : `${kpi.workload.averageWaitHours} h`}
                    sub="from request to start of visit" />
            </dl>
          </section>

          <section className="card stack">
            <h2>Workload</h2>
            <dl className="metrics big">
              <Tile label="Utilization" value={percent(kpi.workload.utilizationPercent)}
                    sub="(work + driving) / working hours" />
              <Tile label="Visits" value={String(kpi.workload.visits)} />
              <Tile label="Work" value={hours(kpi.workload.workMinutes)} />
              <Tile label="Driving" value={hours(kpi.workload.drivingMinutes)}
                    sub={kpi.workload.workMinutes + kpi.workload.drivingMinutes === 0 ? undefined
                      : `${Math.round(kpi.workload.drivingMinutes * 100 / (kpi.workload.workMinutes + kpi.workload.drivingMinutes))} % of busy time`} />
            </dl>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr><th>Technician</th><th>Visits</th><th>Work</th><th>Driving</th><th>Available</th><th>Utilization</th><th /></tr>
                </thead>
                <tbody>
                  {kpi.technicians.map((t) => (
                    <tr key={t.id}>
                      <td>{t.name}{!t.active && <div className="hint">not active</div>}</td>
                      <td>{t.visits}</td>
                      <td>{hours(t.workMinutes)}</td>
                      <td>{hours(t.drivingMinutes)}</td>
                      <td>{hours(t.availableMinutes)}</td>
                      <td>{percent(t.utilizationPercent)}</td>
                      <td>
                        {t.utilizationPercent !== null && (
                          <div className={t.utilizationPercent > 100 ? 'bar over' : 'bar'} aria-hidden="true">
                            <span style={{ width: `${Math.min(t.utilizationPercent, 100)}%` }} />
                          </div>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {kpi.technicians.some((t) => (t.utilizationPercent ?? 0) > 100) && (
              <p className="hint">A red bar means the technician is booked for more time than the working hours allow
                (for example after an absence was added): look at that technician’s schedule.</p>
            )}
          </section>

          <section className="card stack">
            <h2>Requests created in the period: {kpi.requests.created}</h2>
            <dl className="metrics">
              {(Object.keys(kpi.requests.byStatus) as (keyof Kpi['requests']['byStatus'])[]).map((status) => (
                <Tile key={status} label={STATUS_LABEL[status]} value={String(kpi.requests.byStatus[status])} />
              ))}
            </dl>
            <p className="hint">
              Completed in time = completed requests whose work finished before the SLA deadline. Available time =
              working hours minus absences of active technicians. Visits count by the day they start.
            </p>
          </section>
        </>
      )}
    </>
  )
}

function Tile({ label, value, sub }: { label: string; value: string; sub?: string }) {
  return (
    <div>
      <dt>{label}</dt>
      <dd>{value}</dd>
      {sub && <div className="sub">{sub}</div>}
    </div>
  )
}
