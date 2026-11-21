import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, type ScheduleAppointment } from '../api'
import { formatTime } from '../format'

/** Dispatcher and administrator: all visits of one day, grouped by technician. */
export function SchedulePage() {
  const [date, setDate] = useState(() => new Date().toLocaleDateString('en-CA')) // YYYY-MM-DD
  const [items, setItems] = useState<ScheduleAppointment[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api.listAppointments(date)
      .then((list) => { setError(null); setItems(list) })
      .catch((e) => setError(errorMessage(e)))
  }, [date])

  const byTechnician = useMemo(() => {
    const groups = new Map<string, ScheduleAppointment[]>()
    for (const a of items ?? []) {
      const key = a.technicianName ?? `Technician ${a.technicianId}`
      groups.set(key, [...(groups.get(key) ?? []), a])
    }
    return [...groups.entries()]
  }, [items])

  return (
    <>
      <section className="card">
        <div className="actions spread">
          <h1>Schedule</h1>
          <label className="inline">
            Day
            <input type="date" value={date} onChange={(e) => { setItems(null); setDate(e.target.value) }} />
          </label>
        </div>
        {error && <p className="error" role="alert">{error}</p>}
        {items === null && !error && <p className="muted">Loading…</p>}
        {items !== null && items.length === 0 && (
          <p className="muted">No visits on this day. Assign requests from the <Link to="/requests">request queue</Link>.</p>
        )}
      </section>

      {byTechnician.map(([name, visits]) => (
        <section className="card" key={name}>
          <h2>{name}</h2>
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>Time</th><th>Driving</th><th>Service</th><th>Customer</th><th>Address</th><th>Request</th></tr>
              </thead>
              <tbody>
                {visits.map((v) => (
                  <tr key={v.id}>
                    <td>{formatTime(v.startAt)}–{formatTime(v.endAt)}{v.locked ? ' 🔒' : ''}</td>
                    <td>{v.travelMinutesBefore} min</td>
                    <td>{v.serviceTypeName}</td>
                    <td>{v.customerName ?? '—'}</td>
                    <td>{v.addressLine}, {v.city}</td>
                    <td><Link to={`/requests/${v.requestId}`}>#{v.requestId}</Link></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      ))}
    </>
  )
}
