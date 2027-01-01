import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, test } from 'vitest'
import { App } from '../../App'
import type { Company, CompanyStore } from '../../api/types'
import { type Call, failure, json, serve } from '../../test/server'

function companyStore(id: number, name: string, changes: Partial<CompanyStore['store']> = {}) {
  return {
    companyId: 1,
    companyName: 'Lactate SRL',
    companyEnabled: true,
    store: {
      id,
      name,
      address: 'Strada Lungă 1',
      latitude: 44.4268,
      longitude: 26.1025,
      shopId: null,
      manager: null,
      status: 'ACTIVE',
      disabledReason: null,
      version: 3,
      locationVersion: 0,
      productsOutdated: false,
      hasProducts: false,
      productsUploadedAt: null,
      apiKeyCreatedAt: null,
      createdAt: '2026-12-30T10:00:00Z',
      updatedAt: '2026-12-30T10:00:00Z',
      ...changes,
    },
  } satisfies CompanyStore
}

const company: Company = {
  id: 7,
  name: 'Lactate SRL',
  email: 'lactate@example.com',
  passwordSet: true,
  enabled: true,
  stockDays: 30,
  createdAt: '2026-12-30T10:00:00Z',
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

const network = {
  'GET /api/admin/stores': () => json([]),
  'GET /api/admin/companies/7/managers': () => json([]),
}

beforeEach(() => sessionStorage.setItem('session:admin', 'admin'))

describe('stores', () => {
  test('one is disabled with a reason and can be active again', async () => {
    let version = 3
    let state: Partial<CompanyStore['store']> = {}
    const calls = serve({
      'GET /api/admin/stores': () => json([companyStore(1, 'Colț', { ...state, version })]),
      'PATCH /api/admin/stores/1/status': (call) => {
        const { status, reason } = call.body as { status: 'ACTIVE' | 'DISABLED'; reason?: string }
        state = { status, disabledReason: reason ?? null }
        version++
        return json(companyStore(1, 'Colț', state))
      },
    })
    const user = open('/admin/magazine')
    const card = within(await screen.findByRole('article', { name: 'Colț' }))
    expect(card.getByText('Activ')).toBeInTheDocument()
    expect(card.getByText('Magazin nou, nu era pe hartă')).toBeInTheDocument()

    await user.click(card.getByRole('button', { name: 'Dezactivează...' }))
    await user.click(card.getByRole('button', { name: 'Dezactivează' }))
    expect(changesIn(calls)).toHaveLength(0)
    await user.type(card.getByLabelText(/De ce îl dezactivezi/), 'Adresa nu există')
    await user.click(card.getByRole('button', { name: 'Dezactivează' }))

    expect(await screen.findByText('Dezactivat')).toBeInTheDocument()
    expect(screen.getByText('Motiv: Adresa nu există')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Activează' }))

    expect(await screen.findByText('Activ')).toBeInTheDocument()
    expect(changesIn(calls)[0]).toMatchObject({ token: 'admin' })
    expect(changesIn(calls).map((call) => call.body)).toEqual([
      { status: 'DISABLED', reason: 'Adresa nu există', version: 3 },
      { status: 'ACTIVE', version: 4 },
    ])
  })

  test('one changed meanwhile is read again before the next decision', async () => {
    let version = 3
    const calls = serve({
      'GET /api/admin/stores': () =>
        json([companyStore(1, 'Colț', { status: 'DISABLED', disabledReason: 'Dublură', version })]),
      'PATCH /api/admin/stores/1/status': () => {
        version = 4
        return failure(409, 'STORE_CHANGED')
      },
    })
    const user = open('/admin/magazine')

    await user.click(await screen.findByRole('button', { name: 'Activează' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('s-a schimbat între timp')
    await user.click(screen.getByRole('button', { name: 'Activează' }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(2))
    expect(changesIn(calls)[1]?.body).toEqual({ status: 'ACTIVE', version: 4 })
  })

  test('a place taken by another store says which one', async () => {
    const shopId = 'osm:node:5'
    const disabled = companyStore(1, 'Colț', {
      shopId,
      status: 'DISABLED',
      disabledReason: 'Dublură',
    })
    const holder = { ...companyStore(2, 'Vechi', { shopId }), companyName: 'Pâine SA' }
    serve({
      'GET /api/admin/stores': () => json([disabled, holder]),
      'PATCH /api/admin/stores/1/status': () => failure(409, 'STORE_ALREADY_CLAIMED'),
    })
    const user = open('/admin/magazine')

    await user.click(await screen.findByRole('button', { name: 'Activează' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'deja al firmei Pâine SA, magazinul „Vechi”',
    )
    expect(screen.getAllByRole('link', { name: 'Magazinul din OpenStreetMap' })[0]).toHaveAttribute(
      'href',
      'https://www.openstreetmap.org/node/5',
    )
  })

  test('one of a disabled company says so', async () => {
    serve({
      'GET /api/admin/stores': () => json([{ ...companyStore(2, 'Vechi'), companyEnabled: false }]),
    })
    open('/admin/magazine')

    const card = within(await screen.findByRole('article', { name: 'Vechi' }))
    expect(card.getByText('Firmă dezactivată')).toBeInTheDocument()
  })

  test('says when there are none', async () => {
    serve({ 'GET /api/admin/stores': () => json([]) })
    open('/admin/magazine')

    expect(await screen.findByText('Nu există magazine.')).toBeInTheDocument()
  })
})

describe('companies', () => {
  const settings = { 'GET /api/admin/settings': () => json({ highStockHours: 168 }) }
  const emails = { 'GET /api/auth/options': () => json({ accountEmailsEnabled: true }) }
  const noEmails = { 'GET /api/auth/options': () => json({ accountEmailsEnabled: false }) }

  test('a new one gets a link by email', async () => {
    const created = { ...company, passwordSet: false }
    const companies: Company[] = []
    const calls = serve({
      ...settings,
      ...emails,
      'GET /api/admin/companies': () => json(companies),
      'POST /api/admin/companies': () => {
        companies.push(created)
        return json(created, 201)
      },
    })
    const user = open('/admin')
    expect(await screen.findByText('Nu există firme.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Firmă nouă' }))
    await user.type(await screen.findByLabelText('Numele firmei'), 'Lactate SRL')
    expect(screen.queryByLabelText('Parolă')).not.toBeInTheDocument()
    await user.type(screen.getByLabelText('Emailul adminului ei'), 'lactate@example.com')
    await user.click(screen.getByRole('button', { name: 'Creează' }))

    expect(
      await screen.findByText(
        'Firma „Lactate SRL” a fost creată. Am trimis un link la lactate@example.com.',
      ),
    ).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'Lactate SRL' })).toBeInTheDocument()
    expect(screen.getByText('Fără parolă încă')).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toEqual({
      name: 'Lactate SRL',
      email: 'lactate@example.com',
    })
  })

  test('a new one gets a generated password while emails are off', async () => {
    const calls = serve({
      ...settings,
      ...noEmails,
      'GET /api/admin/companies': () => json([company]),
      'POST /api/admin/companies': () => json(company, 201),
    })
    const user = open('/admin/firme')

    await user.click(await screen.findByRole('button', { name: 'Firmă nouă' }))
    await user.type(await screen.findByLabelText('Numele firmei'), 'Lactate SRL')
    await user.type(screen.getByLabelText('Emailul adminului ei'), 'lactate@example.com')
    await user.click(screen.getByRole('button', { name: 'Generează o parolă' }))
    const password = screen.getByLabelText<HTMLInputElement>('Parolă').value
    await user.click(screen.getByRole('button', { name: 'Creează' }))

    expect(await screen.findByText('Firma „Lactate SRL” a fost creată.')).toBeInTheDocument()
    expect(password).toMatch(/^[a-z2-9]{16}$/)
    expect(changesIn(calls)[0]?.body).toEqual({
      name: 'Lactate SRL',
      email: 'lactate@example.com',
      password,
    })
  })

  test('a used email keeps the form open', async () => {
    serve({
      ...settings,
      ...emails,
      'GET /api/admin/companies': () => json([]),
      'POST /api/admin/companies': () => failure(409, 'EMAIL_ALREADY_USED'),
    })
    const user = open('/admin/firme')
    await user.click(await screen.findByRole('button', { name: 'Firmă nouă' }))
    await user.type(await screen.findByLabelText('Numele firmei'), 'Lactate SRL')
    await user.type(screen.getByLabelText('Emailul adminului ei'), 'lactate@example.com')

    await user.click(screen.getByRole('button', { name: 'Creează' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Emailul este deja folosit.')
    expect(screen.getByLabelText('Numele firmei')).toHaveValue('Lactate SRL')
  })

  test('the general limit for old stock is set in days', async () => {
    const calls = serve({
      ...settings,
      'GET /api/admin/companies': () => json([]),
      'PATCH /api/admin/settings': () => json({ highStockHours: 336 }),
    })
    const user = open('/admin/firme')
    const days = await screen.findByLabelText('După câte zile')
    expect(days).toHaveValue(7)

    await user.clear(days)
    await user.type(days, '14')
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByText('Termenul a fost salvat.')).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toEqual({ highStockHours: 336 })
  })

  test('an empty limit means the general one', async () => {
    const calls = serve({
      ...network,
      ...emails,
      'GET /api/admin/companies': () => json([company]),
      'PATCH /api/admin/companies/7': () => json({ ...company, stockDays: null }),
    })
    const user = open('/admin/firme/7')
    const days = await screen.findByLabelText('Stoc vechi după (zile)')
    expect(days).toHaveValue(30)

    await user.clear(days)
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByText('Datele au fost salvate.')).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toEqual({ name: 'Lactate SRL', stockDays: 0 })
  })

  test('one shows its stores and managers', async () => {
    const own = companyStore(1, 'Colț', { manager: { id: 9, name: 'Ana Pop' } })
    const other = companyStore(2, 'Piață')
    const ana = { id: 9, name: 'Ana Pop', email: 'ana@example.com', phone: '0722 000 000' }
    serve({
      ...emails,
      'GET /api/admin/companies': () => json([company]),
      'GET /api/admin/stores': () => json([{ ...own, companyId: 7 }, other]),
      'GET /api/admin/companies/7/managers': () =>
        json([{ ...ana, enabled: true, passwordSet: false }]),
    })
    open('/admin/firme/7')

    const stores = within(await screen.findByRole('region', { name: 'Magazine' }))
    expect(stores.getByRole('heading', { name: 'Magazine (1)' })).toBeInTheDocument()
    expect(stores.getByText('Responsabil: Ana Pop')).toBeInTheDocument()
    expect(stores.queryByText('Piață')).not.toBeInTheDocument()
    const managers = within(screen.getByRole('region', { name: 'Responsabili' }))
    expect(managers.getByText('ana@example.com · 0722 000 000')).toBeInTheDocument()
    expect(managers.getByText('Fără parolă încă')).toBeInTheDocument()
  })

  test('one can be changed even when its stores cannot be read', async () => {
    serve({
      ...emails,
      ...network,
      'GET /api/admin/companies': () => json([company]),
      'GET /api/admin/stores': () => failure(500, 'INTERNAL_ERROR'),
    })
    open('/admin/firme/7')

    expect(await screen.findByRole('button', { name: 'Dezactivează firma' })).toBeEnabled()
    expect(await screen.findByRole('alert')).toBeInTheDocument()
  })

  test('disabled one is seen on its stores at once', async () => {
    let companyEnabled = true
    serve({
      ...emails,
      ...network,
      'GET /api/admin/companies': () => json([{ ...company, enabled: companyEnabled }]),
      'GET /api/admin/stores': () =>
        json([{ ...companyStore(1, 'Colț'), companyId: 7, companyEnabled }]),
      'PATCH /api/admin/companies/7': () => {
        companyEnabled = false
        return json(company)
      },
    })
    const user = open('/admin/firme/7')

    await user.click(await screen.findByRole('button', { name: 'Dezactivează firma' }))
    await user.click(screen.getByRole('button', { name: 'Dezactivează' }))

    expect(await screen.findByText('Firmă dezactivată')).toBeInTheDocument()
  })

  test('a new email gets a link, which can be sent again', async () => {
    let current = company
    const calls = serve({
      ...network,
      ...emails,
      'GET /api/admin/companies': () => json([current]),
      'PUT /api/admin/companies/7/email': () => {
        current = { ...company, email: 'corect@example.com', passwordSet: false }
        return json(current)
      },
      'POST /api/admin/companies/7/password-link': () => failure(429, 'TOO_MANY_ATTEMPTS'),
    })
    const user = open('/admin/firme/7')
    const email = await screen.findByLabelText('Emailul adminului firmei')
    expect(screen.queryByLabelText('Parolă nouă')).not.toBeInTheDocument()

    await user.clear(email)
    await user.type(email, 'corect@example.com')
    await user.click(screen.getByRole('button', { name: 'Schimbă emailul' }))
    expect(
      await screen.findByText('Am trimis un link la corect@example.com.'),
    ).toBeInTheDocument()

    await user.click(await screen.findByRole('button', { name: 'Retrimite linkul' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Prea multe încercări')
    expect(changesIn(calls)[0]?.body).toEqual({ email: 'corect@example.com' })
  })

  test('a new password is sent once and leaves the page', async () => {
    const calls = serve({
      ...network,
      ...noEmails,
      'GET /api/admin/companies': () => json([company]),
      'PATCH /api/admin/companies/7': () => json(company),
    })
    const user = open('/admin/firme/7')
    await user.type(await screen.findByLabelText('Parolă nouă'), 'alta-parola')

    await user.click(screen.getByRole('button', { name: 'Schimbă parola' }))

    expect(await screen.findByText('Parola a fost schimbată.')).toBeInTheDocument()
    expect(screen.getByLabelText('Parolă nouă')).toHaveValue('')
    expect(changesIn(calls)[0]?.body).toEqual({ password: 'alta-parola' })
  })

  test('is disabled only after a second click, and can be enabled again', async () => {
    let enabled = true
    const calls = serve({
      ...network,
      ...emails,
      'GET /api/admin/companies': () => json([{ ...company, enabled }]),
      'PATCH /api/admin/companies/7': (call) => {
        enabled = (call.body as { enabled: boolean }).enabled
        return json({ ...company, enabled })
      },
    })
    const user = open('/admin/firme/7')
    await user.click(await screen.findByRole('button', { name: 'Dezactivează firma' }))
    expect(screen.getByText('Magazinele ei dispar din aplicație.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Dezactivează' }))
    await user.click(await screen.findByRole('button', { name: 'Activează firma' }))

    expect(await screen.findByRole('button', { name: 'Dezactivează firma' })).toBeInTheDocument()
    expect(changesIn(calls).map((call) => call.body)).toEqual([
      { enabled: false },
      { enabled: true },
    ])
  })

  test('one that does not exist says so', async () => {
    serve({ 'GET /api/admin/companies': () => json([company]) })

    open('/admin/firme/8')

    expect(await screen.findByRole('alert')).toHaveTextContent('Firma nu există.')
  })
})
