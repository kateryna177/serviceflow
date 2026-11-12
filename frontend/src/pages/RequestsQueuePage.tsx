import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, type RequestStatus, type ServiceRequest } from '../api'
import { formatDateTime, STATUS_LABEL, URGENCY_LABEL } from '../format'
import { StatusBadge } from '../StatusBadge'

type Filter = 'OPEN' | 'ALL' | RequestStatus

const OPEN: RequestStatus[] = ['NEW', 'UNSCHEDULED', 'SCHEDULED', 'IN_PROGRESS']

const toStatuses = (f: Filter): RequestStatus[] => (f === 'ALL' ? [] : f === 'OPEN' ? OPEN : [f])

/** Dispatcher and administrator: all requests, most important first. */
export function RequestsQueuePage() {
  const [filter, setFilter] = useState<Filter>('OPEN')
  const [requests, setRequests] = useState<ServiceRequest[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api.listRequests(toStatuses(filter)).then((r) => { setError(null); setRequests(r) }).catch((e) => setError(errorMessage(e)))
  }, [filter])

  return (
    <section className="card">
      <div className="actions spread">
        <h1>Request queue</h1>
        <label className="inline">
          Show
          <select value={filter} onChange={(e) => { setRequests(null); setFilter(e.target.value as Filter) }}>
            <option value="OPEN">Open requests</option>
            <option value="ALL">All requests</option>
            {(Object.keys(STATUS_LABEL) as RequestStatus[]).map((s) => (
              <option key={s} value={s}>{STATUS_LABEL[s]}</option>
            ))}
          </select>
        </label>
      </div>
      <p className="hint">Sorted by priority weight, then by the earliest SLA deadline.</p>
      {error && <p className="error" role="alert">{error}</p>}
      {requests === null && !error && <p className="muted">Loading…</p>}
      {requests !== null && requests.length === 0 && <p className="muted">No requests match this filter.</p>}
      {requests !== null && requests.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr><th>#</th><th>Weight</th><th>Customer</th><th>Service</th><th>Urgency</th><th>Status</th><th>SLA deadline</th><th /></tr>
            </thead>
            <tbody>
              {requests.map((r) => (
                <tr key={r.id}>
                  <td>{r.id}</td>
                  <td>{r.priorityWeight}</td>
                  <td>{r.customerName ?? '—'}</td>
                  <td>{r.serviceTypeName}</td>
                  <td>{URGENCY_LABEL[r.urgency]}</td>
                  <td><StatusBadge status={r.status} /></td>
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
