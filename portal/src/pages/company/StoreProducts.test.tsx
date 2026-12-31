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
