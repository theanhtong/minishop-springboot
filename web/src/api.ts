export interface User {
  id: number
  email: string
  fullName: string
  role: 'CUSTOMER' | 'ADMIN'
}

export interface Product {
  id: number
  name: string
  price: number
  stock: number
  soldCount: number
}

export interface CartItem {
  productId: number
  name: string
  price: number
  quantity: number
  subtotal: number
  stock: number
}

export interface Cart {
  items: CartItem[]
  totalAmount: number
}

export type PaymentMethod = 'COD' | 'BANK_TRANSFER'
export type OrderStatus = 'PENDING' | 'PAID' | 'CANCELLED'
export type ShipmentStatus = 'PREPARING' | 'SHIPPING' | 'DELIVERED' | 'RETURNING' | 'RETURNED' | 'CANCELLED'

export interface Recipient {
  name: string
  phone: string
  address: string
}

export interface OrderSummary {
  id: number
  status: OrderStatus
  paymentMethod: PaymentMethod
  totalAmount: number
  createdAt: string
  expiresAt: string | null
}

export interface Order extends OrderSummary {
  items: { productId: number; name: string; unitPrice: number; quantity: number; subtotal: number }[]
  recipient: Recipient
  shipment: { status: ShipmentStatus } | null
}

export interface AdminOrder {
  customerEmail: string
  order: Order
}

export type EventType = 'ORDER_CREATED' | 'ORDER_PAID' | 'ORDER_DELIVERED'

export interface OrderEvent {
  id: number
  type: EventType
  orderId: number
  createdAt: string
  sentAt: string | null
  handledBy: Partial<Record<'email' | 'sold-count', string>>
}

export interface Events {
  waiting: number
  events: Page<OrderEvent>
}

export interface PaymentInfo {
  provider: 'SIMULATOR' | 'SEPAY'
  amount: number
  transferContent: string | null
  qrUrl: string | null
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

interface LoginResponse {
  accessToken: string
  refreshToken: string
  user: User
}

export type FieldErrors = Record<string, string[]>

export class ApiError extends Error {
  status: number
  fields: FieldErrors

