// 200 customers want the same product at the same moment, but there are only 50.
// Exactly 50 may get it.
import http from 'k6/http'
import { Counter } from 'k6/metrics'
import { call, login, loginCustomers, placeOrder, setCartItem } from './shop.js'

const CUSTOMERS = 200
const STOCK = 50

const bought = new Counter('bought')
const soldOut = new Counter('sold_out')

http.setResponseCallback(http.expectedStatuses(200, 201, 409))

export const options = {
  scenarios: { rush: { executor: 'per-vu-iterations', vus: CUSTOMERS, iterations: 1 } },
  thresholds: { bought: [`count==${STOCK}`], sold_out: [`count==${CUSTOMERS - STOCK}`] },
}

export function setup() {
  const admin = login(__ENV.ADMIN_EMAIL, __ENV.ADMIN_PASSWORD)
  const product = call('POST', '/admin/products', { token: admin, body: { name: 'Flash sale', price: 1000 } })
  const productId = product.json('id')
  call('POST', `/admin/products/${productId}/stock`, { token: admin, body: { quantity: STOCK }, name: '/admin/stock' })

  const tokens = loginCustomers(CUSTOMERS)
  tokens.forEach((token) => setCartItem(token, productId, 1))
  return { productId, tokens }
}

export default function ({ productId, tokens }) {
  const token = tokens[__VU - 1]
  const { status } = placeOrder(token)
  if (status === 201) bought.add(1)
  if (status === 409) {
    soldOut.add(1)
    // The sold out product would block the next order of this customer.
    call('DELETE', `/cart/items/${productId}`, { token, name: '/cart/items/{id}' })
  }
}

export function teardown({ productId }) {
  const stock = call('GET', `/products/${productId}`, { name: '/products/{id}' }).json('stock')
  if (stock !== 0) throw new Error(`The stock should be 0 but is ${stock}`)
}
