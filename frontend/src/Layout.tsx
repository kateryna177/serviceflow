import { Link, Outlet } from 'react-router-dom'
import { useAuth } from './auth'

export function Layout() {
  const { user, logout } = useAuth()
  return (
    <>
      <header className="topbar">
        <Link to="/" className="brand">ServiceFlow</Link>
        <nav>
          {user?.role === 'ADMIN' && <Link to="/admin/users">Users</Link>}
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
