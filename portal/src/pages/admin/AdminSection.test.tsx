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
      status: 'PENDING',
      rejectionReason: null,
      version: 3,
      locationVersion: 0,
      productsOutdated: false,
    hasProducts: false,
    productsUploadedAt: null,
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

beforeEach(() => sessionStorage.setItem('session:admin', 'admin'))

describe('stores', () => {
  test('the ones to approve come first, and leave the list once approved', async () => {
    let stores = [companyStore(1, 'Colț'), companyStore(2, 'Vechi', { status: 'APPROVED' })]
    const calls = serve({
      'GET /api/admin/stores': () => json(stores),
      'PATCH /api/admin/stores/1/status': () => {
        stores = [companyStore(1, 'Colț', { status: 'APPROVED' })]
        return json(stores[0])
      },
    })
    const user = open('/admin')
    const card = await screen.findByRole('article', { name: 'Colț' })
    expect(screen.queryByRole('article', { name: 'Vechi' })).not.toBeInTheDocument()
    expect(within(card).getByText('Nelegat de un magazin de pe hartă')).toBeInTheDocument()

    await user.click(within(card).getByRole('button', { name: 'Aprobă' }))

    expect(await screen.findByText('Niciun magazin de aprobat.')).toBeInTheDocument()
    expect(changesIn(calls)[0]).toMatchObject({
      token: 'admin',
      body: { status: 'APPROVED', version: 3 },
    })
  })

  test('a rejection needs a reason', async () => {
    const calls = serve({
      'GET /api/admin/stores': () => json([companyStore(1, 'Colț')]),
      'PATCH /api/admin/stores/1/status': () => json(companyStore(1, 'Colț')),
    })
    const user = open('/admin')
    await user.click(await screen.findByRole('button', { name: 'Respinge...' }))
    await user.click(screen.getByRole('button', { name: 'Respinge' }))
    expect(changesIn(calls)).toHaveLength(0)

    await user.type(screen.getByLabelText('De ce îl respingi?'), 'Adresa nu există')
    await user.click(screen.getByRole('button', { name: 'Respinge' }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(1))
    expect(changesIn(calls)[0]?.body).toEqual({
      status: 'REJECTED',
      reason: 'Adresa nu există',
      version: 3,
    })
  })

  test('one changed meanwhile is read again before the next decision', async () => {
    let version = 3
    const calls = serve({
      'GET /api/admin/stores': () => json([companyStore(1, 'Colț', { version })]),
      'PATCH /api/admin/stores/1/status': () => {
        version = 4
        return failure(409, 'STORE_CHANGED')
      },
    })
    const user = open('/admin')

    await user.click(await screen.findByRole('button', { name: 'Aprobă' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('s-a schimbat între timp')
    await user.click(screen.getByRole('button', { name: 'Aprobă' }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(2))
    expect(changesIn(calls)[1]?.body).toEqual({ status: 'APPROVED', version: 4 })
  })

  test('a place taken by another store says which one', async () => {
    const shopId = 'osm:node:5'
    const holder = {
      ...companyStore(2, 'Vechi', { status: 'APPROVED', shopId }),
      companyName: 'Pâine SA',
    }
    serve({
      'GET /api/admin/stores': () => json([companyStore(1, 'Colț', { shopId }), holder]),
      'PATCH /api/admin/stores/1/status': () => failure(409, 'STORE_ALREADY_CLAIMED'),
    })
    const user = open('/admin')

    await user.click(await screen.findByRole('button', { name: 'Aprobă' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'deja aprobat pentru Pâine SA, magazinul „Vechi”',
    )
    expect(screen.getByRole('link', { name: 'Magazinul din OpenStreetMap' })).toHaveAttribute(
      'href',
      'https://www.openstreetmap.org/node/5',
    )
  })

  test('all of them can be shown, with their state', async () => {
    serve({
      'GET /api/admin/stores': () =>
        json([
          companyStore(1, 'Colț', { status: 'REJECTED', rejectionReason: 'Dublură' }),
          { ...companyStore(2, 'Vechi', { status: 'APPROVED' }), companyEnabled: false },
        ]),
    })
    const user = open('/admin')

    await user.click(await screen.findByRole('button', { name: 'Toate (2)' }))

    const rejected = within(screen.getByRole('article', { name: 'Colț' }))
    expect(rejected.getByText('Respins')).toBeInTheDocument()
    expect(rejected.getByText('Motivul respingerii: Dublură')).toBeInTheDocument()
    expect(rejected.queryByRole('button', { name: 'Respinge...' })).not.toBeInTheDocument()
    const approved = within(screen.getByRole('article', { name: 'Vechi' }))
    expect(approved.getByText('Firmă dezactivată')).toBeInTheDocument()
    expect(approved.queryByRole('button', { name: 'Aprobă' })).not.toBeInTheDocument()
  })
})

describe('companies', () => {
  const settings = { 'GET /api/admin/settings': () => json({ highStockHours: 168 }) }

  test('a new one gets a generated password', async () => {
    const companies: Company[] = []
    const calls = serve({
      ...settings,
      'GET /api/admin/companies': () => json(companies),
      'POST /api/admin/companies': () => {
        companies.push(company)
        return json(company, 201)
      },
    })
    const user = open('/admin/firme')
    expect(await screen.findByText('Nu există firme.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Firmă nouă' }))
    await user.type(screen.getByLabelText('Nume'), 'Lactate SRL')
    await user.type(screen.getByLabelText('Email'), 'lactate@example.com')
    await user.click(screen.getByRole('button', { name: 'Generează o parolă' }))
    const password = screen.getByLabelText<HTMLInputElement>('Parolă').value
    await user.click(screen.getByRole('button', { name: 'Creează' }))

    expect(await screen.findByText('Firma „Lactate SRL” a fost creată.')).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'Lactate SRL' })).toBeInTheDocument()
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
      'GET /api/admin/companies': () => json([]),
      'POST /api/admin/companies': () => failure(409, 'EMAIL_ALREADY_USED'),
    })
    const user = open('/admin/firme')
    await user.click(await screen.findByRole('button', { name: 'Firmă nouă' }))
    await user.type(screen.getByLabelText('Nume'), 'Lactate SRL')
    await user.type(screen.getByLabelText('Email'), 'lactate@example.com')
    await user.type(screen.getByLabelText('Parolă'), 'parola-buna')

    await user.click(screen.getByRole('button', { name: 'Creează' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Emailul este deja folosit.')
    expect(screen.getByLabelText('Nume')).toHaveValue('Lactate SRL')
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

  test('a new password is sent once and leaves the page', async () => {
    const calls = serve({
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
