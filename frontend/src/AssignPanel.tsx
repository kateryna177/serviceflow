import { useEffect, useState } from 'react'
import {
  api, ApiError, errorMessage,
  type AssignmentCheck, type ServiceRequest, type Suggestion, type Technician, type Violation,
} from './api'
import { formatDateTime, toLocalInput } from './format'

interface Props {
  request: ServiceRequest
  onChanged: (updated: ServiceRequest) => void
}

/** Dispatcher: gives a request to a technician. The server checks every hard constraint before saving. */
export function AssignPanel({ request, onChanged }: Props) {
  const [technicians, setTechnicians] = useState<Technician[]>([])
  const [technicianId, setTechnicianId] = useState<number | ''>('')
  const [start, setStart] = useState(request.appointment ? toLocalInput(request.appointment.startAt) : '')
  const [check, setCheck] = useState<AssignmentCheck | null>(null)
  const [suggestions, setSuggestions] = useState<Suggestion[] | null>(null)
  const [violations, setViolations] = useState<Violation[]>([])
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const scheduled = request.status === 'SCHEDULED'

  useEffect(() => {
    api.listTechnicians()
      .then((list) => {
        const active = list.filter((t) => t.active)
        setTechnicians(active)
        const current = request.appointment?.technicianId
        setTechnicianId(current && active.some((t) => t.userId === current) ? current : active[0]?.userId ?? '')
      })
      .catch((e) => setError(errorMessage(e)))
  }, [request.appointment?.technicianId])

  function clearResults() {
    setCheck(null)
    setViolations([])
    setError(null)
  }

  async function run(action: () => Promise<void>) {
    clearResults()
    setBusy(true)
    try {
      await action()
    } catch (e) {
      if (e instanceof ApiError && e.violations.length > 0) setViolations(e.violations)
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const payload = () => ({ requestId: request.id, technicianId: Number(technicianId), startAt: new Date(start).toISOString() })
  const ready = technicianId !== '' && start !== ''

  const findSlots = () => run(async () => {
    setSuggestions(await api.suggestSlots(request.id, Number(technicianId)))
  })

  const runCheck = () => run(async () => {
    setCheck(await api.checkAssignment(payload()))
  })

  const assign = () => run(async () => {
    const updated = await api.assign(payload())
    setSuggestions(null)
    onChanged(updated)
  })

  const unassign = () => run(async () => {
    const updated = await api.unassign(request.id)
    setSuggestions(null)
    onChanged(updated)
  })

  return (
    <section className="card narrow wide">
      <h2>{scheduled ? 'Reassign or unassign' : 'Assign a technician'}</h2>
      {scheduled && request.appointment && (
        <p className="current-visit">
          <strong>Currently assigned:</strong> {request.appointment.technicianName ?? 'technician'},{' '}
          {formatDateTime(request.appointment.startAt)} – {formatDateTime(request.appointment.endAt)}
          {request.appointment.locked ? ' 🔒' : ''}
        </p>
      )}
      <div className="stack">
        <label>
          Technician
          <select value={technicianId} onChange={(e) => { setTechnicianId(Number(e.target.value)); setSuggestions(null); clearResults() }}>
            {technicians.map((t) => (
              <option key={t.userId} value={t.userId}>{t.fullName} — {t.skills.map((s) => s.code).join(', ') || 'no skills'}</option>
            ))}
          </select>
        </label>

        <div>
          <button type="button" className="secondary" disabled={busy || technicianId === ''} onClick={() => void findSlots()}>
            Find free slots
          </button>
          {suggestions !== null && suggestions.length === 0 && (
            <p className="hint">No free slot in the next ten days. Check the skills, working hours and absences of this technician.</p>
          )}
          {suggestions !== null && suggestions.length > 0 && (
            <ul className="plain slots">
              {suggestions.map((s) => (
                <li key={s.startAt}>
                  <button type="button" className="link" onClick={() => { setStart(toLocalInput(s.startAt)); clearResults() }}>
                    {formatDateTime(s.startAt)}
                  </button>
                  <span className="hint"> · driving {s.travelMinutesBefore} min{s.warnings.length > 0 ? ' · ' + s.warnings[0] : ''}</span>
                </li>
              ))}
            </ul>
          )}
        </div>

        <label>
          Start of the visit
          <input type="datetime-local" value={start} onChange={(e) => { setStart(e.target.value); clearResults() }} />
          <span className="hint">The visit lasts as long as the service takes by default.</span>
        </label>

        {check && (
          <div className={check.feasible ? 'result ok' : 'result bad'} role="status">
            {check.feasible ? (
              <>
                <strong>Possible.</strong> Ends {formatDateTime(check.endAt)}; driving before the visit: {check.travelMinutesBefore} min.
              </>
            ) : (
              <>
                <strong>Not possible:</strong>
                <ul>{check.violations.map((v) => <li key={v.type + v.message}>{v.message}</li>)}</ul>
              </>
            )}
            {check.warnings.length > 0 && (
              <ul className="warnings">{check.warnings.map((w) => <li key={w}>Warning: {w}</li>)}</ul>
            )}
          </div>
        )}

        {violations.length > 0 && (
          <div className="result bad" role="alert">
            <strong>The server rejected the assignment:</strong>
            <ul>{violations.map((v) => <li key={v.type + v.message}>{v.message}</li>)}</ul>
          </div>
        )}
        {error && violations.length === 0 && <p className="error" role="alert">{error}</p>}

        <div className="actions">
          <button type="button" className="secondary" disabled={busy || !ready} onClick={() => void runCheck()}>Check</button>
          <button type="button" disabled={busy || !ready} onClick={() => void assign()}>{scheduled ? 'Reassign' : 'Assign'}</button>
          {scheduled && <button type="button" className="link" disabled={busy} onClick={() => void unassign()}>Unassign</button>}
        </div>
      </div>
    </section>
  )
}
