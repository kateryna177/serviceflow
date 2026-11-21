export type Role = 'CUSTOMER' | 'DISPATCHER' | 'TECHNICIAN' | 'ADMIN'

export interface User {
  id: number
  email: string
  fullName: string
  phone: string | null
  role: Role
  enabled: boolean
}

export interface AuthResponse {
  token: string
  user: User
}

export interface RegisterPayload {
  email: string
  password: string
  fullName: string
  phone?: string
}

export interface CreateStaffPayload extends RegisterPayload {
  role: Exclude<Role, 'CUSTOMER'>
}

/**
 * The token lives in sessionStorage: it disappears when the tab closes and is never sent anywhere
 * except the API. Trade-off to discuss in the thesis: an httpOnly cookie would be safer against XSS
 * but would bring CSRF protection back into scope.
 */
const TOKEN_KEY = 'sf.token'
export const tokenStore = {
  get: () => sessionStorage.getItem(TOKEN_KEY),
  set: (token: string) => sessionStorage.setItem(TOKEN_KEY, token),
  clear: () => sessionStorage.removeItem(TOKEN_KEY),
}

export class ApiError extends Error {
  status: number
  fieldErrors: Record<string, string>
  violations: Violation[]

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}, violations: Violation[] = []) {
    super(message)
    this.status = status
    this.fieldErrors = fieldErrors
    this.violations = violations
  }
}

export interface Skill {
  id: number
  code: string
  name: string
}

export interface ServiceType {
  id: number
  code: string
  name: string
  description: string | null
  defaultDurationMin: number
  basePriority: number
  slaHours: number
  active: boolean
  skills: Skill[]
}

export interface ServiceTypePayload {
  code: string
  name: string
  description: string
  defaultDurationMin: number
  basePriority: number
  slaHours: number
  active: boolean
  skillIds: number[]
}

export interface TechnicianSkill {
  skillId: number
  code: string
  name: string
  level: number
}

export interface WorkingDay {
  weekday: number // 1 = Monday ... 7 = Sunday
  startTime: string // "HH:mm:ss" from the server, "HH:mm" is accepted back
  endTime: string
}

export interface Absence {
  id: number
  startsAt: string
  endsAt: string
  reason: string | null
}

export interface Technician {
  userId: number
  fullName: string
  email: string
  homeLatitude: number
  homeLongitude: number
  active: boolean
  skills: TechnicianSkill[]
  workingHours: WorkingDay[]
  absences: Absence[]
}

export type RequestStatus = 'NEW' | 'UNSCHEDULED' | 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'
export type Urgency = 'NORMAL' | 'URGENT' | 'EMERGENCY'

export interface StatusChange {
  from: RequestStatus | null
  to: RequestStatus
  changedBy: number | null
  changedAt: string
  comment: string | null
}

export interface Violation {
  type: string
  message: string
}

export interface AppointmentSummary {
  id: number
  technicianId: number
  technicianName: string | null
  startAt: string
  endAt: string
  travelMinutesBefore: number
  status: 'PROPOSED' | 'CONFIRMED' | 'IN_PROGRESS' | 'DONE' | 'CANCELLED'
  locked: boolean
  explanation: string | null
}

export interface AssignmentCheck {
  feasible: boolean
  violations: Violation[]
  warnings: string[]
  endAt: string
  travelMinutesBefore: number
}

export interface Suggestion {
  startAt: string
  endAt: string
  travelMinutesBefore: number
  warnings: string[]
}

export interface ScheduleAppointment {
  id: number
  requestId: number
  serviceTypeName: string
  customerName: string | null
  addressLine: string
  city: string
  technicianId: number
  technicianName: string | null
  startAt: string
  endAt: string
  travelMinutesBefore: number
  status: string
  locked: boolean
}

export interface AssignPayload {
  requestId: number
  technicianId: number
  startAt: string
}

export type WorkOrderStatus = 'NEW' | 'ASSIGNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'

export interface PartUsage {
  sparePartId: number
  sku: string
  name: string
  quantity: number
}

export interface WorkOrder {
  id: number
  status: WorkOrderStatus
  startedAt: string | null
  completedAt: string | null
  workSummary: string | null
  parts: PartUsage[]
}

