import http from 'k6/http'

const BASE_URL = __ENV.BASE_URL
export const CUSTOMERS = 2000

const RECIPIENT = { name: 'Load Test', phone: '0901234567', address: '1 Test Street' }

// `name` puts requests with different ids into one line of the results.
export function call(method, path, { token, body, headers, name = path } = {}) {
  return http.request(method, `${BASE_URL}${path}`, body ? JSON.stringify(body) : null, {
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }), ...headers },
    tags: { name: `${method} ${name}` },
  })
}

export function login(email, password) {
  const response = call('POST', '/auth/login', { body: { email, password } })
  if (response.status !== 200) throw new Error(`Login of ${email} failed: ${response.status}`)
  return response.json('accessToken')
}

// Other customers each time, because one customer can have at most 3 unpaid orders.
export function loginCustomers(count) {
  const first = 1 + Math.floor(Math.random() * (CUSTOMERS - count))
  return Array.from({ length: count }, (_, i) => login(`load${first + i}@example.com`, 'password123'))
}

export function setCartItem(token, productId, quantity) {
  return call('PUT', `/cart/items/${productId}`, { token, body: { quantity }, name: '/cart/items/{id}' })
}

export function placeOrder(token) {
  return call('POST', '/orders', {
    token,
    body: { paymentMethod: 'COD', recipient: RECIPIENT },
    headers: { 'Idempotency-Key': crypto.randomUUID() },
  })
}
