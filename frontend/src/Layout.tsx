import { useCallback, useEffect, useState } from 'react'
import { Link, Outlet } from 'react-router-dom'
import { api } from './api'
import { useAuth } from './auth'

/** The notification page tells the header to count again after messages were read. */
export const NOTIFICATIONS_CHANGED = 'sf:notifications-changed'
const POLL_MS = 30_000

/** Number of unread notifications of the signed-in user; refreshed every 30 seconds and on demand. */
function useUnreadCount(signedIn: boolean): number {
  const [count, setCount] = useState(0)
  const refresh = useCallback(() => {
    api.unreadNotifications().then((r) => setCount(r.count)).catch(() => undefined)
  }, [])
  useEffect(() => {
    if (!signedIn) {
      setCount(0)
      return
    }
    refresh()
    const timer = window.setInterval(refresh, POLL_MS)
    window.addEventListener(NOTIFICATIONS_CHANGED, refresh)
    return () => {
      window.clearInterval(timer)
      window.removeEventListener(NOTIFICATIONS_CHANGED, refresh)
    }
  }, [signedIn, refresh])
  return count
}

export function Layout() {
  const { user, logout } = useAuth()
  const unread = useUnreadCount(user !== null)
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
          {(user?.role === 'ADMIN' || user?.role === 'DISPATCHER') && <Link to="/kpi">KPI</Link>}
          {user?.role === 'TECHNICIAN' && <Link to="/my-day">My day</Link>}
          {(user?.role === 'ADMIN' || user?.role === 'DISPATCHER' || user?.role === 'TECHNICIAN') && <Link to="/spare-parts">Spare parts</Link>}
          {user?.role === 'ADMIN' && <Link to="/admin/users">Users</Link>}
          {user?.role === 'ADMIN' && <Link to="/admin/catalog">Catalog</Link>}
          {(user?.role === 'ADMIN' || user?.role === 'DISPATCHER') && <Link to="/technicians">Technicians</Link>}
        </nav>
        <div className="spacer" />
        {user ? (
          <>
            <Link to="/notifications" className="bell" aria-label={`Notifications, ${unread} unread`}>
              Notifications{unread > 0 && <span className="count">{unread}</span>}
            </Link>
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
