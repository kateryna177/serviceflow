import { useEffect, useState, type FormEvent } from 'react'
import { api, errorMessage, type ServiceType, type ServiceTypePayload, type Skill } from '../api'

const EMPTY: ServiceTypePayload = {
  code: '',
  name: '',
  description: '',
  defaultDurationMin: 60,
  basePriority: 3,
  slaHours: 48,
  active: true,
  skillIds: [],
}

/** Administrator: service catalog (what customers can order) and the skills it requires. */
export function CatalogPage() {
  const [types, setTypes] = useState<ServiceType[]>([])
  const [skills, setSkills] = useState<Skill[]>([])
  const [editingId, setEditingId] = useState<number | null>(null)
  const [form, setForm] = useState<ServiceTypePayload>(EMPTY)
  const [newSkill, setNewSkill] = useState({ code: '', name: '' })
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function load() {
    try {
      const [t, s] = await Promise.all([api.listAllServiceTypes(), api.listSkills()])
      setTypes(t)
      setSkills(s)
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  useEffect(() => {
    void load()
  }, [])

  function startEdit(t: ServiceType) {
    setEditingId(t.id)
    setForm({
      code: t.code,
      name: t.name,
      description: t.description ?? '',
      defaultDurationMin: t.defaultDurationMin,
      basePriority: t.basePriority,
      slaHours: t.slaHours,
      active: t.active,
      skillIds: t.skills.map((s) => s.id),
    })
    setError(null)
  }

  function resetForm() {
    setEditingId(null)
    setForm(EMPTY)
    setError(null)
  }

  function toggleSkill(id: number) {
    setForm({
      ...form,
      skillIds: form.skillIds.includes(id) ? form.skillIds.filter((x) => x !== id) : [...form.skillIds, id],
    })
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      if (editingId === null) await api.createServiceType(form)
      else await api.updateServiceType(editingId, form)
      resetForm()
      await load()
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  async function onAddSkill(e: FormEvent) {
    e.preventDefault()
    setError(null)
    try {
      await api.createSkill(newSkill.code, newSkill.name)
      setNewSkill({ code: '', name: '' })
      await load()
    } catch (err) {
      setError(errorMessage(err))
    }
  }

  return (
    <>
      <section className="card">
        <h1>Service catalog</h1>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Code</th><th>Name</th><th>Duration</th><th>Priority</th><th>SLA</th><th>Skills</th><th>Active</th><th />
              </tr>
            </thead>
            <tbody>
              {types.map((t) => (
                <tr key={t.id}>
                  <td>{t.code}</td>
                  <td>{t.name}</td>
                  <td>{t.defaultDurationMin} min</td>
                  <td>{t.basePriority}</td>
                  <td>{t.slaHours} h</td>
                  <td>{t.skills.map((s) => s.code).join(', ') || '—'}</td>
                  <td>{t.active ? 'Yes' : 'No'}</td>
                  <td><button className="link" onClick={() => startEdit(t)}>Edit</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section className="card narrow">
        <h2>{editingId === null ? 'Add a service' : 'Edit service'}</h2>
        <form onSubmit={onSubmit}>
          <label>
            Code
            <input value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase() })} required />
            <span className="hint">Uppercase letters, digits and underscore, e.g. AC_REPAIR</span>
          </label>
          <label>
            Name
            <input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required />
          </label>
          <label>
            Description
            <input value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
          </label>
          <div className="grid3">
            <label>
              Duration (min)
              <input type="number" min={5} max={1440} value={form.defaultDurationMin}
                onChange={(e) => setForm({ ...form, defaultDurationMin: Number(e.target.value) })} required />
            </label>
            <label>
              Base priority (1-5)
              <input type="number" min={1} max={5} value={form.basePriority}
                onChange={(e) => setForm({ ...form, basePriority: Number(e.target.value) })} required />
            </label>
            <label>
              SLA (hours)
              <input type="number" min={1} max={2000} value={form.slaHours}
                onChange={(e) => setForm({ ...form, slaHours: Number(e.target.value) })} required />
            </label>
          </div>
          <fieldset>
            <legend>Required skills</legend>
            <div className="checks">
              {skills.map((s) => (
                <label key={s.id} className="check">
                  <input type="checkbox" checked={form.skillIds.includes(s.id)} onChange={() => toggleSkill(s.id)} />
                  {s.name} <span className="hint">({s.code})</span>
                </label>
              ))}
            </div>
          </fieldset>
          <label className="check">
            <input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} />
            Available to customers
          </label>
          {error && <p className="error" role="alert">{error}</p>}
          <div className="actions">
            <button type="submit" disabled={busy}>{editingId === null ? 'Add service' : 'Save changes'}</button>
            {editingId !== null && <button type="button" className="link" onClick={resetForm}>Cancel</button>}
          </div>
        </form>
      </section>

      <section className="card narrow">
        <h2>Add a skill</h2>
        <form onSubmit={onAddSkill}>
          <label>
            Code
            <input value={newSkill.code} onChange={(e) => setNewSkill({ ...newSkill, code: e.target.value.toUpperCase() })} required />
          </label>
          <label>
            Name
            <input value={newSkill.name} onChange={(e) => setNewSkill({ ...newSkill, name: e.target.value })} required />
          </label>
          <button type="submit">Add skill</button>
        </form>
      </section>
    </>
  )
}
