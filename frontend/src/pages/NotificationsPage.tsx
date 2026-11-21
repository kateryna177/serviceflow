import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, type AppNotification } from '../api'
import { NOTIFICATIONS_CHANGED } from '../Layout'
import { formatDateTime } from '../format'

/** The messages of the signed-in user: visits that were planned, moved or cancelled. */
export function NotificationsPage() {
  const [messages, setMessages] = useState<AppNotification[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    api.listNotifications().then(setMessages).catch((e) => setError(errorMessage(e)))
  }, [])
  useEffect(load, [load])

  async function open(message: AppNotification) {
    if (message.readAt) return
    try {
      const updated = await api.markNotificationRead(message.id)
      setMessages((current) => current?.map((m) => (m.id === updated.id ? updated : m)) ?? null)
      window.dispatchEvent(new Event(NOTIFICATIONS_CHANGED))
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  async function readAll() {
    try {
      await api.markAllNotificationsRead()
      load()
      window.dispatchEvent(new Event(NOTIFICATIONS_CHANGED))
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  const unread = messages?.filter((m) => !m.readAt).length ?? 0

  return (
    <section className="card stack">
      <div className="actions spread">
        <h1>Notifications</h1>
        <button type="button" className="secondary" disabled={unread === 0} onClick={() => void readAll()}>
          Mark all as read
        </button>
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      {messages === null && !error && <p className="muted">Loading…</p>}
      {messages?.length === 0 && <p className="muted">You have no notifications yet.</p>}
      {messages && messages.length > 0 && (
        <ul className="messages">
          {messages.map((m) => (
            <li key={m.id} className={m.readAt ? 'message' : 'message unread'}>
              <h3>{m.subject}</h3>
              <p>{m.body}</p>
              <div className="meta hint">
                <span>{formatDateTime(m.createdAt)}</span>
                {m.requestId !== null && <Link to={`/requests/${m.requestId}`} onClick={() => void open(m)}>Open request #{m.requestId}</Link>}
                {!m.readAt && <button type="button" className="link" onClick={() => void open(m)}>Mark as read</button>}
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
