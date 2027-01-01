import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { App } from '../../App'
import type { Store, StoreProduct, StoreProducts } from '../../api/types'
import { type Call, failure, json, serve } from '../../test/server'

const store: Store = {
  id: 4,
  name: 'Colț',
  address: 'Strada Lungă 1',
  latitude: 44.4,
  longitude: 26.1,
  shopId: null,
  manager: null,
  status: 'ACTIVE',
  disabledReason: null,
  version: 3,
  locationVersion: 2,
  productsOutdated: false,
  hasProducts: true,
  productsUploadedAt: '2026-12-31T10:00:00Z',
  apiKeyCreatedAt: null,
  createdAt: '2026-12-30T10:00:00Z',
  updatedAt: '2026-12-30T10:00:00Z',
}
const other = { ...store, id: 5, name: 'Piață', address: 'Piața Mare 2' }

const milk: StoreProduct = {
  name: 'Lapte Zuzu',
  categoryId: 'fb-1-9',
  categoryName: 'Lapte',
  categoryChosen: true,
  stock: 12,
  availability: 'IN_STOCK',
  updatedAt: '2026-12-31T10:00:00Z',
}

const automatic = { ...milk, categoryChosen: false }

const STORES = 'GET /api/company/stores' as const
const PRODUCTS = 'GET /api/company/stores/4/products' as const
const SEEN = 'locationVersion=2&productsUploadedAt=2026-12-31T10%3A00%3A00Z'
const UPLOAD = `PUT /api/company/stores/4/products?${SEEN}`
const COPY = `POST /api/company/stores/4/products/copy?${SEEN}&from=5`
const PAGE = '/firma/magazine/4/produse'
const saved = { products: 1, withoutCategory: [] }

function list(products: StoreProduct[], version: Partial<StoreProducts> = {}) {
  const { locationVersion, productsUploadedAt } = store
  return json({ locationVersion, productsUploadedAt, products, ...version })
}

function open(path = PAGE) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
  return userEvent.setup()
}

async function upload(user: ReturnType<typeof userEvent.setup>, text: string) {
  await user.upload(
    await screen.findByLabelText('Fișier CSV'),
    new File([text], 'produse.csv', { type: 'text/csv' }),
  )
  await user.click(screen.getByRole('button', { name: 'Încarcă lista' }))
}

function serveCompany(handlers: Parameters<typeof serve>[0]) {
  const account = { name: 'Lactate SRL', email: 'firma@example.com', role: 'ADMIN' }
  return serve({ 'GET /api/company/me': () => json(account), ...handlers })
}

function changesIn(calls: Call[]) {
  return calls.filter((call) => call.method !== 'GET')
}

function rowsOf(table: HTMLElement) {
  return within(table)
    .getAllByRole('row')
    .slice(1)
    .map((row) =>
      within(row)
        .getAllByRole('cell')
        .map((cell) => cell.textContent),
    )
}

beforeEach(() => sessionStorage.setItem('session:firma', 'abc'))
afterEach(() => vi.unstubAllGlobals())