  constructor(status: number, message: string, fields: FieldErrors = {}) {
    super(message)
    this.status = status
    this.fields = fields
  }
}

const DEFAULT_ERROR = 'An error occurred. Please try again later'
const REFRESH_TOKEN_KEY = 'refreshToken'

// The access token stays in memory. The refresh token is kept until the tab is closed,
// so reloading the page does not log the user out.
let accessToken: string | null = null
let refreshing: Promise<void> | null = null
let onSessionExpired = () => {}

export function setSessionExpiredHandler(handler: () => void) {
  onSessionExpired = handler
}

export function hasSession(): boolean {
  return sessionStorage.getItem(REFRESH_TOKEN_KEY) !== null
}

function saveSession(response: LoginResponse): User {
  accessToken = response.accessToken
  sessionStorage.setItem(REFRESH_TOKEN_KEY, response.refreshToken)
  return response.user
}

function clearSession() {
  accessToken = null
  sessionStorage.removeItem(REFRESH_TOKEN_KEY)
}

interface Options {
  method?: string
  body?: unknown
  headers?: Record<string, string>
}

async function send(path: string, { method = 'GET', body, headers }: Options = {}): Promise<Response> {
  let response: Response
  try {
    response = await fetch(`/api${path}`, {
      method,
      headers: { ...(body !== undefined && { 'Content-Type': 'application/json' }), ...headers },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, DEFAULT_ERROR)
  }
  if (!response.ok) {
    // There is no JSON when the backend is down.
    const problem = await response.json().catch(() => null)
    throw new ApiError(response.status, problem?.detail ?? DEFAULT_ERROR, problem?.errors)
  }
  return response
}

function sendWithToken(path: string, options: Options = {}): Promise<Response> {
  return send(path, {
    ...options,
    headers: { ...options.headers, Authorization: `Bearer ${accessToken}` },
  })
}

async function refreshAccessToken() {
  try {
    const refreshToken = sessionStorage.getItem(REFRESH_TOKEN_KEY)
    const response = await send('/auth/refresh', { method: 'POST', body: { refreshToken } })
    accessToken = (await response.json()).accessToken
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      clearSession()
      onSessionExpired()
    }
    throw error
  }
}

// Requests that fail at the same time share one refresh.
function refresh(): Promise<void> {
  refreshing ??= refreshAccessToken().finally(() => {
    refreshing = null
  })
  return refreshing
}

async function sendAsUser(path: string, options: Options = {}): Promise<Response> {
  if (!accessToken) await refresh()
  const usedToken = accessToken
  try {
    return await sendWithToken(path, options)
  } catch (error) {
    if (!(error instanceof ApiError) || error.status !== 401) throw error
    // Another request may have refreshed the token while this one was waiting.
    if (accessToken === usedToken) await refresh()
    return sendWithToken(path, options)
  }
}

export async function register(body: { email: string; password: string; fullName: string }): Promise<void> {
  await send('/auth/register', { method: 'POST', body })
}

export async function login(email: string, password: string): Promise<User> {
  const response = await send('/auth/login', { method: 'POST', body: { email, password } })
  return saveSession(await response.json())
}

export async function logout(): Promise<void> {
  const refreshToken = sessionStorage.getItem(REFRESH_TOKEN_KEY)
  await send('/auth/logout', { method: 'POST', body: { refreshToken } })
  clearSession()
}

export async function getProfile(): Promise<User> {
  return (await sendAsUser('/users/me')).json()
}

export async function getProducts(page: number, size: number): Promise<Page<Product>> {
  return (await send(`/products?page=${page}&size=${size}`)).json()
}

export async function getProduct(id: number): Promise<Product> {
  return (await send(`/products/${id}`)).json()
}

export async function getCart(): Promise<Cart> {
  return (await sendAsUser('/cart')).json()
}

export async function setCartItem(productId: number, quantity: number): Promise<Cart> {
  return (await sendAsUser(`/cart/items/${productId}`, { method: 'PUT', body: { quantity } })).json()
}

export async function removeCartItem(productId: number): Promise<Cart> {
  return (await sendAsUser(`/cart/items/${productId}`, { method: 'DELETE' })).json()
}

export async function placeOrder(
  idempotencyKey: string,
  paymentMethod: PaymentMethod,
  recipient: Recipient,
): Promise<Order> {
  const response = await sendAsUser('/orders', {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
    body: { paymentMethod, recipient },
  })
  return response.json()
}

export async function getOrders(page: number, size: number): Promise<Page<OrderSummary>> {
  return (await sendAsUser(`/orders?page=${page}&size=${size}`)).json()
}

export async function getOrder(id: number): Promise<Order> {
  return (await sendAsUser(`/orders/${id}`)).json()
}

export async function cancelOrder(id: number): Promise<Order> {
  return (await sendAsUser(`/orders/${id}/cancel`, { method: 'POST' })).json()
}

export async function getPaymentInfo(orderId: number): Promise<PaymentInfo> {
  return (await sendAsUser(`/orders/${orderId}/payment`)).json()
}

// Only works when the backend runs with PAYMENT_PROVIDER=simulator.
export async function simulateTransfer(orderId: number, amount: number): Promise<void> {
  await sendAsUser('/simulator/transfers', { method: 'POST', body: { orderId, amount } })
}

export async function createProduct(name: string, price: number): Promise<Product> {
  return (await sendAsUser('/admin/products', { method: 'POST', body: { name, price } })).json()
}

export async function updateProduct(id: number, name: string, price: number): Promise<Product> {
  return (await sendAsUser(`/admin/products/${id}`, { method: 'PUT', body: { name, price } })).json()
}

// A negative quantity removes stock.
export async function adjustStock(id: number, quantity: number): Promise<Product> {
  return (await sendAsUser(`/admin/products/${id}/stock`, { method: 'POST', body: { quantity } })).json()
}

export async function getAllOrders(page: number, size: number): Promise<Page<AdminOrder>> {
  return (await sendAsUser(`/admin/orders?page=${page}&size=${size}`)).json()
}

export async function getEvents(page: number, size: number): Promise<Events> {
  return (await sendAsUser(`/admin/events?page=${page}&size=${size}`)).json()
}

export type AdminAction = 'ship' | 'delivered' | 'delivery-failed' | 'cancel'

export async function moveOrder(id: number, action: AdminAction): Promise<Order> {
  return (await sendAsUser(`/admin/orders/${id}/${action}`, { method: 'POST' })).json()
}

export async function receiveReturn(
  id: number,
  items: { productId: number; goodQuantity: number }[],
): Promise<Order> {
  return (await sendAsUser(`/admin/orders/${id}/returned`, { method: 'POST', body: { items } })).json()
}
