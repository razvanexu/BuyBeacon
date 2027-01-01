import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { App } from '../../App'
import type { Manager, Store } from '../../api/types'
import { type Call, failure, json, serve } from '../../test/server'

vi.mock('./StoreMap', () => ({ StoreMap: () => null }))

const admin = { name: 'Lactate SRL', email: 'firma@example.com', role: 'ADMIN' }
const ana: Manager = {
  id: 9,
  name: 'Ana Pop',
  email: 'ana@example.com',
  phone: '0722 000 000',
  enabled: true,
  passwordSet: true,
}
const store: Store = {
  id: 4,
  name: 'Colț',
  address: 'Strada Lungă 1',
  latitude: 44.4,
  longitude: 26.1,
  shopId: null,
  manager: { id: 9, name: 'Ana Pop' },
  status: 'ACTIVE',
  disabledReason: null,
  version: 3,
  locationVersion: 0,
  productsOutdated: false,
  hasProducts: false,
  productsUploadedAt: null,
  apiKeyCreatedAt: null,
  createdAt: '2026-12-31T10:00:00Z',
  updatedAt: '2026-12-31T10:00:00Z',
}

function open(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
  return userEvent.setup()
}

function changesIn(calls: Call[]) {
  return calls.filter((call) => call.method !== 'GET')
}

beforeEach(() => sessionStorage.setItem('session:firma', 'abc'))
afterEach(() => vi.unstubAllGlobals())

describe('the managers of a company', () => {
  function serveManagers(managers: Manager[], changes: Parameters<typeof serve>[0] = {}) {
    return serve({
      'GET /api/company/me': () => json(admin),
      'GET /api/company/managers': () => json(managers),
      'GET /api/company/stores': () => json([store]),
      ...changes,
    })
  }

  test('a new one gets a link and shows that the password is missing', async () => {
    const managers: Manager[] = []
    const calls = serveManagers(managers, {
      'POST /api/company/managers': () => {
        managers.push({ ...ana, phone: null, passwordSet: false })
        return json(managers[0], 201)
      },
    })
    const user = open('/firma/responsabili')
    expect(await screen.findByText('Nu ai niciun responsabil.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Responsabil nou' }))
    await user.type(screen.getByLabelText('Numele responsabilului'), 'Ana Pop')
    await user.type(screen.getByLabelText('Emailul responsabilului'), 'ana@example.com')
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByText('Am trimis un link la ana@example.com.')).toBeInTheDocument()
    const card = within(await screen.findByRole('article', { name: 'Ana Pop' }))
    expect(card.getByText('Fără parolă încă')).toBeInTheDocument()
    expect(card.getByText('Magazine: Colț')).toBeInTheDocument()
    expect(card.getByRole('button', { name: 'Retrimite linkul' })).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toEqual({
      name: 'Ana Pop',
      email: 'ana@example.com',
      phone: '',
    })
  })

  test('an email already used keeps the form open', async () => {
    serveManagers([], { 'POST /api/company/managers': () => failure(409, 'EMAIL_ALREADY_USED') })
    const user = open('/firma/responsabili')
    await user.click(await screen.findByRole('button', { name: 'Responsabil nou' }))
    await user.type(screen.getByLabelText('Numele responsabilului'), 'Ana Pop')
    await user.type(screen.getByLabelText('Emailul responsabilului'), 'ana@example.com')

    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Emailul este deja folosit.')
    expect(screen.getByLabelText('Numele responsabilului')).toHaveValue('Ana Pop')
  })

  test('one is changed, and told when the email is new', async () => {
    let current = ana
    const calls = serveManagers([], {
      'GET /api/company/managers': () => json([current]),
      'PATCH /api/company/managers/9': (call) => {
        current = { ...current, ...(call.body as Partial<Manager>) }
        return json(current)
      },
    })
    const user = open('/firma/responsabili')
    const card = within(await screen.findByRole('article', { name: 'Ana Pop' }))
    expect(card.getByText('0722 000 000')).toBeInTheDocument()
    expect(card.queryByRole('button', { name: 'Retrimite linkul' })).not.toBeInTheDocument()

    await user.click(card.getByRole('button', { name: 'Modifică' }))
    await user.type(screen.getByLabelText('Numele responsabilului'), 'escu')
    await user.click(screen.getByRole('button', { name: 'Salvează' }))
    expect(await screen.findByText('„Ana Popescu” a fost salvat.')).toBeInTheDocument()

    await user.click(await screen.findByRole('button', { name: 'Modifică' }))
    await user.clear(screen.getByLabelText('Emailul responsabilului'))
    await user.type(screen.getByLabelText('Emailul responsabilului'), 'alta@example.com')
    await user.click(screen.getByRole('button', { name: 'Salvează' }))
    expect(await screen.findByText('Am trimis un link la alta@example.com.')).toBeInTheDocument()
    expect(changesIn(calls).map((call) => call.body)).toEqual([
      { name: 'Ana Popescu' },
      { email: 'alta@example.com' },
    ])
  })

  test('the same email written with capitals does not send a link', async () => {
    serveManagers([ana], { 'PATCH /api/company/managers/9': () => json(ana) })
    const user = open('/firma/responsabili')
    await user.click(await screen.findByRole('button', { name: 'Modifică' }))
    await user.clear(screen.getByLabelText('Emailul responsabilului'))
    await user.type(screen.getByLabelText('Emailul responsabilului'), 'Ana@example.com')

    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByText('„Ana Pop” a fost salvat.')).toBeInTheDocument()
  })

  test('one is disabled only after a second click, and can be active again', async () => {
    let enabled = true
    const calls = serveManagers([], {
      'GET /api/company/managers': () => json([{ ...ana, enabled }]),
      'PATCH /api/company/managers/9': (call) => {
        enabled = (call.body as Manager).enabled
        return json({ ...ana, enabled })
      },
    })
    const user = open('/firma/responsabili')
    await user.click(await screen.findByRole('button', { name: 'Dezactivează' }))
    expect(screen.getByText('Nu mai poate intra în portal.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Dezactivează responsabilul' }))
    expect(await screen.findByText('Dezactivat')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Activează' }))

    expect(await screen.findByRole('button', { name: 'Dezactivează' })).toBeInTheDocument()
    expect(changesIn(calls).map((call) => call.body)).toEqual([{ enabled: false }, { enabled: true }])
  })
})

