import type { RequestStatus, Urgency } from './api'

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
