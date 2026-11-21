import { Link, Outlet } from 'react-router-dom'
import { useAuth } from './auth'

export function Layout() {
  const { user, logout } = useAuth()
  return (
    <>
      <header className="topbar">
        <Link to="/" className="brand">ServiceFlow</Link>
        <nav>
          {user?.role === 'CUSTOMER' && <Link to="/my-requests">My requests</Link>}
          {user?.role === 'CUSTOMER' && <Link to="/requests/new">New request</Link>}
          {(user?.role === 'ADMIN' || user?.role === 'DISPATCHER') && <Link to="/requests">Requests</Link>}
          {(user?.role === 'ADMIN' || user?.role === 'DISPATCHER') && <Link to="/schedule">Schedule</Link>}
          {(user?.role === 'ADMIN' || user?.role === 'DISPATCHER') && <Link to="/planning">Auto planning</Link>}
          {user?.role === 'TECHNICIAN' && <Link to="/my-day">My day</Link>}
          {(user?.role === 'ADMIN' || user?.role === 'DISPATCHER' || user?.role === 'TECHNICIAN') && <Link to="/spare-parts">Spare parts</Link>}
          {user?.role === 'ADMIN' && <Link to="/admin/users">Users</Link>}
          {user?.role === 'ADMIN' && <Link to="/admin/catalog">Catalog</Link>}
          {(user?.role === 'ADMIN' || user?.role === 'DISPATCHER') && <Link to="/technicians">Technicians</Link>}
        </nav>
        <div className="spacer" />
        {user ? (
          <>
            <span className="who">{user.fullName}</span>
            <button className="link" onClick={logout}>Sign out</button>
          </>
        ) : (
          <>
            <Link to="/login">Sign in</Link>
            <Link to="/register">Create account</Link>
          </>
        )}
      </header>
      <main className="page">
        <Outlet />
      </main>
    </>
  )
}
