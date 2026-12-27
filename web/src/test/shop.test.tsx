import { screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, expect, test, vi } from 'vitest'
import { backend, newOrder, problem, server, startSession } from './fakeBackend.ts'
import { renderApp } from './renderApp.tsx'

afterEach(() => vi.restoreAllMocks())

const placeOrderButton = () => screen.getByRole('button', { name: 'Place order' })

async function openCheckout() {
  startSession()
  backend.quantities.set(1, 2)
  const user = renderApp('/checkout')
  await user.type(await screen.findByLabelText('Phone'), '0901234567')
  await user.type(screen.getByLabelText('Address'), '1 Test Street')
  return user
}

test('adding a product twice adds up the quantity', async () => {
  startSession()
  const user = renderApp()
  await screen.findByRole('button', { name: 'Logout' })
  const add = await screen.findByRole('button', { name: 'Add Chuột không dây to cart' })

  await user.click(add)
  await screen.findByText(/Cart \(1\)/)
  await user.click(add)

  expect(await screen.findByText(/Cart \(2\)/)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Webcam Full HD is sold out' })).toBeDisabled()
})

test('changes and removes cart items', async () => {
  startSession()
  backend.quantities.set(1, 2)
  const user = renderApp('/cart')

  const quantity = await screen.findByRole('group', { name: 'Quantity of Chuột không dây' })
  await user.click(within(quantity).getByRole('button', { name: 'More' }))
  await waitFor(() => expect(screen.getAllByText(/^750\.000/)).toHaveLength(2))
  await user.click(screen.getByRole('button', { name: 'Remove Chuột không dây' }))

  expect(await screen.findByText(/Your cart is empty/)).toBeInTheDocument()
})

test('a sold out product stops the checkout', async () => {
  startSession()
  backend.quantities.set(2, 1)
  renderApp('/cart')

  expect(await screen.findByText('Sold out')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Checkout' })).toBeDisabled()
})

test('a cash order goes to the order page and empties the cart', async () => {
  const user = await openCheckout()

  await user.click(placeOrderButton())

  expect(await screen.findByRole('heading', { name: 'Order #5' })).toBeInTheDocument()
  expect(screen.getByText('Preparing')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Pay now' })).not.toBeInTheDocument()
  await waitFor(() => expect(screen.queryByText(/Cart \(/)).not.toBeInTheDocument())
  expect(backend.calls).toEqual([
    {
      path: '/orders',
      key: expect.any(String),
      body: {
        paymentMethod: 'COD',
        recipient: { name: 'Alice Nguyen', phone: '0901234567', address: '1 Test Street' },
      },
    },
  ])
})

test('trying again after a lost answer keeps the key, so there is only one order', async () => {
  const keys: (string | null)[] = []
  server.use(
    http.post(
      '/api/orders',
      ({ request }) => {
        keys.push(request.headers.get('Idempotency-Key'))
        return HttpResponse.error()
      },
      { once: true },
    ),
  )
  const user = await openCheckout()

  await user.click(placeOrderButton())
  await screen.findByText('An error occurred. Please try again later')
  await user.click(placeOrderButton())

  await screen.findByRole('heading', { name: 'Order #5' })
  expect(keys[0]).toBeTruthy()
  expect(backend.calls.map((call) => call.key)).toEqual(keys)
  // The next order needs a new key.
  expect(localStorage).toHaveLength(0)
})

test('changing the cart starts a new order with a new key', async () => {
  startSession()
  backend.quantities.set(1, 1)
  localStorage.setItem('checkoutKey', 'old-key')
  const user = renderApp()
  await screen.findByText(/Cart \(1\)/)

  await user.click(screen.getByRole('button', { name: 'Add Chuột không dây to cart' }))

  await screen.findByText(/Cart \(2\)/)
  expect(localStorage.getItem('checkoutKey')).toBeNull()
})

test('checkout shows the phone error under the field', async () => {
  server.use(
    http.post('/api/orders', () =>
      problem(400, 'Some fields are invalid', { 'recipient.phone': ['must be 10 digits and start with 0'] }),
    ),
  )
  const user = await openCheckout()

  await user.click(placeOrderButton())

  await waitFor(() =>
    expect(screen.getByLabelText('Phone')).toHaveAccessibleDescription('must be 10 digits and start with 0'),
  )
})

test('pays a bank transfer order', async () => {
  startSession()
  backend.order = newOrder()
  const user = renderApp('/orders/5')

  expect(await screen.findByText(/^1[45]:\d\d$/)).toBeInTheDocument()
  await user.click(await screen.findByRole('button', { name: 'Pay now' }))

  expect(await screen.findByText('Paid')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Pay now' })).not.toBeInTheDocument()
  expect(backend.calls).toEqual([
    { path: '/simulator/transfers', key: null, body: { orderId: 5, amount: 500_000 } },
  ])
})

test('an order that is too old cannot be paid', async () => {
  startSession()
  backend.order = newOrder({ expiresAt: '2026-01-01T00:00:00Z' })
  renderApp('/orders/5')

  expect(await screen.findByText(/The time to pay is over/)).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Pay now' })).not.toBeInTheDocument()
})

test('cancels an order only after a confirmation', async () => {
  const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
  startSession()
  backend.order = newOrder()
  const user = renderApp('/orders/5')

  await user.click(await screen.findByRole('button', { name: 'Cancel order' }))
  expect(backend.order.status).toBe('PENDING')
  await user.click(screen.getByRole('button', { name: 'Cancel order' }))

  expect(await screen.findByText('Cancelled')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Cancel order' })).not.toBeInTheDocument()
  expect(confirm).toHaveBeenCalledTimes(2)
})

test('a shipped order cannot be cancelled', async () => {
  startSession()
  backend.order = newOrder({ status: 'PAID', shipment: { status: 'SHIPPING' } })
  renderApp('/orders/5')

  expect(await screen.findByText('On the way')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Cancel order' })).not.toBeInTheDocument()
})
