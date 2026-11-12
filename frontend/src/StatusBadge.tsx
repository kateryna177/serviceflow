import type { RequestStatus } from './api'
import { STATUS_LABEL } from './format'

/** Status is shown as text and colour, so it never relies on colour alone. */
export function StatusBadge({ status }: { status: RequestStatus }) {
  return <span className={`badge badge-${status}`}>{STATUS_LABEL[status]}</span>
}
