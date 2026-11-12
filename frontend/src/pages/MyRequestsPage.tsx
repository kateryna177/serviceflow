import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, type ServiceRequest } from '../api'
import { formatDateTime, URGENCY_LABEL } from '../format'
import { StatusBadge } from '../StatusBadge'

/** Customer: the list of their own requests. */
export function MyRequestsPage() {
  const [requests, setRequests] = useState<ServiceRequest[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api.listMyRequests().then(setRequests).catch((e) => setError(errorMessage(e)))
  }, [])

  return (
    <section className="card">
      <div className="actions spread">
        <h1>My requests</h1>
        <Link to="/requests/new" className="button">New request</Link>
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      {requests === null && !error && <p className="muted">Loading…</p>}
      {requests !== null && requests.length === 0 && (
        <p className="muted">You have no requests yet. Create the first one.</p>
      )}
      {requests !== null && requests.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr><th>#</th><th>Service</th><th>Status</th><th>Urgency</th><th>Created</th><th>Answer due</th><th /></tr>
            </thead>
            <tbody>
              {requests.map((r) => (
                <tr key={r.id}>
                  <td>{r.id}</td>
                  <td>{r.serviceTypeName}</td>
                  <td><StatusBadge status={r.status} /></td>
                  <td>{URGENCY_LABEL[r.urgency]}</td>
                  <td>{formatDateTime(r.createdAt)}</td>
                  <td>{formatDateTime(r.slaDeadline)}</td>
                  <td><Link to={`/requests/${r.id}`}>Open</Link></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
