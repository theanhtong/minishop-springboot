// 50 customers order without a break. Each order is cancelled again,
// because a customer can have at most 3 unpaid orders.
import { check } from 'k6'
import { call, loginCustomers, placeOrder, setCartItem } from './shop.js'

const VUS = 50

export const options = {
  vus: VUS,
  duration: '30s',
  thresholds: {
    checks: ['rate==1'],
    'http_req_duration{name:POST /orders}': ['p(95)<500'],
    'http_reqs{name:POST /orders}': ['count>0'],
  },
}

export function setup() {
  return loginCustomers(VUS)
}

export default function (tokens) {
  const token = tokens[__VU - 1]
  for (let i = 0; i < 3; i++) setCartItem(token, 1 + Math.floor(Math.random() * 10000), 1)

  const order = placeOrder(token)
  if (!check(order, { 'order is placed': (response) => response.status === 201 })) return

  const cancelled = call('POST', `/orders/${order.json('id')}/cancel`, { token, name: '/orders/{id}/cancel' })
  check(cancelled, { 'order is cancelled': (response) => response.status === 200 })
}
