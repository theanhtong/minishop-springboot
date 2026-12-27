import { screen, waitFor } from '@testing-library/react'
import { http } from 'msw'
import { expect, test } from 'vitest'
import { backend, endSession, expireAccessToken, problem, server, startSession } from './fakeBackend.ts'
import { renderApp } from './renderApp.tsx'

async function fillLogin(user: ReturnType<typeof renderApp>, password: string) {
  await user.type(await screen.findByLabelText('Email'), 'alice@example.com')
  await user.type(screen.getByLabelText('Password'), password)
  await user.click(screen.getByRole('button', { name: 'Login' }))
}

test('visitors see the products, and come back to the same page after the login', async () => {
  const user = renderApp()

  await user.click(await screen.findByRole('link', { name: /Chuột không dây/ }))
  expect(await screen.findByText('100 in stock')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Add Chuột không dây to cart' }))
  await fillLogin(user, 'password123')

  expect(await screen.findByRole('heading', { name: 'Chuột không dây' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Logout' })).toBeInTheDocument()
  // Needed to stay logged in after a page reload
  expect(sessionStorage.getItem('refreshToken')).toBe(backend.refreshToken)
})

test('a wrong password shows the reason and stays on the login page', async () => {
  const user = renderApp('/login')
  await fillLogin(user, 'wrong')
  expect(await screen.findByText('Invalid email or password')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Login' })).toBeEnabled()
})

test.each(['/cart', '/checkout', '/orders', '/orders/5', '/admin/products', '/admin/orders', '/admin/events'])(
  '%s needs a login',
  async (path) => {
    renderApp(path)
    expect(await screen.findByRole('button', { name: 'Login' })).toBeInTheDocument()
  },
)

test('requests that fail together share one token refresh', async () => {
  startSession()
  backend.quantities.set(1, 1)
  const user = renderApp('/orders')
  await screen.findByText('You have no orders yet.')
  await screen.findByText(/Cart \(1\)/)
  backend.refreshCalls = 0
  expireAccessToken()

  await user.click(screen.getByRole('link', { name: /Cart/ }))
  await user.click(screen.getByRole('link', { name: 'My orders' }))

  await waitFor(() => expect(screen.getByText('You have no orders yet.')).toBeInTheDocument())
  expect(backend.refreshCalls).toBe(1)
})

test('a session that was ended elsewhere goes to the login page', async () => {
  startSession()
  const user = renderApp()
  await screen.findByRole('button', { name: 'Logout' })
  endSession()

  await user.click(screen.getByRole('link', { name: 'My orders' }))

  expect(await screen.findByRole('button', { name: 'Login' })).toBeInTheDocument()
  expect(await screen.findByText('Your session has ended')).toBeInTheDocument()
  expect(sessionStorage).toHaveLength(0)
})

test('logout goes to the products, also for the next user', async () => {
  startSession()
  const user = renderApp('/orders')

  await user.click(await screen.findByRole('button', { name: 'Logout' }))

  expect(await screen.findByRole('link', { name: 'Login' })).toBeInTheDocument()
  expect(await screen.findByText('Chuột không dây')).toBeInTheDocument()
  expect(sessionStorage).toHaveLength(0)

  await user.click(screen.getByRole('link', { name: 'Login' }))
  await fillLogin(user, 'password123')
  expect(await screen.findByRole('heading', { name: 'Products' })).toBeInTheDocument()
})

test('register shows each error under its field', async () => {
  server.use(
    http.post('/api/auth/register', () =>
      problem(400, 'Some fields are invalid', { password: ['size must be between 8 and 72'] }),
    ),
  )
  const user = renderApp('/register')

  await user.type(screen.getByLabelText('Full name'), 'Alice')
  await user.type(screen.getByLabelText('Email'), 'alice@example.com')
  await user.type(screen.getByLabelText('Password'), 'short')
  await user.click(screen.getByRole('button', { name: 'Create account' }))

  await waitFor(() =>
    expect(screen.getByLabelText('Password')).toHaveAccessibleDescription('size must be between 8 and 72'),
  )
})
