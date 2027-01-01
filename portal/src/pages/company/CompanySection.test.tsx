import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ComponentProps } from 'react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { App } from '../../App'
import type { Manager, Store } from '../../api/types'
import { type Call, failure, json, serve } from '../../test/server'
import type { StoreMap } from './StoreMap'

const PLACES = {
  'Alege pe hartă': { latitude: 44.5, longitude: 26.5 },
  'Alege la 50 m': { latitude: 44.50045, longitude: 26.5 },
  'Alege departe': { latitude: 44.6, longitude: 26.5 },
}

vi.mock('./StoreMap', () => ({
  StoreMap: ({ position, shops, onPick, onPickShop }: ComponentProps<typeof StoreMap>) => (
    <>
      <output aria-label="Loc">
        {position ? `${position.latitude}, ${position.longitude}` : 'neales'}
      </output>
      {Object.entries(PLACES).map(([label, place]) => (
        <button type="button" key={label} onClick={() => onPick(place)}>
          {label}
        </button>
      ))}
      {shops.map((shop) => (
        <button type="button" key={shop.shopId} onClick={() => onPickShop(shop)}>
          Pin {shop.name}
        </button>
      ))}
    </>
  ),
}))

const company = { name: 'Lactate SRL', email: 'firma@example.com', role: 'ADMIN' }

const store: Store = {
  id: 4,
  name: 'Colț',
  address: 'Strada Lungă 1',
  latitude: 44.42681234567,
  longitude: 26.1025,
  shopId: 'osm:node:5',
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
}

const manager: Manager = {
  id: 9,
  name: 'Ana Pop',
  email: 'ana@example.com',
  phone: '0722 000 000',
  enabled: true,
  passwordSet: true,
}

const SHOPS = 'GET /api/company/map/shops'
const SAVED_PLACE = `${SHOPS}?latitude=44.42681234567&longitude=26.1025`
const PICKED_PLACE = `${SHOPS}?latitude=44.5&longitude=26.5`
const NEXT_PLACE = `${SHOPS}?latitude=44.50045&longitude=26.5`
const FAR_PLACE = `${SHOPS}?latitude=44.6&longitude=26.5`
const mapShops = [
  { shopId: 'osm:node:5', name: 'Mega Image', latitude: 44.5, longitude: 26.5, distanceMeters: 3 },
  { shopId: 'osm:way:6', name: 'Farmacia Alfa', latitude: 44.5, longitude: 26.5, distanceMeters: 40 },
]

const SEND = 'Salvează'
const ADDRESS = 'Strada Lungă 1, Arad'
const FIND = `GET /api/company/map/address?${new URLSearchParams({ text: ADDRESS })}`
const NEAR_ADDRESS = `${SHOPS}?latitude=44.7&longitude=26.7`
const area = { latitude: 44.7, longitude: 26.7, exact: false, locality: null }
const exact = { latitude: 44.5, longitude: 26.5, exact: true, locality: 'Arad' }

function check(latitude: number, address = ADDRESS) {
  const query = new URLSearchParams({ text: address, latitude: String(latitude), longitude: '26.5' })
  return `GET /api/company/map/address-check?${query}`
}

const same = () => json({ difference: 'NONE', onMap: null, corrected: null })
const checks = { [check(44.5)]: same, [check(44.50045)]: same, [check(44.6)]: same }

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

