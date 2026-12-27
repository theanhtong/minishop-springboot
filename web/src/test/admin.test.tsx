import { screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import type { OrderEvent } from '../api.ts'
import { backend, newOrder, problem, server, startAdminSession, startSession } from './fakeBackend.ts'
import { renderApp } from './renderApp.tsx'

test('customers cannot open the admin pages', async () => {
  startSession()
  renderApp('/admin/orders')

  expect(await screen.findByRole('heading', { name: 'Products' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Events' })).not.toBeInTheDocument()
})

test.each(['/', '/products/1', '/cart', '/checkout', '/orders'])('admins do not shop: %s', async (path) => {
  startAdminSession()
  renderApp(path)

  expect(await screen.findByRole('heading', { name: 'Orders' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: /Cart|My orders/ })).not.toBeInTheDocument()
})

test('an admin ships an order', async () => {
  startAdminSession()
  backend.order = newOrder({ status: 'PAID', shipment: { status: 'PREPARING' } })
  const user = renderApp()

  await user.click(await screen.findByRole('button', { name: 'Ship' }))

  expect(await screen.findByText('On the way')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Delivered' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Cancel' })).not.toBeInTheDocument()
})

test('an admin says how many returned items are good', async () => {
  startAdminSession()
  backend.order = newOrder({ status: 'PAID', shipment: { status: 'RETURNING' } })
  const user = renderApp('/admin/orders')

  await user.click(await screen.findByRole('button', { name: 'Goods are back' }))
  await user.selectOptions(screen.getByRole('combobox'), '1')
  await user.click(screen.getByRole('button', { name: 'Put back in stock' }))

  expect(await screen.findByText('Returned')).toBeInTheDocument()
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(backend.calls).toEqual([
    { path: '/returned', key: null, body: { items: [{ productId: 1, goodQuantity: 1 }] } },
  ])
})

test('an admin creates a product and adds stock', async () => {
  const requests: unknown[] = []
  server.use(
    http.post('/api/admin/products', async ({ request }) => {
      requests.push(await request.json())
      return HttpResponse.json({}, { status: 201 })
    }),
    http.post('/api/admin/products/:id/stock', async ({ params, request }) => {
      requests.push([params.id, await request.json()])
      return HttpResponse.json({ stock: 150 })
    }),
  )
  startAdminSession()
  const user = renderApp('/admin/products')

  await user.click(await screen.findByRole('button', { name: 'New product' }))
  await user.type(screen.getByLabelText('Name'), 'Hub USB')
  await user.type(screen.getByLabelText('Price'), '300.000')
  await user.click(screen.getByRole('button', { name: 'Create' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())

  await user.click(await screen.findByRole('button', { name: 'Edit Chuột không dây' }))
  await user.type(screen.getByLabelText('Quantity'), '50')
  await user.click(screen.getByRole('button', { name: 'Add stock' }))

  expect(await screen.findByText('Chuột không dây now has 150 in stock')).toBeInTheDocument()
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(requests).toEqual([{ name: 'Hub USB', price: 300_000 }, ['1', { quantity: 50 }]])
})

test('the popup keeps the form open and shows the error', async () => {
  server.use(
    http.post('/api/admin/products', () => problem(400, 'Some fields are invalid', { price: ['must be at least 1'] })),
  )
  startAdminSession()
  const user = renderApp('/admin/products')

  await user.click(await screen.findByRole('button', { name: 'New product' }))
  await user.type(screen.getByLabelText('Name'), 'Hub USB')
  await user.type(screen.getByLabelText('Price'), '0')
  await user.click(screen.getByRole('button', { name: 'Create' }))

  await waitFor(() => expect(screen.getByLabelText('Price')).toHaveAccessibleDescription('must be at least 1'))
  await user.click(screen.getByRole('button', { name: 'Close' }))
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
})

test('the events page shows where each event is, and updates by itself', async () => {
  startAdminSession()
  const event: OrderEvent = {
    id: 1,
    type: 'ORDER_CREATED',
    orderId: 5,
    createdAt: '2026-01-01T03:04:05Z',
    sentAt: null,
    handledBy: {},
  }
  backend.events = [event]
  renderApp('/admin/events')

  expect(await screen.findByText('1 waiting')).toBeInTheDocument()
  expect(screen.getAllByText('Waiting')).toHaveLength(2)
  expect(screen.getByText('Not needed')).toBeInTheDocument()

  backend.events = [{ ...event, sentAt: '2026-01-01T03:04:06Z', handledBy: { email: '2026-01-01T03:04:07Z' } }]

  expect(await screen.findByText('0 waiting')).toBeInTheDocument()
  expect(screen.getByText('1 sent')).toBeInTheDocument()
  expect(screen.queryByText('Waiting')).not.toBeInTheDocument()
})

test('an admin removes stock', async () => {
  let quantity = 0
  server.use(
    http.post('/api/admin/products/:id/stock', async ({ request }) => {
      quantity = ((await request.json()) as { quantity: number }).quantity
      return HttpResponse.json({ stock: 97 })
    }),
  )
  startAdminSession()
  const user = renderApp('/admin/products')

  await user.click(await screen.findByRole('button', { name: 'Edit Chuột không dây' }))
  await user.click(screen.getByLabelText('Remove'))
  await user.type(screen.getByLabelText('Quantity'), '3')
  expect(screen.getByText('New stock: 97')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Remove stock' }))

  expect(await screen.findByText('Chuột không dây now has 97 in stock')).toBeInTheDocument()
  expect(quantity).toBe(-3)
})