describe('the manager of a store', () => {
  const places = {
    'GET /api/company/me': () => json(admin),
    'GET /api/company/stores': () => json([store]),
    'GET /api/company/stores/4/products': () =>
      json({ locationVersion: 0, productsUploadedAt: null, products: [] }),
    'GET /api/company/map/shops?latitude=44.4&longitude=26.1': () => json([]),
  }
  const dan = { ...ana, id: 10, name: 'Dan Ion', email: 'dan@example.com' }

  test('is chosen in the form of the store', async () => {
    const calls = serve({
      ...places,
      'GET /api/company/managers': () => json([ana, dan, { ...ana, id: 11, name: 'Vlad', enabled: false }]),
      'PUT /api/company/stores/4': () => json({ ...store, version: 4 }),
    })
    const user = open('/firma/magazine/4')
    const choice = await screen.findByLabelText('Responsabil')
    expect(choice).toHaveDisplayValue('Ana Pop')
    expect(screen.queryByRole('option', { name: /Vlad/ })).not.toBeInTheDocument()

    await user.selectOptions(choice, 'Dan Ion')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByText('„Colț” a fost salvat.')).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toMatchObject({ managerId: 10, version: 3 })
  })

  test('can be added there, and is not added twice if the store is not saved', async () => {
    let isBroken = true
    const calls = serve({
      ...places,
      'GET /api/company/managers': () => json([ana]),
      'POST /api/company/managers': () => json(dan, 201),
      'PUT /api/company/stores/4': () =>
        isBroken ? failure(409, 'STORE_ALREADY_CLAIMED') : json({ ...store, version: 4 }),
    })
    const user = open('/firma/magazine/4')
    await user.selectOptions(await screen.findByLabelText('Responsabil'), 'Responsabil nou...')
    await user.type(screen.getByLabelText('Numele responsabilului'), 'Dan Ion')
    await user.type(screen.getByLabelText('Emailul responsabilului'), 'dan@example.com')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('deja al altei firme')
    expect(screen.getByLabelText('Responsabil')).toHaveDisplayValue('Dan Ion')

    isBroken = false
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(
      await screen.findByText('„Colț” a fost salvat. Am trimis un link la dan@example.com.'),
    ).toBeInTheDocument()
    expect(changesIn(calls).map((call) => call.method)).toEqual(['POST', 'PUT', 'PUT'])
    expect(changesIn(calls)[2]?.body).toMatchObject({ managerId: 10 })
  })

  test('changed meanwhile by somebody else is not put back', async () => {
    let current = store
    const calls = serve({
      ...places,
      'GET /api/company/stores': () => json([current]),
      'GET /api/company/managers': () => json([ana, dan]),
      'PUT /api/company/stores/4': (call) => {
        if ((call.body as Store).version === 4) return json({ ...current, version: 5 })
        current = { ...store, version: 4, manager: { id: 10, name: 'Dan Ion' } }
        return failure(409, 'STORE_CHANGED')
      },
    })
    const user = open('/firma/magazine/4')
    await screen.findByLabelText('Responsabil')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('s-a schimbat între timp')
    expect(screen.getByLabelText('Responsabil')).toHaveDisplayValue('Dan Ion')

    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(2))
    expect(changesIn(calls)[1]?.body).toMatchObject({ managerId: 10, version: 4 })
  })

  test('sees only stores and products', async () => {
    serve({ ...places, 'GET /api/company/me': () => json({ ...admin, role: 'MANAGER' }) })
    open('/firma')

    const card = within(await screen.findByRole('article', { name: 'Colț' }))
    expect(await screen.findByLabelText('Fișier CSV')).toBeInTheDocument()
    expect(card.queryByRole('link', { name: 'Modifică' })).not.toBeInTheDocument()
    expect(card.queryByRole('button', { name: 'Șterge' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Magazin nou' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Responsabili' })).not.toBeInTheDocument()
  })

  test.each(['responsabili', 'magazin-nou', 'magazine/4'])('cannot open %s', async (page) => {
    serve({ ...places, 'GET /api/company/me': () => json({ ...admin, role: 'MANAGER' }) })
    open(`/firma/${page}`)

    expect(await screen.findByRole('heading', { name: 'Pagina nu există' })).toBeInTheDocument()
  })
})