/** One job in the technician's day (GET /api/my-work). */
export interface MyVisit {
  workOrderId: number
  requestId: number
  serviceTypeName: string
  customerName: string | null
  customerPhone: string | null
  addressLine: string
  city: string
  latitude: number
  longitude: number
  description: string | null
  urgency: Urgency
  slaDeadline: string
  startAt: string
  endAt: string
  travelMinutesBefore: number
  status: WorkOrderStatus
  startedAt: string | null
  completedAt: string | null
  workSummary: string | null
  parts: PartUsage[]
}

export interface CompleteWorkPayload {
  workSummary: string
  parts: { sparePartId: number; quantity: number }[]
}

export interface SparePart {
  id: number
  sku: string
  name: string
  stockQty: number
  minStock: number
  low: boolean
}

export interface ServiceRequest {
  id: number
  customerId: number
  customerName: string | null
  serviceTypeId: number
  serviceTypeCode: string
  serviceTypeName: string
  equipmentId: number | null
  description: string | null
  addressLine: string
  city: string
  latitude: number
  longitude: number
  preferredFrom: string | null
  preferredTo: string | null
  urgency: Urgency
  priorityWeight: number
  slaDeadline: string
  status: RequestStatus
  cancelReason: string | null
  createdAt: string
  history: StatusChange[]
  appointment: AppointmentSummary | null
  workOrder: WorkOrder | null
}

export interface CreateRequestPayload {
  serviceTypeId: number
  equipmentId: number | null
  description: string
  addressLine: string
  city: string
  latitude: number
  longitude: number
  preferredFrom: string | null
  preferredTo: string | null
  urgency: Urgency
}

export interface Equipment {
  id: number
  name: string
  equipmentType: string | null
  model: string | null
  serialNumber: string | null
  locationNote: string | null
}

export interface EquipmentPayload {
  name: string
  equipmentType: string
  model: string
  serialNumber: string
  locationNote: string
}

/** Turns anything thrown by the API layer into a message that can be shown to the user. */
export type PlanStrategy = 'PRIORITY_SLA' | 'FIRST_COME_FIRST_SERVED'

export interface PlanPlacement {
  requestId: number
  serviceType: string
  city: string
  priorityWeight: number
  slaDeadline: string
  technicianId: number
  technicianName: string
  startAt: string
  endAt: string
  travelMinutesBefore: number
  addedTravelMinutes: number
  slaMet: boolean
  inPreferredWindow: boolean
  warnings: string[]
  explanation: string
  /** Set when the visit was released and planned again: where it was before. */
  previousStartAt: string | null
  previousTechnicianName: string | null
}

export interface PlanUnplaced {
  requestId: number
  serviceType: string
  city: string
  priorityWeight: number
  reason: 'NO_QUALIFIED_TECHNICIAN' | 'NO_FREE_SLOT'
  message: string
}

export interface PlanMetrics {
  requests: number
  placed: number
  unplaced: number
  slaMet: number
  slaMissed: number
  addedTravelMinutes: number
  weightedTardinessMinutes: number
  totalWaitMinutes: number
  outsideWindow: number
}

/** A plan of the automatic planner; runId is null for a preview (nothing is saved). */
export interface Plan {
  runId: number | null
  applied: boolean
  generatedAt: string
  strategy: PlanStrategy
  horizonDays: number
  placements: PlanPlacement[]
  unplaced: PlanUnplaced[]
  metrics: PlanMetrics
}

export interface PlanOptions {
  horizonDays: number
  strategy: PlanStrategy
  /** Also release the visits that earlier automatic runs created and plan them again (manual ones stay). */
  replanUnlocked?: boolean
}

/** A manual visit that an absence runs into; the system does not move it. */
export interface AffectedVisit {
  requestId: number
  startAt: string
  endAt: string
}

/** What re-planning did after an absence was added. */
export interface ReplanReport {
  releasedRequestIds: number[]
  needsAttention: AffectedVisit[]
  plan: Plan | null
}

export interface AbsenceResult {
  technician: Technician
  replan: ReplanReport
}

export type NotificationType = 'VISIT_SCHEDULED' | 'VISIT_RESCHEDULED' | 'VISIT_CANCELLED'

/** A message for the signed-in user; readAt is null while it is unread. */
export interface AppNotification {
  id: number
  type: NotificationType
  requestId: number | null
  subject: string
  body: string
  createdAt: string
  readAt: string | null
}

