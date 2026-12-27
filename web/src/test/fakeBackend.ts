import { delay, http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import type { Cart, Order, OrderEvent, Product, User } from '../api.ts'

export const alice: User = { id: 1, email: 'alice@example.com', fullName: 'Alice Nguyen', role: 'CUSTOMER' }
const manager: User = { id: 2, email: 'manager@example.com', fullName: 'Demo Manager', role: 'ADMIN' }

const PRODUCTS: Product[] = [
  { id: 1, name: 'Chuột không dây', price: 250_000, stock: 100, soldCount: 7 },
  { id: 2, name: 'Webcam Full HD', price: 550_000, stock: 0, soldCount: 0 },
]

interface Call {
  path: string
  key: string | null
  body: unknown
}

let tokenCount = 0

const initial = () => ({
  user: alice,
  accessToken: '',
  refreshToken: '',
  refreshCalls: 0,
  quantities: new Map<number, number>(),
  order: null as Order | null,
  events: [] as OrderEvent[],
  calls: [] as Call[],
})

export const backend = initial()

export function resetBackend() {
  Object.assign(backend, initial())
}

function newAccessToken(): string {
  backend.accessToken = `token-${++tokenCount}`
  return backend.accessToken
}

// What the browser has after a login and a page reload.
export function startSession(user: User = alice) {
  backend.user = user
  backend.refreshToken = 'refresh-token'
  sessionStorage.setItem('refreshToken', backend.refreshToken)
}

export function startAdminSession() {
  startSession(manager)
}

export function expireAccessToken() {
  backend.accessToken = 'expired'
}

export function endSession() {
  backend.accessToken = 'ended'
  backend.refreshToken = 'ended'
}

export function newOrder(changes: Partial<Order> = {}): Order {
  return {
    id: 5,
    status: 'PENDING',
    paymentMethod: 'BANK_TRANSFER',
    totalAmount: 500_000,
    createdAt: '2026-01-01T03:04:05Z',
    expiresAt: new Date(Date.now() + 15 * 60_000).toISOString(),
    items: [{ productId: 1, name: 'Chuột không dây', unitPrice: 250_000, quantity: 2, subtotal: 500_000 }],
    recipient: { name: 'Alice Nguyen', phone: '0901234567', address: '1 Test Street' },
    shipment: null,
    ...changes,
  }
}

export function problem(status: number, detail: string, errors?: Record<string, string[]>) {
  return HttpResponse.json({ status, detail, errors }, { status })
}

function page<T>(items: T[]) {
  return HttpResponse.json({ items, page: 0, size: 10, totalItems: items.length, totalPages: 1 })
}

function cart(): Cart {
  const items = [...backend.quantities].map(([productId, quantity]) => {
    const { name, price, stock } = PRODUCTS.find((product) => product.id === productId)!
    return { productId, name, price, quantity, stock, subtotal: price * quantity }
  })
  return { items, totalAmount: items.reduce((sum, item) => sum + item.subtotal, 0) }
}

function forUser(request: Request, answer: () => Response): Response {
  const valid = request.headers.get('Authorization') === `Bearer ${backend.accessToken}`
  return valid ? answer() : problem(401, 'Missing, invalid or expired token')
}

export const server = setupServer(
  http.post('/api/auth/login', async ({ request }) => {
    const { password } = (await request.json()) as { password: string }
    if (password !== 'password123') return problem(401, 'Invalid email or password')
    backend.refreshToken = 'refresh-token'
    return HttpResponse.json({
      accessToken: newAccessToken(),
      refreshToken: backend.refreshToken,
      user: backend.user,
    })
  }),
  http.post('/api/auth/refresh', async ({ request }) => {
    backend.refreshCalls++
    await delay(50)
    const { refreshToken } = (await request.json()) as { refreshToken: string }
    if (refreshToken !== backend.refreshToken) return problem(401, 'Invalid refresh token')
    return HttpResponse.json({ accessToken: newAccessToken() })
  }),
  http.post('/api/auth/logout', () => {
    endSession()
    return new HttpResponse(null, { status: 204 })
  }),
  http.get('/api/users/me', ({ request }) => forUser(request, () => HttpResponse.json(backend.user))),
  http.get('/api/products', () => page(PRODUCTS)),
  http.get('/api/products/:id', ({ params }) => {
    const product = PRODUCTS.find(({ id }) => id === Number(params.id))
    return product ? HttpResponse.json(product) : problem(404, 'Product not found')
  }),
  http.get('/api/cart', ({ request }) => forUser(request, () => HttpResponse.json(cart()))),
  http.put('/api/cart/items/:id', async ({ params, request }) => {
    const { quantity } = (await request.json()) as { quantity: number }
    return forUser(request, () => {
      backend.quantities.set(Number(params.id), quantity)
      return HttpResponse.json(cart())
    })
  }),
  http.delete('/api/cart/items/:id', ({ params, request }) =>
    forUser(request, () => {
      backend.quantities.delete(Number(params.id))
      return HttpResponse.json(cart())
    }),
  ),
  http.post('/api/orders', async ({ request }) => {
    const body = (await request.json()) as Pick<Order, 'paymentMethod' | 'recipient'>
    return forUser(request, () => {
      backend.calls.push({ path: '/orders', key: request.headers.get('Idempotency-Key'), body })
      backend.quantities.clear()
      const cod = body.paymentMethod === 'COD'
      backend.order = newOrder({
        ...body,
        ...(cod && { expiresAt: null, shipment: { status: 'PREPARING' } }),
      })
      return HttpResponse.json(backend.order, { status: 201 })
    })
  }),
  http.get('/api/orders', ({ request }) => forUser(request, () => page(backend.order ? [backend.order] : []))),
  http.get('/api/orders/:id', ({ params, request }) =>
    forUser(request, () =>
      backend.order?.id === Number(params.id) ? HttpResponse.json(backend.order) : problem(404, 'Order not found'),
    ),
  ),
  http.post('/api/orders/:id/cancel', ({ request }) =>
    forUser(request, () => {
      backend.order = { ...backend.order!, status: 'CANCELLED' }
      return HttpResponse.json(backend.order)
    }),
  ),
  http.get('/api/orders/:id/payment', ({ request }) =>
    forUser(request, () =>
      HttpResponse.json({ provider: 'SIMULATOR', amount: 500_000, transferContent: null, qrUrl: null }),
    ),
  ),
  http.post('/api/simulator/transfers', async ({ request }) => {
    const body = await request.json()
    return forUser(request, () => {
      backend.calls.push({ path: '/simulator/transfers', key: null, body })
      backend.order = { ...backend.order!, status: 'PAID', shipment: { status: 'PREPARING' } }
      return HttpResponse.json({})
    })
  }),
  http.get('/api/admin/orders', ({ request }) =>
    forUser(request, () => page(backend.order ? [{ customerEmail: alice.email, order: backend.order }] : [])),
  ),
  http.get('/api/admin/events', ({ request }) =>
    forUser(request, () =>
      HttpResponse.json({
        waiting: backend.events.filter((event) => !event.sentAt).length,
        events: { items: backend.events, page: 0, size: 10, totalItems: backend.events.length, totalPages: 1 },
      }),
    ),
  ),
  http.post('/api/admin/orders/:id/ship', ({ request }) =>
    forUser(request, () => {
      backend.order = { ...backend.order!, shipment: { status: 'SHIPPING' } }
      return HttpResponse.json(backend.order)
    }),
  ),
  http.post('/api/admin/orders/:id/returned', async ({ request }) => {
    const body = await request.json()
    return forUser(request, () => {
      backend.calls.push({ path: '/returned', key: null, body })
      backend.order = { ...backend.order!, status: 'CANCELLED', shipment: { status: 'RETURNED' } }
      return HttpResponse.json(backend.order)
    })
  }),
)