describe('the products of a store', () => {
  test('are shown as the app shows them', async () => {
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () =>
        list([
          milk,
          { ...automatic, name: 'Pâine', stock: 9, availability: 'OLD_STOCK' },
          { ...automatic, name: 'Xyzq', categoryName: null, stock: null, availability: 'SOLD_HERE' },
        ]),
    })
    open()

    expect(rowsOf(await screen.findByRole('table', { name: 'Lista de produse' }))).toEqual([
      ['Lapte Zuzu', 'Lapte', '12', 'În stoc'],
      ['Pâine', 'Lapte aleasă automat', '9', 'Stoc vechi'],
      ['Xyzq', 'Lipsă', '', 'Vândut aici'],
    ])
    expect(screen.getByText('3 produse')).toBeInTheDocument()
    expect(screen.getByText(/Ai stoc vechi/)).toBeInTheDocument()
  })

  test('say when a low stock is no longer shown', async () => {
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () =>
        list([
          { ...milk, stock: 3, availability: 'SOLD_HERE' },
          { ...milk, name: 'Unt', stock: 0, availability: 'SOLD_HERE' },
        ]),
    })
    open()

    expect(await screen.findByText(/Ai stoc vechi/)).toBeInTheDocument()
  })

  test('without stock are not old', async () => {
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () =>
        list([milk, { ...milk, name: 'Unt', stock: null, availability: 'SOLD_HERE' }]),
    })
    open()

    expect(await screen.findByRole('cell', { name: 'Unt' })).toBeInTheDocument()
    expect(screen.queryByText(/Ai stoc vechi/)).not.toBeInTheDocument()
  })

  test('must be uploaded again after the store moved', async () => {
    serveCompany({
      [STORES]: () => json([{ ...store, productsOutdated: true }]),
      [PRODUCTS]: () => list([{ ...milk, availability: 'OLD_STOCK' }]),
    })
    open()

    expect(await screen.findByText(/Magazinul s-a mutat/)).toBeInTheDocument()
    expect(screen.queryByText(/Ai stoc vechi/)).not.toBeInTheDocument()
  })

  test('of a store that does not exist are not asked for', async () => {
    const calls = serveCompany({ [STORES]: () => json([other]) })
    open()

    expect(await screen.findByText('Magazinul nu există.')).toBeInTheDocument()
    expect(calls.map((call) => call.path)).toEqual(['/api/company/me', '/api/company/stores'])
  })
})