describe('the list of stores', () => {
  const me = {
    'GET /api/company/me': () => json(company),
    'GET /api/company/stores/4/products': () =>
      json({ locationVersion: 0, productsUploadedAt: null, products: [] }),
  }

  test('shows the state of each one', async () => {
    serve({
      ...me,
      'GET /api/company/stores': () =>
        json([
          store,
          { ...store, id: 6, name: 'Vechi', status: 'DISABLED', disabledReason: 'Adresă greșită.' },
        ]),
    })
    open('/firma')

    const active = within(await screen.findByRole('article', { name: 'Colț' }))
    expect(active.getByText('Activ')).toBeInTheDocument()
    expect(active.getByRole('link', { name: 'Modifică' })).toHaveAttribute(
      'href',
      '/firma/magazine/4',
    )
    const disabled = within(screen.getByRole('article', { name: 'Vechi' }))
    expect(disabled.getByText('Dezactivat')).toBeInTheDocument()
    expect(disabled.getByText('Nu apare în aplicație. Motiv: Adresă greșită.')).toBeInTheDocument()
    expect(disabled.queryByRole('button', { name: 'Șterge' })).not.toBeInTheDocument()
  })

  test('a store is deleted only after a second click', async () => {
    let stores = [store]
    const calls = serve({
      ...me,
      'GET /api/company/stores': () => json(stores),
      'DELETE /api/company/stores/4?version=3': () => {
        stores = []
        return new Response(null, { status: 204 })
      },
    })
    const user = open('/firma')
    await user.click(await screen.findByRole('button', { name: 'Șterge' }))
    expect(screen.getByText('Se șterge și lista lui de produse.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Șterge magazinul' }))

    expect(await screen.findByText(/Adaugă primul magazin/)).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('a store changed meanwhile is read again before it can be deleted', async () => {
    let version = 3
    const calls = serve({
      ...me,
      'GET /api/company/stores': () => json([{ ...store, version }]),
      'DELETE /api/company/stores/4?version=3': () => {
        version = 4
        return failure(409, 'STORE_CHANGED')
      },
      'DELETE /api/company/stores/4?version=4': () => new Response(null, { status: 204 }),
    })
    const user = open('/firma')
    await user.click(await screen.findByRole('button', { name: 'Șterge' }))
    await user.click(screen.getByRole('button', { name: 'Șterge magazinul' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('s-a schimbat între timp')

    await user.click(screen.getByRole('button', { name: 'Șterge' }))
    await user.click(screen.getByRole('button', { name: 'Șterge magazinul' }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(2))
    expect(changesIn(calls)[1]?.path).toBe('/api/company/stores/4?version=4')
  })
})

describe('a new store', () => {
  const list = {
    ...checks,
    'GET /api/company/me': () => json(company),
    'GET /api/company/managers': () => json([manager]),
    'GET /api/company/stores': () => json([{ ...store, name: 'Mega Image' }]),
    'POST /api/company/stores': () => json({ ...store, name: 'Mega Image' }, 201),
    [FIND]: () => json(area),
    [NEAR_ADDRESS]: () => json([]),
    [PICKED_PLACE]: () => json(mapShops),
  }

  async function openAndFind() {
    const user = open('/firma/magazin-nou')
    await user.type(await screen.findByLabelText('Adresă'), `${ADDRESS}{Enter}`)
    await screen.findByLabelText('Loc')
    return user
  }

  test('with an address known by the map needs only the shop around it', async () => {
    const calls = serve({ ...list, [FIND]: () => json(exact) })
    const user = open('/firma/magazin-nou')
    expect(screen.queryByLabelText('Loc')).not.toBeInTheDocument()
    await user.type(await screen.findByLabelText('Adresă'), ADDRESS)

    await user.click(screen.getByRole('button', { name: 'Arată pe hartă' }))
    expect(
      await screen.findByText('Am găsit adresa în Arad. Verifică locul pe hartă.'),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('Loc')).toHaveTextContent('44.5, 26.5')
    await user.click(await screen.findByRole('radio', { name: 'Mega Image · 3 m' }))
    await user.click(screen.getByRole('button', { name: SEND }))

    expect(await screen.findByText('„Mega Image” a fost adăugat. Încarcă produsele.')).toBeInTheDocument()
    expect(changesIn(calls)[0]).toMatchObject({ token: 'abc' })
    expect(changesIn(calls)[0]?.body).toEqual({
      name: 'Mega Image',
      address: ADDRESS,
      latitude: 44.5,
      longitude: 26.5,
      shopId: 'osm:node:5',
      managerId: null,
    })
  })

  test('is placed by the company when only the area is known', async () => {
    const calls = serve({ ...list, [NEAR_ADDRESS]: () => json([mapShops[0]]) })
    const user = await openAndFind()
    expect(screen.getByText(/Apasă pe locul magazinului/)).toBeInTheDocument()
    expect(screen.getByLabelText('Loc')).toHaveTextContent('neales')
    expect(screen.queryByRole('radio')).not.toBeInTheDocument()

    await user.click(await screen.findByRole('button', { name: 'Pin Mega Image' }))

    expect(screen.getByLabelText('Loc')).toHaveTextContent('44.5, 26.5')
    expect(screen.getByLabelText('Nume în aplicație')).toHaveValue('Mega Image')
    expect(await screen.findByRole('radio', { name: 'Mega Image · 3 m' })).toBeChecked()
    await user.click(screen.getByRole('button', { name: SEND }))
    await waitFor(() => expect(changesIn(calls)).toHaveLength(1))
  })

  test('is not sent without a place, and says what is missing', async () => {
    const calls = serve({ ...list, [FIND]: () => failure(404, 'ADDRESS_NOT_FOUND') })
    const user = open('/firma/magazin-nou')
    await user.type(await screen.findByLabelText('Nume în aplicație'), 'Colț')
    await user.type(await screen.findByLabelText('Adresă'), ADDRESS)
    await user.click(screen.getByRole('button', { name: SEND }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Apasă întâi „Arată pe hartă”.')

    await user.click(screen.getByRole('button', { name: 'Arată pe hartă' }))
    expect(await screen.findByText(/Nu am găsit adresa\. Apropie harta/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: SEND }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Apasă pe hartă pe locul magazinului.',
    )
    expect(changesIn(calls)).toHaveLength(0)
  })

  test('forgets the old place when another address is searched', async () => {
    serve(list)
    const user = await openAndFind()
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    expect(screen.getByLabelText('Loc')).toHaveTextContent('44.5, 26.5')

    await user.click(screen.getByRole('button', { name: 'Arată pe hartă' }))

    expect(await screen.findByRole('button', { name: 'Arată pe hartă' })).toBeEnabled()
    expect(screen.getByLabelText('Loc')).toHaveTextContent('neales')
  })

  test('keeps the place chosen while the address was still searched', async () => {
    let answer: (response: Response) => void = () => {}
    let isFirst = true
    serve({
      ...list,
      [FIND]: () => {
        if (!isFirst) return new Promise<Response>((resolve) => (answer = resolve))
        isFirst = false
        return json(area)
      },
    })
    const user = await openAndFind()
    await user.click(screen.getByRole('button', { name: 'Arată pe hartă' }))
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))

    answer(json(area))

    expect(await screen.findByRole('button', { name: 'Arată pe hartă' })).toBeEnabled()
    expect(screen.getByLabelText('Loc')).toHaveTextContent('44.5, 26.5')
    expect(screen.queryByText(/Harta e aproape de adresă/)).not.toBeInTheDocument()
  })

  describe('compares the address with the place chosen by hand', () => {
    const corrected = 'Strada Lungă 9, Arad'
    const otherNumber = () => json({ difference: 'NUMBER', onMap: '9', corrected })

    test('and corrects the number only if the company agrees', async () => {
      const calls = serve({ ...list, [check(44.5)]: otherNumber })
      const user = await openAndFind()
      await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
      expect(await screen.findByText('Pe hartă, aici e numărul 9.')).toBeInTheDocument()
      expect(screen.getByLabelText('Adresă')).toHaveValue(ADDRESS)

      await user.click(screen.getByRole('button', { name: 'Scrie 9 în adresă' }))

      expect(screen.getByLabelText('Adresă')).toHaveValue(corrected)
      expect(screen.queryByText(/Pe hartă, aici e/)).not.toBeInTheDocument()
      expect(screen.getByLabelText('Loc')).toHaveTextContent('44.5, 26.5')
      await user.click(await screen.findByRole('radio', { name: 'Mega Image · 3 m' }))
      await user.click(screen.getByRole('button', { name: SEND }))
      await waitFor(() => expect(changesIn(calls)).toHaveLength(1))
      expect(changesIn(calls)[0]?.body).toMatchObject({ address: corrected })
    })

    test('and keeps the written number when the company says so', async () => {
      serve({ ...list, [check(44.5)]: otherNumber })
      const user = await openAndFind()
      await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))

      await user.click(await screen.findByRole('button', { name: 'Las adresa mea' }))

      expect(screen.getByLabelText('Adresă')).toHaveValue(ADDRESS)
      expect(screen.queryByText(/Pe hartă, aici e/)).not.toBeInTheDocument()
    })

    test('and warns about another street or city, without blocking', async () => {
      const calls = serve({
        ...list,
        [FAR_PLACE]: () => json([]),
        [check(44.5)]: () => json({ difference: 'STREET', onMap: 'Strada Scurtă', corrected: null }),
        [check(44.6)]: () => json({ difference: 'LOCALITY', onMap: 'Lugoj', corrected: null }),
      })
      const user = await openAndFind()
      await user.type(screen.getByLabelText('Nume în aplicație'), 'Colț')
      await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
      expect(await screen.findByText(/aici e Strada Scurtă\. Verifică strada/)).toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: 'Alege departe' }))
      expect(await screen.findByText(/aici e Lugoj\. Verifică localitatea/)).toBeInTheDocument()
      expect(screen.queryByText(/Strada Scurtă/)).not.toBeInTheDocument()
      const send = screen.getByRole('button', { name: SEND })
      await waitFor(() => expect(send).toBeEnabled())
      await user.click(send)

      await waitFor(() => expect(changesIn(calls)).toHaveLength(1))
    })

    test('and forgets the answer when the address is written again', async () => {
      serve({ ...list, [check(44.5)]: otherNumber })
      const user = await openAndFind()
      await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
      await screen.findByText('Pe hartă, aici e numărul 9.')

      await user.type(screen.getByLabelText('Adresă'), ' bis')

      expect(screen.queryByText(/Pe hartă, aici e/)).not.toBeInTheDocument()
    })
  })

  test('takes the name of the chosen shop, unless the company typed its own', async () => {
    const shops = [mapShops[0], { ...mapShops[1], latitude: 44.6 }]
    serve({ ...list, [PICKED_PLACE]: () => json(shops), [FAR_PLACE]: () => json(shops) })
    const user = await openAndFind()
    const name = screen.getByLabelText('Nume în aplicație')
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    await user.click(await screen.findByRole('button', { name: 'Pin Farmacia Alfa' }))
    expect(name).toHaveValue('Farmacia Alfa')

    await user.click(await screen.findByRole('button', { name: 'Pin Mega Image' }))
    expect(name).toHaveValue('Mega Image')

    await user.type(name, ' Centru')
    await user.click(await screen.findByRole('button', { name: 'Pin Farmacia Alfa' }))
    expect(name).toHaveValue('Mega Image Centru')
  })

  test('has to say which map shop it is, or that it is none of them', async () => {
    const calls = serve(list)
    const user = await openAndFind()
    await user.type(screen.getByLabelText('Nume în aplicație'), 'Colț')
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    await screen.findByRole('radio', { name: 'Mega Image · 3 m' })
    await user.click(screen.getByRole('button', { name: SEND }))
    expect(changesIn(calls)).toHaveLength(0)

    await user.click(screen.getByRole('radio', { name: 'Niciunul dintre ele' }))
    await user.click(screen.getByRole('button', { name: SEND }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(1))
    expect(changesIn(calls)[0]?.body).toMatchObject({ name: 'Colț', shopId: null })
  })

  test('asks about the shops again when it is moved far from where none was answered', async () => {
    const calls = serve({
      ...list,
      [NEXT_PLACE]: () => json(mapShops),
      [FAR_PLACE]: () => json([mapShops[1]]),
    })
    const user = await openAndFind()
    await user.type(screen.getByLabelText('Nume în aplicație'), 'Colț')
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    await user.click(await screen.findByRole('radio', { name: 'Niciunul dintre ele' }))

    await user.click(screen.getByRole('button', { name: 'Alege la 50 m' }))
    expect(await screen.findByRole('radio', { name: 'Niciunul dintre ele' })).toBeChecked()

    await user.click(screen.getByRole('button', { name: 'Alege departe' }))
    expect(await screen.findByRole('radio', { name: 'Farmacia Alfa · 40 m' })).not.toBeChecked()
    expect(screen.getByRole('radio', { name: 'Niciunul dintre ele' })).not.toBeChecked()
    await user.click(screen.getByRole('button', { name: SEND }))
    expect(changesIn(calls)).toHaveLength(0)
  })

  test('stays linked to a large shop when the shops cannot be read again', async () => {
    const large = { ...mapShops[0], name: 'Auchan', latitude: 44.5017, distanceMeters: 189 }
    const calls = serve({
      ...list,
      [PICKED_PLACE]: () => json([large]),
      [NEXT_PLACE]: () => failure(503, 'SHOP_DETAILS_UNAVAILABLE'),
    })
    const user = await openAndFind()
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    await user.click(await screen.findByRole('radio', { name: 'Auchan · 189 m' }))
    expect(screen.getByRole('radio', { name: 'Auchan · 189 m' })).toBeChecked()

    await user.click(screen.getByRole('button', { name: 'Alege la 50 m' }))
    expect(await screen.findByText(/nu pot fi citite acum/)).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: 'Auchan' })).toBeChecked()
    await user.click(screen.getByRole('button', { name: SEND }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(1))
    expect(changesIn(calls)[0]?.body).toMatchObject({ name: 'Auchan', shopId: 'osm:node:5' })
  })

  test('can be sent when the map shops cannot be read', async () => {
    const calls = serve({
      ...list,
      [PICKED_PLACE]: () => failure(503, 'SHOP_DETAILS_UNAVAILABLE'),
      'POST /api/company/stores': () => failure(409, 'STORE_CHANGED'),
    })
    const user = await openAndFind()
    await user.type(screen.getByLabelText('Nume în aplicație'), 'Colț')
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    expect(await screen.findByText(/nu pot fi citite acum/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: SEND }))

    expect(await screen.findByText(/s-a schimbat între timp/)).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toMatchObject({ shopId: null })
    expect(screen.getByLabelText('Nume în aplicație')).toHaveValue('Colț')
  })
})