/** Dispatcher KPIs. Percentages and averages are null when there is nothing to divide by. */
export interface Kpi {
  from: string
  to: string
  requests: { created: number; byStatus: Record<RequestStatus, number> }
  sla: { completed: number; completedInSla: number; share: number | null; plannedLate: number; overdue: number }
  workload: {
    visits: number
    workMinutes: number
    drivingMinutes: number
    availableMinutes: number
    utilizationPercent: number | null
    averageWaitHours: number | null
  }
  technicians: {
    id: number
    name: string
    active: boolean
    visits: number
    workMinutes: number
    drivingMinutes: number
    availableMinutes: number
    utilizationPercent: number | null
  }[]
}

export function errorMessage(err: unknown): string {
  return err instanceof ApiError ? err.message : 'Something went wrong'
}

async function request<T>(path: string, init: { method?: string; body?: unknown } = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (init.body !== undefined) headers['Content-Type'] = 'application/json'
  const token = tokenStore.get()
  if (token) headers.Authorization = `Bearer ${token}`

  let response: Response
  try {
    response = await fetch(path, {
      method: init.method ?? 'GET',
      headers,
      body: init.body !== undefined ? JSON.stringify(init.body) : undefined,
    })
  } catch {
    throw new ApiError(0, 'The server is not reachable. Check that the backend is running.')
  }

  if (response.status === 204) return undefined as T

  const text = await response.text()
  const data = text ? JSON.parse(text) : null

  if (!response.ok) {
    // Errors from the backend follow RFC 9457 (problem details): { title, detail, errors? }
    const message = data?.detail ?? data?.title ?? `Request failed (${response.status})`
    throw new ApiError(response.status, message, data?.errors ?? {}, data?.violations ?? [])
  }
  return data as T
}

