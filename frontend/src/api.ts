import type { Account, AuthResponse, Order, OrderBook, Page, Stock, Trade, Holding, ApiErrorBody } from './types'

const SESSION_KEY = 'trade-desk-session'
type Session = { token: string; userId: number; role: string }
let accessToken = readSession()?.token ?? null

function readSession(): Session | null {
  try {
    const value = sessionStorage.getItem(SESSION_KEY)
    return value ? JSON.parse(value) as Session : null
  } catch {
    return null
  }
}

export function getSession(): Session | null {
  return readSession()
}

export function saveSession(auth: AuthResponse): Session {
  const session = { token: auth.accessToken, userId: auth.userId, role: auth.role }
  accessToken = session.token
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(session))
  return session
}

export function clearSession(): void {
  accessToken = null
  sessionStorage.removeItem(SESSION_KEY)
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  if (init.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`)

  const response = await fetch(`/api/v1${path}`, { ...init, headers })
  if (response.status === 401) {
    clearSession()
    window.location.replace('/')
    throw new Error('Your session expired. Sign in again.')
  }
  if (!response.ok) {
    const body = await response.json().catch(() => ({})) as ApiErrorBody
    throw new Error(body.message || body.error || `Request failed (${response.status})`)
  }
  if (response.status === 204) return undefined as T
  return response.json() as Promise<T>
}

export const signIn = (email: string, password: string) =>
  api<AuthResponse>('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) })

export const register = (email: string, fullName: string, password: string) =>
  api<AuthResponse>('/auth/register', { method: 'POST', body: JSON.stringify({ email, fullName, password }) })

export const listAccounts = (userId: number) => api<Account[]>(`/users/${userId}/accounts`)
export const createAccount = (userId: number, currency: string) =>
  api<Account>(`/users/${userId}/accounts`, { method: 'POST', body: JSON.stringify({ currency }) })
export const deposit = (accountId: number, amount: string) =>
  api<Account>(`/accounts/${accountId}/deposits`, { method: 'POST', body: JSON.stringify({ amount }) })
export const listStocks = () => api<Stock[]>('/stocks')
export const getBook = (symbol: string) => api<{ symbol: string; depth: OrderBook }>(`/stocks/${encodeURIComponent(symbol)}/orderbook`)
export const listHoldings = (accountId: number) => api<Holding[]>(`/accounts/${accountId}/portfolio`)
export const listOrders = (accountId: number) => api<Page<Order>>(`/accounts/${accountId}/orders?page=0`)
export const listTrades = (accountId: number) => api<Page<Trade>>(`/accounts/${accountId}/trades?page=0`)
export const placeOrder = (accountId: number, order: { symbol: string; side: 'BUY' | 'SELL'; price: string; quantity: string }) =>
  api<Order>(`/accounts/${accountId}/orders`, {
    method: 'POST',
    headers: { 'Idempotency-Key': crypto.randomUUID() },
    body: JSON.stringify(order),
  })
export const cancelOrder = (orderId: number) => api<void>(`/orders/${orderId}`, { method: 'DELETE' })
export const seedHolding = (accountId: number, holding: { symbol: string; quantity: string; averageCost: string }) =>
  api<Holding>(`/accounts/${accountId}/holdings/seed`, { method: 'POST', body: JSON.stringify(holding) })
