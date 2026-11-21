import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, type MyVisit, type SparePart } from '../api'
import { formatDateTime, formatTime, shiftDay, todayIso, URGENCY_LABEL, WORK_STATUS_LABEL } from '../format'

/** Technician: the jobs of one day, in the order of the route, with start and complete actions. */
export function MyDayPage() {
  const [date, setDate] = useState(todayIso)
  const [visits, setVisits] = useState<MyVisit[] | null>(null)
  const [parts, setParts] = useState<SparePart[]>([])
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    api.myWork(date)
      .then((list) => { setError(null); setVisits(list) })
      .catch((e) => setError(errorMessage(e)))
  }, [date])

  useEffect(() => { load() }, [load])
  useEffect(() => { api.listSpareParts().then(setParts).catch(() => setParts([])) }, [])

  /** A job was started or completed: replace it in the list and refresh the stock levels. */
  function onChanged(updated: MyVisit) {
    setVisits((list) => (list ?? []).map((v) => (v.workOrderId === updated.workOrderId ? updated : v)))
    api.listSpareParts().then(setParts).catch(() => undefined)
  }

  const isToday = date === todayIso()

  return (
    <>
      <section className="card">
        <div className="actions spread">
          <h1>My day</h1>
          <div className="actions">
            <button type="button" className="secondary" aria-label="Previous day" onClick={() => { setVisits(null); setDate(shiftDay(date, -1)) }}>←</button>
            <input type="date" aria-label="Day" value={date} onChange={(e) => { if (e.target.value) { setVisits(null); setDate(e.target.value) } }} />
            <button type="button" className="secondary" aria-label="Next day" onClick={() => { setVisits(null); setDate(shiftDay(date, 1)) }}>→</button>
            {!isToday && <button type="button" className="secondary" onClick={() => { setVisits(null); setDate(todayIso()) }}>Today</button>}
          </div>
        </div>
        {error && <p className="error" role="alert">{error}</p>}
        {visits === null && !error && <p className="muted">Loading…</p>}
        {visits !== null && visits.length === 0 && <p className="muted">No visits on this day.</p>}
      </section>

      {(visits ?? []).map((v) => (
        <VisitCard key={v.workOrderId} visit={v} parts={parts} onChanged={onChanged} />
      ))}
    </>
  )
}

interface PartLine { key: number; sparePartId: string; quantity: string }

