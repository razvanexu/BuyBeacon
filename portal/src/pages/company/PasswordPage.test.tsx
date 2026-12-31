import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, expect, test, vi } from 'vitest'
import { App } from '../../App'
import { failure, json, serve } from '../../test/server'

const LINK = '/firma/parola#cod-din-email'
const SET = 'POST /api/company/auth/password'

function open(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
  return userEvent.setup()
}

async function choosePassword(user: ReturnType<typeof open>, again = 'parola-buna') {
  await user.type(screen.getByLabelText('Parolă'), 'parola-buna')
  await user.type(screen.getByLabelText('Încă o dată'), again)
  await user.click(screen.getByRole('button', { name: 'Salvează parola' }))
}

afterEach(() => vi.unstubAllGlobals())

test('the emailed link sets the password and logs in', async () => {
  sessionStorage.setItem('session:firma', 'alt-cont')
  const calls = serve({
    [SET]: () => json({ token: 'nou' }),
    'GET /api/company/me': () => json({ name: 'Lactate SRL', email: 'ana@example.com', role: 'MANAGER' }),
    'GET /api/company/stores': () => json([]),
  })
  const user = open(LINK)

  await choosePassword(user)

  expect(await screen.findByText('Nu ai niciun magazin deocamdată.')).toBeInTheDocument()
  expect(calls[0]).toMatchObject({
    token: null,
    body: { token: 'cod-din-email', password: 'parola-buna' },
  })
  expect(calls[1]).toMatchObject({ path: '/api/company/me', token: 'nou' })
})

test('two different passwords are not sent', async () => {
  const calls = serve({})
  const user = open(LINK)

  await choosePassword(user, 'alta-parola')

  expect(await screen.findByRole('alert')).toHaveTextContent('Parolele nu sunt la fel.')
  expect(calls).toHaveLength(0)
})

test('an old link leads to a new one', async () => {
  const calls = serve({
    [SET]: () => failure(400, 'INVALID_LINK'),
    'POST /api/company/auth/password-link': () => new Response(null, { status: 202 }),
  })
  const user = open(LINK)
  await choosePassword(user)
  expect(await screen.findByRole('alert')).toHaveTextContent('Linkul nu mai e valabil.')

  await user.click(screen.getByRole('link', { name: 'Trimite-mi alt link' }))
  await user.type(screen.getByLabelText('Email'), 'ana@example.com')
  await user.click(screen.getByRole('button', { name: 'Trimite-mi un link' }))

  expect(await screen.findByText(/Dacă ana@example.com are cont/)).toBeInTheDocument()
  expect(calls[1]?.body).toEqual({ email: 'ana@example.com' })
})

test('a forgotten password starts from the login page of companies', async () => {
  serve({})
  const user = open('/firma')

  await user.click(screen.getByRole('link', { name: 'Ai uitat parola?' }))

  expect(screen.getByRole('heading', { name: 'Parolă nouă' })).toBeInTheDocument()
})
