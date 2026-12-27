// 100 visitors look at products as fast as they can.
import { check } from 'k6'
import { call } from './shop.js'

export const options = {
  vus: 100,
  duration: '30s',
  thresholds: { http_req_failed: ['rate==0'], http_req_duration: ['p(95)<500'] },
}

export default function () {
  const list = call('GET', `/products?page=${Math.floor(Math.random() * 500)}&size=20`, { name: '/products' })
  check(list, { 'list is ok': (response) => response.status === 200 })

  // Most visitors open the same few popular products.
  const products = list.json('items')
  const popular = Math.random() < 0.8
  const id = popular ? 1 + Math.floor(Math.random() * 50) : products[0].id
  check(call('GET', `/products/${id}`, { name: '/products/{id}' }), {
    'product is ok': (response) => response.status === 200,
  })
}
