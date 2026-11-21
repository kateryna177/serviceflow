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
      {user.role === 'ADMIN' && (
        <p><Link to="/requests">Requests</Link> · <Link to="/schedule">Schedule</Link> · <Link to="/admin/users">Users</Link> · <Link to="/admin/catalog">Service catalog</Link> · <Link to="/technicians">Technicians</Link> · <Link to="/spare-parts">Spare parts</Link></p>
      )}
      {user.role === 'DISPATCHER' && <p><Link to="/requests">Requests</Link> · <Link to="/schedule">Schedule</Link> · <Link to="/technicians">Technicians</Link> · <Link to="/spare-parts">Spare parts</Link></p>}
      {user.role === 'CUSTOMER' && <p><Link to="/requests/new">Create a service request</Link> · <Link to="/my-requests">My requests</Link></p>}
      {user.role === 'TECHNICIAN' && (
        <p><Link to="/my-day">My day</Link> · <Link to="/spare-parts">Spare parts</Link></p>
      )}
    </section>
  )
}
