import { useEffect, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, errorMessage, type ServiceRequest } from '../api'
import { useAuth } from '../auth'
import { AssignPanel } from '../AssignPanel'
import { ASSIGNABLE, CANCELLABLE, formatDateTime, URGENCY_LABEL, WORK_STATUS_LABEL } from '../format'
import { StatusBadge } from '../StatusBadge'

/** One request with its status history. Customers see only their own; staff see any. */
export function RequestDetailPage() {
  const { id } = useParams()
  const requestId = Number(id)
  const { user } = useAuth()
  const [request, setRequest] = useState<ServiceRequest | null>(null)
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api.getRequest(requestId).then(setRequest).catch((e) => setError(errorMessage(e)))
  }, [requestId])

  async function onCancel(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      setRequest(await api.cancelRequest(requestId, reason))
      setReason('')
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  if (!request) return <p className="muted center">{error ?? 'Loading…'}</p>

  const backTo = user?.role === 'CUSTOMER' ? '/my-requests' : '/requests'
  const isStaff = user?.role === 'ADMIN' || user?.role === 'DISPATCHER'

  return (
    <>
      <section className="card">
        <p><Link to={backTo}>← Back to the list</Link></p>
        <div className="actions spread">
          <h1>Request #{request.id}</h1>
          <StatusBadge status={request.status} />
        </div>
        <dl className="facts">
          <dt>Service</dt><dd>{request.serviceTypeName}</dd>
          {request.customerName && (<><dt>Customer</dt><dd>{request.customerName}</dd></>)}
          <dt>Address</dt><dd>{request.addressLine}, {request.city}</dd>
          <dt>Urgency</dt><dd>{URGENCY_LABEL[request.urgency]} (priority weight {request.priorityWeight})</dd>
          <dt>Created</dt><dd>{formatDateTime(request.createdAt)}</dd>
          <dt>Answer due by</dt><dd>{formatDateTime(request.slaDeadline)}</dd>
          {request.preferredFrom && (<><dt>Preferred from</dt><dd>{formatDateTime(request.preferredFrom)}</dd></>)}
          {request.preferredTo && (<><dt>Preferred until</dt><dd>{formatDateTime(request.preferredTo)}</dd></>)}
          {request.appointment && (
            <>
              <dt>Visit</dt>
              <dd>
                {formatDateTime(request.appointment.startAt)} – {formatDateTime(request.appointment.endAt)}
                {request.appointment.locked ? ' (fixed by the dispatcher)' : ''}
              </dd>
              <dt>Technician</dt><dd>{request.appointment.technicianName ?? '—'}</dd>
            </>
          )}
          {request.description && (<><dt>Description</dt><dd>{request.description}</dd></>)}
          {request.cancelReason && (<><dt>Cancellation reason</dt><dd>{request.cancelReason}</dd></>)}
        </dl>
        {error && <p className="error" role="alert">{error}</p>}
      </section>

      {isStaff && ASSIGNABLE.includes(request.status) && <AssignPanel request={request} onChanged={setRequest} />}

      {request.workOrder && (
        <section className="card narrow">
          <div className="actions spread">
            <h2>Work order #{request.workOrder.id}</h2>
            <span className={`badge badge-${request.workOrder.status}`}>{WORK_STATUS_LABEL[request.workOrder.status]}</span>
          </div>
          <dl className="facts">
            {request.workOrder.startedAt && (<><dt>Started</dt><dd>{formatDateTime(request.workOrder.startedAt)}</dd></>)}
            {request.workOrder.completedAt && (<><dt>Completed</dt><dd>{formatDateTime(request.workOrder.completedAt)}</dd></>)}
            {request.workOrder.workSummary && (<><dt>Work done</dt><dd>{request.workOrder.workSummary}</dd></>)}
            {request.workOrder.parts.length > 0 && (
              <>
                <dt>Parts used</dt>
                <dd>{request.workOrder.parts.map((p) => `${p.sku} · ${p.name} × ${p.quantity}`).join('; ')}</dd>
              </>
            )}
          </dl>
        </section>
      )}

      <section className="card narrow">
        <h2>History</h2>
        <ol className="timeline">
          {request.history.map((h, i) => (
            <li key={i}>
              <strong>{h.from ? `${h.from} → ${h.to}` : h.to}</strong>
              <span className="muted"> · {formatDateTime(h.changedAt)}</span>
              {h.comment && <div className="hint">{h.comment}</div>}
            </li>
          ))}
        </ol>
      </section>

      {CANCELLABLE.includes(request.status) && (
        <section className="card narrow">
          <h2>Cancel this request</h2>
          <form onSubmit={onCancel}>
            <label>
              Reason (optional)
              <input value={reason} maxLength={300} onChange={(e) => setReason(e.target.value)} />
            </label>
            <button type="submit" disabled={busy}>Cancel request</button>
          </form>
        </section>
      )}
    </>
  )
}