export const api = {
  login: (email: string, password: string) =>
    request<AuthResponse>('/api/auth/login', { method: 'POST', body: { email, password } }),
  register: (payload: RegisterPayload) =>
    request<AuthResponse>('/api/auth/register', { method: 'POST', body: payload }),
  me: () => request<User>('/api/me'),
  listUsers: () => request<User[]>('/api/admin/users'),
  createStaffUser: (payload: CreateStaffPayload) =>
    request<User>('/api/admin/users', { method: 'POST', body: payload }),

  // catalog
  listSkills: () => request<Skill[]>('/api/skills'),
  createSkill: (code: string, name: string) =>
    request<Skill>('/api/admin/skills', { method: 'POST', body: { code, name } }),
  listActiveServiceTypes: () => request<ServiceType[]>('/api/service-types'),
  listAllServiceTypes: () => request<ServiceType[]>('/api/admin/service-types'),
  createServiceType: (payload: ServiceTypePayload) =>
    request<ServiceType>('/api/admin/service-types', { method: 'POST', body: payload }),
  updateServiceType: (id: number, payload: ServiceTypePayload) =>
    request<ServiceType>(`/api/admin/service-types/${id}`, { method: 'PUT', body: payload }),

  // technicians (dispatcher and administrator)
  listTechnicians: () => request<Technician[]>('/api/technicians'),
  listTechnicianCandidates: () => request<User[]>('/api/technicians/candidates'),
  getTechnician: (id: number) => request<Technician>(`/api/technicians/${id}`),
  createTechnician: (userId: number, homeLatitude: number, homeLongitude: number) =>
    request<Technician>('/api/technicians', { method: 'POST', body: { userId, homeLatitude, homeLongitude } }),
  updateTechnician: (id: number, homeLatitude: number, homeLongitude: number, active: boolean) =>
    request<Technician>(`/api/technicians/${id}`, { method: 'PUT', body: { homeLatitude, homeLongitude, active } }),
  setTechnicianSkills: (id: number, skills: { skillId: number; level: number }[]) =>
    request<Technician>(`/api/technicians/${id}/skills`, { method: 'PUT', body: { skills } }),
  setTechnicianWorkingHours: (id: number, days: WorkingDay[]) =>
    request<Technician>(`/api/technicians/${id}/working-hours`, { method: 'PUT', body: { days } }),
  addTechnicianAbsence: (id: number, startsAt: string, endsAt: string, reason: string) =>
    request<AbsenceResult>(`/api/technicians/${id}/absences`, { method: 'POST', body: { startsAt, endsAt, reason } }),
  deleteTechnicianAbsence: (id: number, absenceId: number) =>
    request<Technician>(`/api/technicians/${id}/absences/${absenceId}`, { method: 'DELETE' }),

  // customer: equipment and requests
  listMyEquipment: () => request<Equipment[]>('/api/equipment/mine'),
  addEquipment: (payload: EquipmentPayload) =>
    request<Equipment>('/api/equipment', { method: 'POST', body: payload }),
  createRequest: (payload: CreateRequestPayload) =>
    request<ServiceRequest>('/api/requests', { method: 'POST', body: payload }),
  listMyRequests: () => request<ServiceRequest[]>('/api/requests/mine'),

  // dispatcher queue (empty list = all statuses)
  listRequests: (statuses: RequestStatus[] = []) =>
    request<ServiceRequest[]>('/api/requests' + (statuses.length ? '?' + statuses.map((x) => `status=${x}`).join('&') : '')),

  // any signed-in user (the server only returns requests the user may see)
  getRequest: (id: number) => request<ServiceRequest>(`/api/requests/${id}`),
  cancelRequest: (id: number, reason: string) =>
    request<ServiceRequest>(`/api/requests/${id}/cancel`, { method: 'POST', body: { reason } }),

  // dispatcher: assigning requests to technicians and the schedule board
  checkAssignment: (payload: AssignPayload) =>
    request<AssignmentCheck>('/api/assignments/check', { method: 'POST', body: payload }),
  assign: (payload: AssignPayload) =>
    request<ServiceRequest>('/api/assignments', { method: 'POST', body: payload }),
  unassign: (requestId: number) =>
    request<ServiceRequest>(`/api/assignments/${requestId}`, { method: 'DELETE' }),
  suggestSlots: (requestId: number, technicianId: number) =>
    request<Suggestion[]>(`/api/assignments/suggestions?requestId=${requestId}&technicianId=${technicianId}`),
  listAppointments: (date: string) =>
    request<ScheduleAppointment[]>(`/api/appointments?date=${date}`),

  // dispatcher: automatic planning (preview shows the plan, run saves it)
  previewPlan: (options: PlanOptions) =>
    request<Plan>('/api/planning/preview', { method: 'POST', body: options }),
  runPlan: (options: PlanOptions) =>
    request<Plan>('/api/planning/run', { method: 'POST', body: options }),

  // dispatcher: key performance indicators for a period (dates are YYYY-MM-DD, both optional)
  getKpi: (from?: string, to?: string) => {
    const query = [from ? `from=${from}` : '', to ? `to=${to}` : ''].filter(Boolean).join('&')
    return request<Kpi>('/api/kpi' + (query ? '?' + query : ''))
  },

  // every signed-in user: own notifications
  listNotifications: () => request<AppNotification[]>('/api/notifications'),
  unreadNotifications: () => request<{ count: number }>('/api/notifications/unread-count'),
  markNotificationRead: (id: number) => request<AppNotification>(`/api/notifications/${id}/read`, { method: 'POST' }),
  markAllNotificationsRead: () => request<{ count: number }>('/api/notifications/read-all', { method: 'POST' }),

  // technician: my day, starting and completing work orders
  myWork: (date: string) => request<MyVisit[]>(`/api/my-work?date=${date}`),
  startWork: (workOrderId: number) =>
    request<MyVisit>(`/api/work-orders/${workOrderId}/start`, { method: 'POST' }),
  completeWork: (workOrderId: number, payload: CompleteWorkPayload) =>
    request<MyVisit>(`/api/work-orders/${workOrderId}/complete`, { method: 'POST', body: payload }),

  // spare parts (technician reads, dispatcher and administrator manage)
  listSpareParts: () => request<SparePart[]>('/api/spare-parts'),
  createSparePart: (sku: string, name: string, stockQty: number, minStock: number) =>
    request<SparePart>('/api/spare-parts', { method: 'POST', body: { sku, name, stockQty, minStock } }),
  updateSparePart: (id: number, name: string, minStock: number) =>
    request<SparePart>(`/api/spare-parts/${id}`, { method: 'PUT', body: { name, minStock } }),
  restockSparePart: (id: number, quantity: number) =>
    request<SparePart>(`/api/spare-parts/${id}/restock`, { method: 'POST', body: { quantity } }),
}
