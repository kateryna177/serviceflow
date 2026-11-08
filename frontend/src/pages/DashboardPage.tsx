import { Link } from 'react-router-dom'
import { useAuth } from '../auth'
import type { Role } from '../api'

const ROLE_LABEL: Record<Role, string> = {
  CUSTOMER: 'Customer',
  DISPATCHER: 'Dispatcher',
  TECHNICIAN: 'Technician',
  ADMIN: 'Administrator',
}

/** Placeholder home screen: it proves that authentication and roles work end to end. */
export function DashboardPage() {
  const { user } = useAuth()
  if (!user) return null
  return (
    <section className="card">
      <h1>Welcome, {user.fullName}</h1>
      <p className="muted">Signed in as {user.email} · role: {ROLE_LABEL[user.role]}</p>
      {user.role === 'ADMIN' ? (
        <p><Link to="/admin/users">Manage users</Link></p>
      ) : (
        <p>Your workspace will grow here as the system modules are added.</p>
      )}
    </section>
  )
}
