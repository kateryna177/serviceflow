import { useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, type Technician, type User } from '../api'

// Centre of Šiauliai, used as a convenient default for the demo data.
const DEFAULT_LAT = 55.9349
const DEFAULT_LON = 23.3137

/** Dispatcher and administrator: list of technicians and creation of technician profiles. */
export function TechniciansPage() {
  const [technicians, setTechnicians] = useState<Technician[]>([])
  const [candidates, setCandidates] = useState<User[]>([])
  const [userId, setUserId] = useState<number | ''>('')
  const [lat, setLat] = useState(DEFAULT_LAT)
  const [lon, setLon] = useState(DEFAULT_LON)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function load() {
    try {
      const [t, c] = await Promise.all([api.listTechnicians(), api.listTechnicianCandidates()])
      setTechnicians(t)
      setCandidates(c)
      setUserId(c.length > 0 ? c[0].id : '')
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  useEffect(() => {
    void load()
  }, [])

  async function onCreate(e: FormEvent) {
    e.preventDefault()
    if (userId === '') return
    setBusy(true)
    setError(null)
    try {
      await api.createTechnician(userId, lat, lon)
      await load()
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <section className="card">
        <h1>Technicians</h1>
        {error && <p className="error" role="alert">{error}</p>}
        <div className="table-wrap">
          <table>
            <thead>
              <tr><th>Name</th><th>Email</th><th>Skills</th><th>Working days</th><th>Active</th><th /></tr>
            </thead>
            <tbody>
              {technicians.map((t) => (
                <tr key={t.userId}>
                  <td>{t.fullName}</td>
                  <td>{t.email}</td>
                  <td>{t.skills.map((s) => s.code).join(', ') || '—'}</td>
                  <td>{t.workingHours.length}</td>
                  <td>{t.active ? 'Yes' : 'No'}</td>
                  <td><Link to={`/technicians/${t.userId}`}>Open</Link></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {technicians.length === 0 && <p className="muted">No technician profiles yet.</p>}
      </section>

      <section className="card narrow">
        <h2>Create a technician profile</h2>
        {candidates.length === 0 ? (
          <p className="muted">
            Every technician account already has a profile. An administrator can add a new technician account on
            the Users page.
          </p>
        ) : (
          <form onSubmit={onCreate}>
            <label>
              Technician account
              <select value={userId} onChange={(e) => setUserId(Number(e.target.value))}>
                {candidates.map((c) => (
                  <option key={c.id} value={c.id}>{c.fullName} ({c.email})</option>
                ))}
              </select>
            </label>
            <div className="grid2">
              <label>
                Home latitude
                <input type="number" step="any" value={lat} onChange={(e) => setLat(Number(e.target.value))} required />
              </label>
              <label>
                Home longitude
                <input type="number" step="any" value={lon} onChange={(e) => setLon(Number(e.target.value))} required />
              </label>
            </div>
            <p className="hint">The home point is where the technician's route starts each day.</p>
            <button type="submit" disabled={busy}>Create profile</button>
          </form>
        )}
      </section>
    </>
  )
}
