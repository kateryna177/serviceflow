import type { RequestStatus, Urgency, WorkOrderStatus } from './api'

export const formatDateTime = (iso: string) =>
  new Date(iso).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })

export const STATUS_LABEL: Record<RequestStatus, string> = {
  NEW: 'New',
  UNSCHEDULED: 'Waiting for a slot',
  SCHEDULED: 'Scheduled',
  IN_PROGRESS: 'In progress',
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
}

export const URGENCY_LABEL: Record<Urgency, string> = {
  NORMAL: 'Normal',
  URGENT: 'Urgent',
  EMERGENCY: 'Emergency',
}

/** Requests in these statuses can still be cancelled (matches the life cycle on the server). */
export const CANCELLABLE: RequestStatus[] = ['NEW', 'UNSCHEDULED', 'SCHEDULED']

/** Requests in these statuses can be given to a technician (or moved to another one). */
export const ASSIGNABLE: RequestStatus[] = ['NEW', 'UNSCHEDULED', 'SCHEDULED']

const pad = (n: number) => String(n).padStart(2, '0')

/** An ISO instant as the value of a datetime-local input (browser time zone). */
export const toLocalInput = (iso: string) => {
  const d = new Date(iso)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

export const formatTime = (iso: string) =>
  new Date(iso).toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' })

export const WORK_STATUS_LABEL: Record<WorkOrderStatus, string> = {
  NEW: 'New',
  ASSIGNED: 'Assigned',
  IN_PROGRESS: 'In progress',
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
}

/** Today in the browser's time zone as YYYY-MM-DD (the format of the date inputs and the API). */
export const todayIso = () => new Date().toLocaleDateString('en-CA')

/** Moves a YYYY-MM-DD date by a number of days without touching time zones. */
export function shiftDay(iso: string, days: number): string {
  const [y, m, d] = iso.split('-').map(Number)
  const shifted = new Date(Date.UTC(y, m - 1, d + days))
  return shifted.toISOString().slice(0, 10)
}