describe('changing a store', () => {
  const list = {
    'GET /api/company/me': () => json(company),
    'GET /api/company/managers': () => json([manager]),
    'GET /api/company/stores': () => json([store]),
    [SAVED_PLACE]: () => json(mapShops),
    [check(44.5, store.address)]: same,
  }

  test('keeps the exact place and the map shop when only the name changes', async () => {
    const calls = serve({
      ...list,
      'PUT /api/company/stores/4': () => json({ ...store, name: 'Colț Nou', version: 4 }),
    })
    const user = open('/firma/magazine/4')
    expect(await screen.findByRole('radio', { name: 'Mega Image · 3 m' })).toBeChecked()

    await user.type(screen.getByLabelText('Nume în aplicație'), ' Nou')
    await user.click(screen.getByRole('button', { name: SEND }))

    expect(await screen.findByText('„Colț Nou” a fost salvat.')).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toEqual({
      name: 'Colț Nou',
      address: 'Strada Lungă 1',
      latitude: 44.42681234567,
      longitude: 26.1025,
      shopId: 'osm:node:5',
      managerId: null,
      version: 3,
    })
  })

  test('says that the products have to be uploaded again after a move', async () => {
    const stocked = { ...store, hasProducts: true }
    serve({
      ...list,
      'GET /api/company/stores': () => json([stocked]),
      'PUT /api/company/stores/4': () => json({ ...stocked, version: 4, productsOutdated: true }),
    })
    const user = open('/firma/magazine/4')
    expect(
      await screen.findByText('Dacă schimbi adresa sau locul, încarcă din nou produsele.'),
    ).toBeInTheDocument()
    await screen.findByRole('radio', { name: 'Mega Image · 3 m' })

    await user.type(screen.getByLabelText('Adresă'), ' bis')
    await user.click(screen.getByRole('button', { name: SEND }))

    expect(
      await screen.findByText('„Colț” a fost salvat. Încarcă din nou produsele.'),
    ).toBeInTheDocument()
  })

  test('cannot send the old place while a new address is searched', async () => {
    let answer: (response: Response) => void = () => {}
    const calls = serve({
      ...list,
      [PICKED_PLACE]: () => json(mapShops),
      [FIND]: () => new Promise<Response>((resolve) => (answer = resolve)),
      'PUT /api/company/stores/4': () => json({ ...store, version: 4 }),
    })
    const user = open('/firma/magazine/4')
    await screen.findByRole('radio', { name: 'Mega Image · 3 m' })
    const address = screen.getByLabelText('Adresă')
    await user.clear(address)
    await user.type(address, `${ADDRESS}{Enter}`)

    expect(await screen.findByRole('button', { name: 'Se caută...' })).toBeDisabled()
    await user.type(address, ' bis{Enter}')
    expect(address).toHaveValue(ADDRESS)
    expect(calls.filter((call) => call.path.includes('/map/address?'))).toHaveLength(1)
    expect(screen.getByLabelText('Loc')).toHaveTextContent('neales')
    await user.click(screen.getByRole('button', { name: SEND }))
    expect(changesIn(calls)).toHaveLength(0)

    answer(json(exact))
    const shop = await screen.findByRole('radio', { name: 'Mega Image · 3 m' })
    expect(shop).not.toBeChecked()
    expect(screen.queryByRole('radio', { name: 'Cel ales până acum' })).not.toBeInTheDocument()
    await user.click(shop)
    await user.click(screen.getByRole('button', { name: SEND }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(1))
    expect(changesIn(calls)[0]?.body).toMatchObject({
      address: ADDRESS,
      latitude: 44.5,
      longitude: 26.5,
    })
  })

  test('asks for the map shop again when the place is moved far away', async () => {
    const calls = serve({ ...list, [PICKED_PLACE]: () => json([mapShops[1]]) })
    const user = open('/firma/magazine/4')
    expect(await screen.findByRole('radio', { name: 'Mega Image · 3 m' })).toBeChecked()

    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))

    expect(await screen.findByRole('radio', { name: 'Farmacia Alfa · 40 m' })).not.toBeChecked()
    expect(screen.queryByRole('radio', { name: 'Cel ales până acum' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: SEND }))
    expect(changesIn(calls)).toHaveLength(0)
  })

  test('keeps a map shop that is not around anymore, unless another one is chosen', async () => {
    const calls = serve({
      ...list,
      [SAVED_PLACE]: () => json([mapShops[1]]),
      'PUT /api/company/stores/4': () => json(store),
    })
    const user = open('/firma/magazine/4')
    expect(await screen.findByRole('radio', { name: 'Cel ales până acum' })).toBeChecked()

    await user.click(screen.getByRole('button', { name: SEND }))

    expect(await screen.findByText('Nu ai schimbat nimic.')).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toMatchObject({ shopId: 'osm:node:5' })
  })

  test('keeps what was typed when the store changed meanwhile', async () => {
    let version = 3
    const calls = serve({
      ...list,
      'GET /api/company/stores': () => json([{ ...store, version }]),
      'PUT /api/company/stores/4': () => {
        version = 4
        return failure(409, 'STORE_CHANGED')
      },
    })
    const user = open('/firma/magazine/4')
    await screen.findByRole('radio', { name: 'Mega Image · 3 m' })
    await user.type(screen.getByLabelText('Nume în aplicație'), ' Nou')

    await user.click(screen.getByRole('button', { name: SEND }))
    expect(await screen.findByText(/s-a schimbat între timp/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: SEND }))

    await waitFor(() => expect(changesIn(calls)).toHaveLength(2))
    expect(changesIn(calls)[1]?.body).toMatchObject({ name: 'Colț Nou', version: 4 })
  })

  test('says when the store does not exist', async () => {
    serve(list)

    open('/firma/magazine/9')

    expect(await screen.findByRole('alert')).toHaveTextContent('Magazinul nu există.')
  })
})
