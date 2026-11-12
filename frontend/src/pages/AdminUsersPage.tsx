import { useEffect, useState, type FormEvent } from 'react'
import { api, ApiError, type CreateStaffPayload, type User } from '../api'

type StaffRole = CreateStaffPayload['role']
const STAFF_ROLES: StaffRole[] = ['DISPATCHER', 'TECHNICIAN', 'ADMIN']

export function AdminUsersPage() {
  const [users, setUsers] = useState<User[]>([])
  const [loadError, setLoadError] = useState<string | null>(null)
  const [form, setForm] = useState({ fullName: '', email: '', password: '', role: 'DISPATCHER' as StaffRole })
  const [formError, setFormError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const reload = () =>
    api.listUsers().then(setUsers).catch((e) => setLoadError(e instanceof ApiError ? e.message : 'Failed to load users'))

  useEffect(() => {
    void reload()
  }, [])

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setFormError(null)
    try {
      await api.createStaffUser(form)
      setForm({ fullName: '', email: '', password: '', role: form.role })
      await reload()
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Something went wrong')
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <section className="card">
        <h1>Users</h1>
        {loadError && <p className="error">{loadError}</p>}
        <div className="table-wrap">
          <table>
            <thead>
              <tr><th>Name</th><th>Email</th><th>Role</th><th>Active</th></tr>
            </thead>
            <tbody>
              {users.map((u) => (
                <tr key={u.id}>
                  <td>{u.fullName}</td>
                  <td>{u.email}</td>
                  <td>{u.role}</td>
                  <td>{u.enabled ? 'Yes' : 'No'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section className="card narrow">
        <h2>Add a staff member</h2>
        <form onSubmit={onSubmit}>
          <label>
            Full name
            <input value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} required />
          </label>
          <label>
            Email
            <input type="email" value={form.email} autoComplete="off" onChange={(e) => setForm({ ...form, email: e.target.value })} required />
          </label>
          <label>
            Temporary password
            <input type="password" value={form.password} autoComplete="new-password" minLength={8} maxLength={72} onChange={(e) => setForm({ ...form, password: e.target.value })} required />
          </label>
          <label>
            Role
            <select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value as StaffRole })}>
              {STAFF_ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
            </select>
          </label>
          {formError && <p className="error" role="alert">{formError}</p>}
          <button type="submit" disabled={busy}>{busy ? 'Adding…' : 'Add user'}</button>
        </form>
      </section>
    </>
  )
}
