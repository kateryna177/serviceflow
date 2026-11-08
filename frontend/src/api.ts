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

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.status = status
    this.fieldErrors = fieldErrors
  }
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
    throw new ApiError(response.status, message, data?.errors ?? {})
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
}