function VisitCard({ visit, parts, onChanged }: { visit: MyVisit; parts: SparePart[]; onChanged: (v: MyVisit) => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [completing, setCompleting] = useState(false)
  const [summary, setSummary] = useState('')
  const [lines, setLines] = useState<PartLine[]>([])

  const mapsUrl = `https://www.google.com/maps/dir/?api=1&destination=${visit.latitude},${visit.longitude}`
  const finished = visit.status === 'COMPLETED'
  const cardClass = ['card', 'visit', visit.urgency === 'URGENT' ? 'urgent' : '', visit.urgency === 'EMERGENCY' ? 'emergency' : '', finished ? 'done' : '']
    .filter(Boolean).join(' ')

  async function onStart() {
    setBusy(true)
    setError(null)
    try {
      onChanged(await api.startWork(visit.workOrderId))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  async function onComplete(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const used = lines
        .filter((l) => l.sparePartId !== '' && Number(l.quantity) > 0)
        .map((l) => ({ sparePartId: Number(l.sparePartId), quantity: Number(l.quantity) }))
      onChanged(await api.completeWork(visit.workOrderId, { workSummary: summary, parts: used }))
      setCompleting(false)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  const addLine = () => setLines((l) => [...l, { key: Date.now() + l.length, sparePartId: '', quantity: '1' }])
  const patchLine = (key: number, patch: Partial<PartLine>) =>
    setLines((l) => l.map((x) => (x.key === key ? { ...x, ...patch } : x)))
  const removeLine = (key: number) => setLines((l) => l.filter((x) => x.key !== key))

  return (
    <section className={cardClass}>
      <div className="visit-head">
        <span className="visit-time">{formatTime(visit.startAt)}–{formatTime(visit.endAt)}</span>
        <span className={`badge badge-${visit.status}`}>{WORK_STATUS_LABEL[visit.status]}</span>
      </div>
      <div>
        <strong>{visit.serviceTypeName}</strong>
        <span className="muted"> · request <Link to={`/requests/${visit.requestId}`}>#{visit.requestId}</Link></span>
        {visit.urgency !== 'NORMAL' && <span className="muted"> · {URGENCY_LABEL[visit.urgency]}</span>}
      </div>
      <dl className="facts">
        <dt>Customer</dt>
        <dd>
          {visit.customerName ?? '—'}
          {visit.customerPhone && <> · <a href={`tel:${visit.customerPhone}`}>{visit.customerPhone}</a></>}
        </dd>
        <dt>Address</dt><dd>{visit.addressLine}, {visit.city}</dd>
        <dt>Driving</dt><dd>{visit.travelMinutesBefore} min before the visit</dd>
        {visit.description && (<><dt>Problem</dt><dd>{visit.description}</dd></>)}
        {visit.startedAt && (<><dt>Started</dt><dd>{formatDateTime(visit.startedAt)}</dd></>)}
        {visit.completedAt && (<><dt>Completed</dt><dd>{formatDateTime(visit.completedAt)}</dd></>)}
        {visit.workSummary && (<><dt>Work done</dt><dd>{visit.workSummary}</dd></>)}
        {visit.parts.length > 0 && (
          <>
            <dt>Parts used</dt>
            <dd>{visit.parts.map((p) => `${p.name} × ${p.quantity}`).join(', ')}</dd>
          </>
        )}
      </dl>

      {error && <p className="error" role="alert">{error}</p>}

      {!finished && !completing && (
        <div className="actions">
          <a className="button secondary" href={mapsUrl} target="_blank" rel="noreferrer">Navigate</a>
          {visit.status === 'ASSIGNED' && (
            <button type="button" className="big" disabled={busy} onClick={onStart}>Start work</button>
          )}
          {visit.status === 'IN_PROGRESS' && (
            <button type="button" className="big" disabled={busy} onClick={() => { setError(null); setCompleting(true) }}>Complete work</button>
          )}
        </div>
      )}

      {completing && (
        <form onSubmit={onComplete}>
          <label>
            What was done
            <textarea
              required
              rows={4}
              maxLength={2000}
              value={summary}
              onChange={(e) => setSummary(e.target.value)}
              placeholder="For example: replaced the capacitor, checked the pressure, the unit works."
            />
          </label>

          <fieldset>
            <legend>Spare parts used</legend>
            {lines.length === 0 && <p className="muted">No parts yet.</p>}
            {lines.map((l) => (
              <div className="part-row" key={l.key}>
                <select
                  aria-label="Spare part"
                  required
                  value={l.sparePartId}
                  onChange={(e) => patchLine(l.key, { sparePartId: e.target.value })}
                >
                  <option value="">Choose a part…</option>
                  {parts.map((p) => (
                    <option key={p.id} value={p.id}>{p.sku} · {p.name} (in stock: {p.stockQty})</option>
                  ))}
                </select>
                <input
                  type="number"
                  aria-label="Quantity"
                  min={1}
                  max={1000}
                  value={l.quantity}
                  onChange={(e) => patchLine(l.key, { quantity: e.target.value })}
                />
                <button type="button" className="secondary" onClick={() => removeLine(l.key)}>Remove</button>
              </div>
            ))}
            <button type="button" className="secondary" onClick={addLine}>Add a part</button>
          </fieldset>

          <div className="actions">
            <button type="submit" disabled={busy || summary.trim() === ''}>Finish and write off parts</button>
            <button type="button" className="secondary" disabled={busy} onClick={() => { setCompleting(false); setError(null) }}>Back</button>
          </div>
        </form>
      )}
    </section>
  )
}
