export type AuthResponse = {
  accessToken: string
  tokenType: string
  expiresInSeconds: number
  userId: number
  role: string
}

export type Account = {
  id: number
  userId: number
  balance: string
  reserved: string
  available: string
  currency: string
  createdAt: string
}

export type Stock = {
  id: number
  symbol: string
  name: string
  exchange: string
  lastTradedPrice: string
  active: boolean
}

export type PriceLevel = { price: string; quantity: string; orderCount: number }
export type OrderBook = { bids: PriceLevel[]; asks: PriceLevel[] }

export type Holding = {
  symbol: string
  quantity: string
  reservedQuantity: string
  availableQuantity: string
  averageCost: string
}

export type Order = {
  id: number
  accountId: number
  symbol: string
  side: 'BUY' | 'SELL'
  price: string
  quantity: string
  filledQuantity: string
  status: 'NEW' | 'PARTIALLY_FILLED' | 'FILLED' | 'CANCELLED' | 'REJECTED'
  idempotencyKey: string
  createdAt: string
  updatedAt: string
}

export type Trade = {
  id: number
  symbol: string
  buyOrderId: number
  sellOrderId: number
  price: string
  quantity: string
  executedAt: string
}

export type Page<T> = { content: T[]; totalElements: number; totalPages: number; number: number }

export type ApiErrorBody = {
  message?: string
  error?: string
}
