import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, errorMessage, type ReplanReport, type Skill, type Technician } from '../api'

const WEEKDAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']
const LEVELS = [
  { value: 0, label: 'No' },
  { value: 1, label: 'Basic' },
  { value: 2, label: 'Confident' },
  { value: 3, label: 'Expert' },
]

interface DayState {
  on: boolean
  start: string
  end: string
}

const defaultDays = (): DayState[] =>
  WEEKDAYS.map((_, i) => ({ on: i < 5, start: '08:00', end: '17:00' }))

const formatInstant = (iso: string) => new Date(iso).toLocaleString()

/** Dispatcher and administrator: one technician's location, skills, weekly schedule and absences. */
export function TechnicianDetailPage() {
  const { id } = useParams()
  const technicianId = Number(id)

  const [tech, setTech] = useState<Technician | null>(null)
  const [allSkills, setAllSkills] = useState<Skill[]>([])
  const [location, setLocation] = useState({ lat: 0, lon: 0, active: true })
  const [levels, setLevels] = useState<Record<number, number>>({})
  const [days, setDays] = useState<DayState[]>(defaultDays())
  const [absence, setAbsence] = useState({ startsAt: '', endsAt: '', reason: '' })
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [replan, setReplan] = useState<ReplanReport | null>(null)

  // Copies server data into the editable form state.
  const apply = useCallback((t: Technician) => {
    setTech(t)
    setLocation({ lat: t.homeLatitude, lon: t.homeLongitude, active: t.active })
    const lv: Record<number, number> = {}
    t.skills.forEach((s) => { lv[s.skillId] = s.level })
    setLevels(lv)
    const next = defaultDays().map((d) => ({ ...d, on: false }))
    t.workingHours.forEach((w) => {
      next[w.weekday - 1] = { on: true, start: w.startTime.slice(0, 5), end: w.endTime.slice(0, 5) }
    })
    setDays(t.workingHours.length > 0 ? next : defaultDays())
  }, [])

  useEffect(() => {
    Promise.all([api.getTechnician(technicianId), api.listSkills()])
      .then(([t, s]) => {
        apply(t)
        setAllSkills(s)
      })
      .catch((e) => setError(errorMessage(e)))
  }, [technicianId, apply])

  async function run(action: () => Promise<Technician>, message: string) {
    setError(null)
    setNotice(null)
    try {
      apply(await action())
      setNotice(message)
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  const saveLocation = (e: FormEvent) => {
    e.preventDefault()
    void run(() => api.updateTechnician(technicianId, location.lat, location.lon, location.active), 'Profile saved')
  }

  const saveSkills = () =>
    run(
      () =>
        api.setTechnicianSkills(
          technicianId,
          Object.entries(levels)
            .filter(([, level]) => level > 0)
            .map(([skillId, level]) => ({ skillId: Number(skillId), level })),
        ),
      'Skills saved',
    )

  const saveHours = () =>
    run(
      () =>
        api.setTechnicianWorkingHours(
          technicianId,
          days
            .map((d, i) => ({ weekday: i + 1, startTime: d.start, endTime: d.end, on: d.on }))
            .filter((d) => d.on)
            .map(({ weekday, startTime, endTime }) => ({ weekday, startTime, endTime })),
        ),
      'Working hours saved',
    )

  // Adding an absence also re-plans the visits it breaks; the answer says what changed.
  const addAbsence = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setNotice(null)
    setReplan(null)
    try {
      const result = await api.addTechnicianAbsence(
        technicianId,
        new Date(absence.startsAt).toISOString(),
        new Date(absence.endsAt).toISOString(),
        absence.reason,
      )
      apply(result.technician)
      setReplan(result.replan)
      setAbsence({ startsAt: '', endsAt: '', reason: '' })
      setNotice('Absence added')
    } catch (err) {
      setError(errorMessage(err))
    }
  }

  if (!tech) return <p className="muted center">{error ?? 'Loading…'}</p>

  return (
    <>
      <section className="card">
        <p><Link to="/technicians">← All technicians</Link></p>
        <h1>{tech.fullName}</h1>
        <p className="muted">{tech.email}</p>
        {error && <p className="error" role="alert">{error}</p>}
        {notice && <p className="notice" role="status">{notice}</p>}
      </section>

      {replan && (replan.releasedRequestIds.length > 0 || replan.needsAttention.length > 0) && (
        <section className="card stack">
          <h2>What the absence changed</h2>
          {replan.releasedRequestIds.length > 0 && replan.plan && (
            <>
              <p>
                {replan.releasedRequestIds.length} automatic {replan.releasedRequestIds.length === 1 ? 'visit was' : 'visits were'} released
                and planned again (plan #{replan.plan.runId}).
              </p>
              <ul className="plain">
                {replan.plan.placements.map((p) => (
                  <li key={p.requestId}>
                    <Link to={`/requests/${p.requestId}`}>Request #{p.requestId}</Link>: now {p.technicianName},{' '}
                    {formatInstant(p.startAt)}
                  </li>
                ))}
                {replan.plan.unplaced.map((u) => (
                  <li key={u.requestId}>
                    <Link to={`/requests/${u.requestId}`}>Request #{u.requestId}</Link>:{' '}
                    <span className="error">no slot found</span> — {u.message}
                  </li>
                ))}
              </ul>
            </>
          )}
          {replan.needsAttention.length > 0 && (
            <>
              <p className="error" role="alert">
                {replan.needsAttention.length} visit{replan.needsAttention.length === 1 ? '' : 's'} fixed by hand fall
                into the absence. The system does not move them; please reassign:
              </p>
              <ul className="plain">
                {replan.needsAttention.map((v) => (
                  <li key={v.requestId}>
                    <Link to={`/requests/${v.requestId}`}>Request #{v.requestId}</Link>, {formatInstant(v.startAt)}
                  </li>
                ))}
              </ul>
            </>
          )}
        </section>
      )}

      <section className="card narrow">
        <h2>Home point and status</h2>
        <form onSubmit={saveLocation}>
          <div className="grid2">
            <label>
              Latitude
              <input type="number" step="any" value={location.lat}
                onChange={(e) => setLocation({ ...location, lat: Number(e.target.value) })} required />
            </label>
            <label>
              Longitude
              <input type="number" step="any" value={location.lon}
                onChange={(e) => setLocation({ ...location, lon: Number(e.target.value) })} required />
            </label>
          </div>
          <label className="check">
            <input type="checkbox" checked={location.active}
              onChange={(e) => setLocation({ ...location, active: e.target.checked })} />
            Active (can be assigned to requests)
          </label>
          <button type="submit">Save</button>
        </form>
      </section>

      <section className="card narrow">
        <h2>Skills</h2>
        <div className="skill-rows">
          {allSkills.map((s) => (
            <label key={s.id} className="row">
              <span>{s.name} <span className="hint">({s.code})</span></span>
              <select value={levels[s.id] ?? 0} onChange={(e) => setLevels({ ...levels, [s.id]: Number(e.target.value) })}>
                {LEVELS.map((l) => <option key={l.value} value={l.value}>{l.label}</option>)}
              </select>
            </label>
          ))}
        </div>
        <button onClick={() => void saveSkills()}>Save skills</button>
      </section>

      <section className="card narrow">
        <h2>Weekly working hours</h2>
        <div className="skill-rows">
          {days.map((d, i) => (
            <div key={WEEKDAYS[i]} className="row">
              <label className="check">
                <input type="checkbox" checked={d.on}
                  onChange={(e) => setDays(days.map((x, j) => (j === i ? { ...x, on: e.target.checked } : x)))} />
                {WEEKDAYS[i]}
              </label>
              <span className="time-pair">
                <input type="time" value={d.start} disabled={!d.on} aria-label={`${WEEKDAYS[i]} start`}
                  onChange={(e) => setDays(days.map((x, j) => (j === i ? { ...x, start: e.target.value } : x)))} />
                <input type="time" value={d.end} disabled={!d.on} aria-label={`${WEEKDAYS[i]} end`}
                  onChange={(e) => setDays(days.map((x, j) => (j === i ? { ...x, end: e.target.value } : x)))} />
              </span>
            </div>
          ))}
        </div>
        <button onClick={() => void saveHours()}>Save working hours</button>
      </section>

      <section className="card narrow">
        <h2>Absences</h2>
        {tech.absences.length === 0 ? (
          <p className="muted">No absences recorded.</p>
        ) : (
          <ul className="plain">
            {tech.absences.map((a) => (
              <li key={a.id} className="row">
                <span>{formatInstant(a.startsAt)} → {formatInstant(a.endsAt)}{a.reason ? ` · ${a.reason}` : ''}</span>
                <button className="link" onClick={() => void run(() => api.deleteTechnicianAbsence(technicianId, a.id), 'Absence removed')}>
                  Remove
                </button>
              </li>
            ))}
          </ul>
        )}
        <form onSubmit={addAbsence}>
          <div className="grid2">
            <label>
              From
              <input type="datetime-local" value={absence.startsAt}
                onChange={(e) => setAbsence({ ...absence, startsAt: e.target.value })} required />
            </label>
            <label>
              To
              <input type="datetime-local" value={absence.endsAt}
                onChange={(e) => setAbsence({ ...absence, endsAt: e.target.value })} required />
            </label>
          </div>
          <label>
            Reason (optional)
            <input value={absence.reason} onChange={(e) => setAbsence({ ...absence, reason: e.target.value })} />
          </label>
          <button type="submit">Add absence</button>
        </form>
      </section>
    </>
  )
}