describe('uploading a list', () => {
  test('sends the file as it is and shows the new products', async () => {
    let products: StoreProduct[] = []
    const calls = serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list(products),
      [UPLOAD]: () => {
        products = [milk]
        return json({ products: 21, withoutCategory: ['Xyzq', 'Qwx'] })
      },
    })
    const user = open()
    expect(await screen.findByText('Magazinul nu are produse.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Încarcă lista' })).toBeDisabled()

    await upload(user, 'nume;stoc\nLapte Zuzu;12')

    expect(await screen.findByText('Lista are acum 21 de produse.')).toBeInTheDocument()
    expect(screen.getByText(/Fără categorie: Xyzq, Qwx\. Vor fi găsite/)).toBeInTheDocument()
    expect(await screen.findByRole('cell', { name: 'Lapte Zuzu' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Încarcă lista' })).toBeDisabled()
    const body = changesIn(calls)[0]?.body as Blob
    expect(new TextDecoder().decode(await body.arrayBuffer())).toBe('nume;stoc\nLapte Zuzu;12')
  })

  test.each([STORES, PRODUCTS] as const)('is still confirmed if %s fails after it', async (path) => {
    let isDown = false
    const answers = { [STORES]: () => json([store]), [PRODUCTS]: () => list([milk]) }
    serveCompany({
      ...answers,
      [path]: () => (isDown ? new Response('', { status: 502 }) : answers[path]()),
      [UPLOAD]: () => {
        isDown = true
        return json(saved)
      },
    })
    const user = open()
    await upload(user, 'nume\nLapte')

    expect(await screen.findByText(/Datele de mai jos pot fi vechi/)).toBeInTheDocument()
    expect(screen.getByText('Lista are acum 1 produs.')).toBeInTheDocument()

    isDown = false
    await user.click(screen.getByRole('button', { name: 'Încearcă din nou' }))
    await waitFor(() => expect(screen.queryByText(/pot fi vechi/)).not.toBeInTheDocument())
    expect(screen.getByText('Lista are acum 1 produs.')).toBeInTheDocument()
  })

  test.each([
    ['the connection drops', () => new TypeError('Failed to fetch')],
    ['the server stops answering', () => new Response('', { status: 504 })],
  ])('shows what was saved when %s', async (_, lostAnswer) => {
    let isSaved = false
    const calls = serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list(isSaved ? [{ ...milk, name: 'Lapte nou' }] : [milk]),
      [UPLOAD]: () => {
        isSaved = true
        return lostAnswer()
      },
    })
    const user = open()
    await upload(user, 'nume\nLapte nou')

    expect(await screen.findByRole('cell', { name: 'Lapte nou' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('sends the version of the list on screen, even if the store was read later', async () => {
    const calls = serveCompany({
      [STORES]: () =>
        json([{ ...store, locationVersion: 9, productsUploadedAt: '2026-12-31T12:00:00Z' }]),
      [PRODUCTS]: () => list([milk]),
      [UPLOAD]: () => json(saved),
    })
    const user = open()
    await upload(user, 'nume\nLapte')

    expect(await screen.findByText('Lista are acum 1 produs.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('waits for the new list before another change', async () => {
    let finish: (() => void) | null = null
    let uploads = 0
    serveCompany({
      [STORES]: () => json([store, other]),
      [PRODUCTS]: () =>
        uploads === 0
          ? list([])
          : new Promise<Response>((resolve) => {
              finish = () => resolve(list([]))
            }),
      [UPLOAD]: () => {
        uploads++
        return json(saved)
      },
    })
    const user = open()
    await user.selectOptions(await screen.findByRole('combobox'), 'Piață, Piața Mare 2')
    await upload(user, 'nume\nLapte')
    expect(await screen.findByText('Lista are acum 1 produs.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Copiază produsele' })).toBeDisabled()

    await waitFor(() => expect(finish).not.toBeNull())
    finish!()

    await waitFor(() =>
      expect(screen.getByRole('button', { name: 'Copiază produsele' })).toBeEnabled(),
    )
  })

  test('shows every wrong row and keeps the old list', async () => {
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list([milk]),
      [UPLOAD]: () =>
        json(
          {
            code: 'INVALID_PRODUCT_ROWS',
            errorCount: 130,
            rows: [
              { row: 2, problem: 'INVALID_NAME', value: '' },
              { row: 3, problem: 'INVALID_NAME', value: '123' },
              { row: 4, problem: 'DUPLICATE_NAME', value: 'Lapte' },
              { row: 5, problem: 'UNKNOWN_CATEGORY', value: 'Lactatele' },
              { row: 6, problem: 'INVALID_STOCK', value: '2,5' },
              { row: 7, problem: 'TOO_MANY_VALUES', value: 'Unt' },
            ],
          },
          400,
        ),
    })
    const user = open()
    await upload(user, 'nume\n123')

    expect(await screen.findByRole('alert')).toHaveTextContent('Nu s-a salvat nimic')
    const problems = screen.getByRole('table', { name: 'Greșeli în fișier' })
    expect(within(problems).getByText('130 de greșeli, primele 6 sunt mai jos')).toBeInTheDocument()
    expect(rowsOf(problems)).toEqual([
      ['2', 'Lipsește numele.'],
      ['3', 'Numele „123” nu e valid.'],
      ['4', '„Lapte” apare de mai multe ori.'],
      ['5', 'Nu există categoria „Lactatele”. O poți lăsa goală.'],
      ['6', 'Stocul „2,5” nu e un număr întreg.'],
      ['7', 'Are prea multe coloane.'],
    ])
    expect(screen.getByRole('cell', { name: 'Lapte Zuzu' })).toBeInTheDocument()
  })

  test('asks before a file without products empties the list', async () => {
    let products = [milk]
    let removals = 0
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list(products),
      [UPLOAD]: () => failure(400, 'EMPTY_PRODUCT_FILE'),
      [`${UPLOAD}&removeAll=true`]: () => {
        removals++
        products = []
        return json({ products: 0, withoutCategory: [] })
      },
    })
    const user = open()
    await upload(user, 'nume;categorie;stoc\r\n')
    expect(await screen.findByRole('alert')).toHaveTextContent('Fișierul nu are niciun produs.')
    await user.click(await screen.findByRole('button', { name: 'Renunță' }))
    expect(removals).toBe(0)

    await upload(user, 'nume;categorie;stoc\r\n')
    await user.click(await screen.findByRole('button', { name: 'Șterge lista' }))

    expect(await screen.findByText('Lista a fost golită.')).toBeInTheDocument()
    expect(await screen.findByText('Magazinul nu are produse.')).toBeInTheDocument()
    expect(removals).toBe(1)
  })

  test('without products has nothing to empty in a new store', async () => {
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list([], { productsUploadedAt: null }),
      'PUT /api/company/stores/4/products?locationVersion=2': () =>
        failure(400, 'EMPTY_PRODUCT_FILE'),
    })
    const user = open()
    await upload(user, 'nume')

    expect(await screen.findByRole('alert')).toHaveTextContent('Fișierul nu are niciun produs.')
    expect(screen.queryByRole('button', { name: 'Șterge lista' })).not.toBeInTheDocument()
  })

  test('shows the list saved meanwhile instead of replacing it', async () => {
    let isSaved = false
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => (isSaved ? list([milk]) : list([], { productsUploadedAt: null })),
      'PUT /api/company/stores/4/products?locationVersion=2': () => {
        isSaved = true
        return failure(409, 'NEWER_PRODUCTS_UPLOADED')
      },
    })
    const user = open()
    await upload(user, 'nume\nUnt')

    expect(await screen.findByRole('alert')).toHaveTextContent('s-a încărcat altă listă')
    expect(await screen.findByRole('cell', { name: 'Lapte Zuzu' })).toBeInTheDocument()
  })

  test('reads the store again when it changed meanwhile', async () => {
    let locationVersion = 2
    const calls = serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list([milk], { locationVersion }),
      [UPLOAD]: () => {
        locationVersion = 3
        return failure(409, 'STORE_CHANGED')
      },
      [UPLOAD.replace('locationVersion=2', 'locationVersion=3')]: () => json(saved),
    })
    const user = open()
    await upload(user, 'nume\nLapte')
    expect(await screen.findByRole('alert')).toHaveTextContent('s-a schimbat între timp')
    await waitFor(() =>
      expect(calls.filter((call) => call.path.endsWith('/stores'))).toHaveLength(2),
    )

    await upload(user, 'nume\nLapte')

    expect(await screen.findByText('Lista are acum 1 produs.')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('copying from another store', () => {
  test('replaces the list only after a second click', async () => {
    const calls = serveCompany({
      [STORES]: () =>
        json([store, other, { ...store, id: 6, name: 'Gol', hasProducts: false }]),
      [PRODUCTS]: () => list([milk]),
      [COPY]: () => json(saved),
    })
    const user = open()
    const choice = await screen.findByRole('combobox', { name: 'Din alt magazin' })
    expect(within(choice).getAllByRole('option').map((option) => option.textContent)).toEqual([
      'Alege magazinul',
      'Piață, Piața Mare 2',
    ])
    expect(screen.getByRole('button', { name: 'Copiază produsele' })).toBeDisabled()
    await user.selectOptions(choice, 'Piață, Piața Mare 2')
    await user.click(screen.getByRole('button', { name: 'Copiază produsele' }))
    expect(changesIn(calls)).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Înlocuiește lista' }))

    expect(await screen.findByText('Lista are acum 1 produs.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('needs no question when the store has no products', async () => {
    const calls = serveCompany({
      [STORES]: () => json([store, other]),
      [PRODUCTS]: () => list([], { productsUploadedAt: null }),
      'POST /api/company/stores/4/products/copy?locationVersion=2&from=5': () =>
        failure(409, 'NO_PRODUCTS_TO_COPY'),
    })
    const user = open()
    await user.selectOptions(await screen.findByRole('combobox'), 'Piață, Piața Mare 2')
    await user.click(screen.getByRole('button', { name: 'Copiază produsele' }))

    expect(await screen.findByText('Magazinul ales nu are produse.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })
})

describe('the key for programs', () => {
  const KEY = 'bb_abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQ'
  const CREATED_AT = '2027-01-01T09:00:00Z'
  const CREATE = 'POST /api/company/stores/4/api-key'
  const REPLACE = `${CREATE}?replace=true`
  const STOP = 'DELETE /api/company/stores/4/api-key'

  function serveKey(createdAt: string | null, handlers: Parameters<typeof serve>[0] = {}) {
    let apiKeyCreatedAt = createdAt
    const newKey = () => {
      apiKeyCreatedAt = CREATED_AT
      return json({ key: KEY, createdAt: CREATED_AT }, 201)
    }
    return serveCompany({
      [STORES]: () => json([{ ...store, apiKeyCreatedAt }]),
      [PRODUCTS]: () => list([milk]),
      [CREATE]: () => (apiKeyCreatedAt ? failure(409, 'API_KEY_EXISTS') : newKey()),
      [REPLACE]: newKey,
      [STOP]: () => {
        apiKeyCreatedAt = null
        return new Response(null, { status: 204 })
      },
      ...handlers,
    })
  }

  test('is shown until it is copied and never again', async () => {
    const calls = serveKey(null)
    const user = open()
    await user.click(await screen.findByRole('button', { name: 'Creează cheie' }))

    expect(await screen.findByLabelText('Cheia magazinului')).toHaveValue(KEY)
    expect(screen.getByText(/Nu o mai poți vedea altă dată/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Copiază cheia' }))
    expect(await screen.findByText('Copiat.')).toBeInTheDocument()
    expect(await navigator.clipboard.readText()).toBe(KEY)
    await user.click(screen.getByRole('button', { name: 'Copiază comanda' }))
    expect(await navigator.clipboard.readText()).toBe(
      `curl -T produse.csv -H "Content-Type: text/csv" -H "X-Api-Key: ${KEY}" ` +
        'http://localhost/api/store/products',
    )

    await user.click(screen.getByRole('button', { name: 'Am copiat cheia' }))

    expect(await screen.findByText(/Cheie creată: .*2027/)).toBeInTheDocument()
    expect(screen.queryByDisplayValue(KEY)).not.toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('stays on the page while a list is uploaded', async () => {
    serveKey(null, { [UPLOAD]: () => json(saved) })
    const user = open()
    await user.click(await screen.findByRole('button', { name: 'Creează cheie' }))
    await screen.findByLabelText('Cheia magazinului')

    await upload(user, 'nume\nLapte')

    expect(await screen.findByText('Lista are acum 1 produs.')).toBeInTheDocument()
    expect(screen.getByLabelText('Cheia magazinului')).toHaveValue(KEY)
  })

  test('is kept until it is copied even if the page changes', async () => {
    let stores = [store]
    serveKey(null, {
      [STORES]: () => json(stores),
      'GET /api/company/managers': () => json([]),
      [UPLOAD]: () => json(saved),
    })
    const user = open('/firma')
    const create = await screen.findByRole('button', { name: 'Creează cheie' })
    const withKey = { ...store, apiKeyCreatedAt: CREATED_AT }
    stores = [withKey]
    await user.click(create)
    await screen.findByLabelText('Cheia magazinului')

    stores = [withKey, other]
    await upload(user, 'nume\nLapte')
    const card = within(await screen.findByRole('article', { name: 'Piață' }))
    expect(card.getByRole('link', { name: 'Produse' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Cheia magazinului')).not.toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Responsabili' }))
    await user.click(screen.getByRole('link', { name: 'Magazinele mele' }))
    const first = within(await screen.findByRole('article', { name: 'Colț' }))
    await user.click(first.getByRole('link', { name: 'Produse' }))

    expect(await screen.findByLabelText('Cheia magazinului')).toHaveValue(KEY)
    await user.click(screen.getByRole('button', { name: 'Am copiat cheia' }))
    await waitFor(() => expect(screen.queryByDisplayValue(KEY)).not.toBeInTheDocument())
  })

  test.each([
    ['replaced', '2027-01-01T10:00:00Z', 'Cheie nouă'],
    ['stopped', null, 'Creează cheie'],
  ])('is no longer shown after it was %s in another tab', async (_, createdAt, button) => {
    let apiKeyCreatedAt: string | null = null
    serveKey(null, {
      [STORES]: () => json([{ ...store, apiKeyCreatedAt }]),
      [UPLOAD]: () => json(saved),
    })
    const user = open()
    const create = await screen.findByRole('button', { name: 'Creează cheie' })
    apiKeyCreatedAt = CREATED_AT
    await user.click(create)
    await screen.findByLabelText('Cheia magazinului')

    apiKeyCreatedAt = createdAt
    await upload(user, 'nume\nLapte')

    expect(await screen.findByRole('button', { name: button })).toBeInTheDocument()
    expect(screen.queryByDisplayValue(KEY)).not.toBeInTheDocument()
  })

  test('stays on the page when older data of the store arrives after it', async () => {
    const old = () => json([{ ...store, apiKeyCreatedAt: null }])
    let finish: (answer: Response) => void = () => undefined
    const answers = [
      old,
      () => new Promise<Response>((resolve) => (finish = resolve)),
      () => json([{ ...store, apiKeyCreatedAt: CREATED_AT }]),
    ]
    const calls = serveKey(null, {
      [STORES]: () => (answers.shift() ?? old)(),
      [UPLOAD]: () => json(saved),
    })
    const user = open()
    await upload(user, 'nume\nLapte')
    await waitFor(() => expect(answers).toHaveLength(1))
    await user.click(screen.getByRole('button', { name: 'Creează cheie' }))
    await screen.findByLabelText('Cheia magazinului')
    await waitFor(() => expect(answers).toHaveLength(0))

    finish(old())
    await new Promise((resolve) => setTimeout(resolve, 50))

    expect(screen.getByLabelText('Cheia magazinului')).toHaveValue(KEY)
    expect(changesIn(calls)).toHaveLength(2)
  })

  test('can be selected by hand when copying is not allowed', async () => {
    serveKey(null)
    const user = open()
    await user.click(await screen.findByRole('button', { name: 'Creează cheie' }))
    vi.spyOn(navigator.clipboard, 'writeText').mockRejectedValue(new Error('NotAllowed'))

    await user.click(await screen.findByRole('button', { name: 'Copiază cheia' }))

    expect(await screen.findByText(/Nu s-a putut copia/)).toBeInTheDocument()
  })

  test('is replaced only after a second click', async () => {
    const calls = serveKey('2026-12-31T09:00:00Z')
    const user = open()
    await user.click(await screen.findByRole('button', { name: 'Cheie nouă' }))
    expect(screen.getByText('Cheia de acum nu va mai merge.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Înlocuiește cheia' }))

    expect(await screen.findByLabelText('Cheia magazinului')).toHaveValue(KEY)
  })

  test('made in another tab is not replaced without asking', async () => {
    let apiKeyCreatedAt: string | null = null
    const calls = serveKey(CREATED_AT, {
      [STORES]: () => json([{ ...store, apiKeyCreatedAt }]),
    })
    const user = open()
    const create = await screen.findByRole('button', { name: 'Creează cheie' })
    apiKeyCreatedAt = CREATED_AT
    await user.click(create)

    expect(await screen.findByRole('alert')).toHaveTextContent('Magazinul are deja o cheie.')
    expect(await screen.findByRole('button', { name: 'Cheie nouă' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Cheia magazinului')).not.toBeInTheDocument()
    expect(changesIn(calls).map((call) => call.path)).toEqual(['/api/company/stores/4/api-key'])
  })

  test('is not replaced if the page could not find out that it exists', async () => {
    let isDown = false
    serveKey(null, {
      [STORES]: () =>
        isDown ? new TypeError('Failed to fetch') : json([{ ...store, apiKeyCreatedAt: null }]),
    })
    const user = open()
    const create = await screen.findByRole('button', { name: 'Creează cheie' })
    isDown = true
    await user.click(create)
    await screen.findByLabelText('Cheia magazinului')
    await user.click(screen.getByRole('button', { name: 'Am copiat cheia' }))
    await user.click(await screen.findByRole('button', { name: 'Creează cheie' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Magazinul are deja o cheie.')
    expect(screen.queryByLabelText('Cheia magazinului')).not.toBeInTheDocument()
  })

  test('is stopped only after a second click', async () => {
    const calls = serveKey('2026-12-31T09:00:00Z')
    const user = open()
    await user.click(await screen.findByRole('button', { name: 'Oprește cheia' }))
    expect(changesIn(calls)).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Oprește încărcarea' }))

    expect(await screen.findByText('Cheia a fost oprită.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Creează cheie' })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Lapte Zuzu' })).toBeInTheDocument()
  })

  test('that may exist after a lost answer is not replaced without asking', async () => {
    let apiKeyCreatedAt: string | null = null
    serveKey(null, {
      [STORES]: () => json([{ ...store, apiKeyCreatedAt }]),
      [CREATE]: () => {
        apiKeyCreatedAt = CREATED_AT
        return new TypeError('Failed to fetch')
      },
    })
    const user = open()
    await user.click(await screen.findByRole('button', { name: 'Creează cheie' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/legătura cu serverul/)
    expect(screen.getByRole('button', { name: 'Cheie nouă' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Creează cheie' })).not.toBeInTheDocument()
  })

  test('is not for store managers', async () => {
    serveKey(null, {
      'GET /api/company/me': () =>
        json({ name: 'Lactate SRL', email: 'ana@example.com', role: 'MANAGER' }),
    })
    open()

    expect(await screen.findByRole('cell', { name: 'Lapte Zuzu' })).toBeInTheDocument()
    expect(screen.queryByText('Încărcare automată')).not.toBeInTheDocument()
  })
})

describe('downloading the list', () => {
  test('saves the file of the server under the name of the store', async () => {
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list([milk]),
      'GET /api/company/stores/4/products/file': () => new Response('\uFEFFnume;stoc\r\nLapte;3'),
    })
    const files: Blob[] = []
    const names: string[] = []
    vi.stubGlobal(
      'URL',
      Object.assign(URL, {
        createObjectURL: (content: Blob) => `blob:${files.push(content)}`,
        revokeObjectURL: () => undefined,
      }),
    )
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(function (this: HTMLAnchorElement) {
        names.push(this.download)
      })
    const user = open()

    await user.click(await screen.findByRole('button', { name: 'Descarcă lista' }))

    await waitFor(() => expect(names).toEqual(['Produse Colț.csv']))
    const text = new TextDecoder('utf-8', { ignoreBOM: true }).decode(await files[0]?.arrayBuffer())
    expect(text).toBe('\uFEFFnume;stoc\r\nLapte;3')
    click.mockRestore()
  })

  test('shows why it did not work', async () => {
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list([milk]),
      'GET /api/company/stores/4/products/file': () => failure(404, 'STORE_NOT_FOUND'),
    })
    const user = open()
    await user.click(await screen.findByRole('button', { name: 'Descarcă lista' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Magazinul nu mai există.')
  })
})

describe('the list of stores', () => {
  test('shows the products of the only store on the same page', async () => {
    serveCompany({
      [STORES]: () => json([store]),
      [PRODUCTS]: () => list([milk]),
      [UPLOAD]: () => json(saved),
    })
    const user = open('/firma')

    expect(await screen.findByRole('cell', { name: 'Lapte Zuzu' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Produse' })).not.toBeInTheDocument()
    await upload(user, 'nume\nLapte')
    expect(await screen.findByText('Lista are acum 1 produs.')).toBeInTheDocument()
  })

  test('an upload that ends later does not leave the page opened meanwhile', async () => {
    let finish: (answer: Response) => void = () => undefined
    const calls = serveCompany({
      [STORES]: () => json([store]),
      'GET /api/company/managers': () => json([]),
      [PRODUCTS]: () => list([milk]),
      [UPLOAD]: () => new Promise<Response>((resolve) => (finish = resolve)),
    })
    const user = open('/firma')
    await upload(user, 'nume\nLapte')
    await waitFor(() => expect(changesIn(calls)).toHaveLength(1))
    await user.click(screen.getByRole('link', { name: 'Magazin nou' }))
    await user.type(await screen.findByLabelText('Adresă'), 'Strada Nouă')

    finish(json(saved))
    await new Promise((resolve) => setTimeout(resolve, 50))

    expect(screen.getByLabelText('Adresă')).toHaveValue('Strada Nouă')
  })

  test('links to the products of each store', async () => {
    serveCompany({
      [STORES]: () =>
        json([
          store,
          { ...other, hasProducts: false, productsOutdated: true },
          { ...other, id: 6, name: 'Mutat', productsOutdated: true },
        ]),
    })
    open('/firma')

    const first = within(await screen.findByRole('article', { name: 'Colț' }))
    expect(first.getByRole('link', { name: 'Produse' })).toHaveAttribute('href', PAGE)
    expect(first.getByText(/Produse actualizate: .*2026/)).toBeInTheDocument()
    const empty = within(screen.getByRole('article', { name: 'Piață' }))
    expect(empty.getByText('Nu are produse.')).toBeInTheDocument()
    const moved = within(screen.getByRole('article', { name: 'Mutat' }))
    expect(moved.getByText(/Încarcă din nou lista/)).toBeInTheDocument()
  })
})
