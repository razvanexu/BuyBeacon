import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, test, vi } from 'vitest'
import { App } from './App'
import { failure, json, serve } from './test/server'

const company = {
  id: 1,
  name: 'Lactate SRL',
  email: 'firma@example.com',
  enabled: true,
  stockDays: null,
  createdAt: '2026-12-30T10:00:00Z',
}

function open(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
}

async function logIn(email = 'firma@example.com') {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Email'), email)
  await user.type(screen.getByLabelText('Parolă'), 'parola-buna')
  await user.click(screen.getByRole('button', { name: 'Conectează-te' }))
  return user
}

test('a page that cannot be shown says so instead of staying blank', async () => {
  const log = vi.spyOn(console, 'error').mockImplementation(() => undefined)
  sessionStorage.setItem('session:firma', 'abc')
  serve({
    'GET /api/company/me': () => json(company),
    'GET /api/company/stores': () => json([{ id: 4 }, { id: 5 }]),
  })
  open('/firma')

  expect(await screen.findByRole('alert')).toHaveTextContent('Pagina nu a putut fi afișată')
  expect(screen.getByRole('button', { name: 'Reîncarcă pagina' })).toBeInTheDocument()
  log.mockRestore()
})

describe('the company section', () => {
  test('is the first page and opens after login', async () => {
    const calls = serve({
      'POST /api/company/auth/login': () => json({ token: 'abc' }),
      'GET /api/company/me': () => json(company),
      'GET /api/company/stores': () => json([]),
    })
    open('/')
    expect(screen.getByText('Portal pentru firme')).toBeInTheDocument()

    await logIn()

    expect(await screen.findByRole('heading', { name: 'Lactate SRL' })).toBeInTheDocument()
    expect(document.title).toBe('Portal pentru firme · BuyBeacon')
    expect(calls[0]?.body).toEqual({ email: 'firma@example.com', password: 'parola-buna' })
    expect(calls[1]).toMatchObject({ path: '/api/company/me', token: 'abc' })
  })

  test('stays open after a reload, until logout', async () => {
    sessionStorage.setItem('session:firma', 'abc')
    serve({
      'GET /api/company/me': () => json(company),
      'GET /api/company/stores': () => json([]),
    })
    open('/firma')
    await screen.findByRole('heading', { name: 'Lactate SRL' })

    await userEvent.click(screen.getByRole('button', { name: 'Deconectare' }))

    expect(screen.getByRole('button', { name: 'Conectează-te' })).toBeInTheDocument()
    expect(sessionStorage.getItem('session:firma')).toBeNull()
  })

  test('asks for the login again when the session ends', async () => {
    sessionStorage.setItem('session:firma', 'old')
    serve({
      'GET /api/company/me': () => failure(401, 'LOGIN_REQUIRED'),
      'GET /api/company/stores': () => failure(401, 'LOGIN_REQUIRED'),
    })

    open('/firma')

    expect(
      await screen.findByText('Sesiunea a expirat. Conectează-te din nou.'),
    ).toBeInTheDocument()
    expect(sessionStorage.getItem('session:firma')).toBeNull()
  })

  test('can be loaded again after a network error', async () => {
    sessionStorage.setItem('session:firma', 'abc')
    let isOnline = false
    serve({
      'GET /api/company/me': () => (isOnline ? json(company) : new TypeError('Failed to fetch')),
      'GET /api/company/stores': () => json([]),
    })
    open('/firma')
    expect(await screen.findByRole('alert')).toHaveTextContent('Verifică internetul.')

    isOnline = true
    await userEvent.click(screen.getByRole('button', { name: 'Încearcă din nou' }))

    expect(await screen.findByRole('heading', { name: 'Lactate SRL' })).toBeInTheDocument()
  })

  test('says why the login failed and can be tried again', async () => {
    serve({ 'POST /api/company/auth/login': () => failure(401, 'INVALID_CREDENTIALS') })
    open('/firma')

    await logIn()

    expect(await screen.findByRole('alert')).toHaveTextContent('Email sau parolă greșită.')
    expect(screen.getByRole('button', { name: 'Conectează-te' })).toBeEnabled()
  })
})

describe('the admin section', () => {
  test('refuses an account that is not an admin', async () => {
    serve({
      'POST /api/auth/login': () => json({ token: 'user' }),
      'GET /api/admin/settings': () => failure(403, 'ACCESS_DENIED'),
    })
    open('/admin')

    await logIn('ana@example.com')

    expect(await screen.findByRole('alert')).toHaveTextContent('Contul nu are acces aici.')
    expect(sessionStorage.getItem('session:admin')).toBeNull()
  })

  test('has its own session', async () => {
    sessionStorage.setItem('session:firma', 'company')
    serve({
      'POST /api/auth/login': () => json({ token: 'admin' }),
      'GET /api/admin/settings': () => json({ highStockHours: 168 }),
      'GET /api/admin/companies': () => json([]),
    })
    open('/admin')

    await logIn('admin@example.com')

    expect(await screen.findByRole('heading', { name: 'Firme' })).toBeInTheDocument()
    expect(sessionStorage.getItem('session:admin')).toBe('admin')
    expect(sessionStorage.getItem('session:firma')).toBe('company')
  })
})

test('an unknown address says so', () => {
  open('/altceva')

  expect(screen.getByRole('heading', { name: 'Pagina nu există' })).toBeInTheDocument()
  expect(screen.getByRole('link')).toHaveAttribute('href', '/firma')
})
