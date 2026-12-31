import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ComponentProps } from 'react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, test, vi } from 'vitest'
import { App } from '../../App'
import type { Manager, MapShop, Store, StorePlace } from '../../api/types'
import { type Call, failure, json, serve } from '../../test/server'
import type { StoreMap } from './StoreMap'

vi.mock('./StoreMap', () => ({
  StoreMap: ({ position, center, onPick }: ComponentProps<typeof StoreMap>) => (
    <>
      <output aria-label="Loc">
        {position ? `${position.latitude}, ${position.longitude}` : 'neales'}
      </output>
      <output aria-label="Centru">{center?.latitude}</output>
      <button type="button" onClick={() => onPick({ latitude: 46.2, longitude: 21.3 })}>
        Alege pe hartă
      </button>
    </>
  ),
}))

const PAGE = '/firma/mai-multe-magazine'
const STORES = 'GET /api/company/stores'
const MANAGERS = 'GET /api/company/managers'
const ADD_STORE = 'POST /api/company/stores'
const ADD_MANAGER = 'POST /api/company/managers'
const HEADER = 'magazin;adresa;cod postal;responsabil;email;telefon'
const CODE = '310012'
const exact: StorePlace = {
  latitude: 46.18,
  longitude: 21.31,
  exact: true,
  shopId: null,
  shopUnclear: false,
}
const mega: MapShop = {
  shopId: 'osm:node:5',
  name: 'Mega Image',
  latitude: 46.18,
  longitude: 21.31,
  distanceMeters: 5,
}

function shopsAt(latitude: number, longitude: number, name: string) {
  const query = new URLSearchParams({
    latitude: String(latitude),
    longitude: String(longitude),
    name,
  })
  return `GET /api/company/map/shops?${query}`
}

function placeOf(name: string, address: string) {
  const query = new URLSearchParams({ name, address: `${address}, ${CODE}` })
  return `GET /api/company/map/store-place?${query}`
}

function open(handlers: Parameters<typeof serve>[0], stores: Partial<Store>[] = []) {
  const managers: Manager[] = []
  const calls = serve({
    'GET /api/company/me': () =>
      json({ name: 'Lactate SRL', email: 'firma@example.com', role: 'ADMIN' }),
    [STORES]: () => json(stores),
    [MANAGERS]: () => json(managers),
    [ADD_STORE]: (call) => {
      stores.push({ ...(call.body as Store), id: stores.length + 1, status: 'ACTIVE' })
      return json(stores.at(-1), 201)
    },
    [ADD_MANAGER]: (call) => {
      const added = { id: 9 + managers.length, enabled: true, passwordSet: false }
      managers.push({ ...(call.body as Manager), ...added })
      return json(managers.at(-1), 201)
    },
    [shopsAt(46.2, 21.3, 'Colț')]: () => json([]),
    [shopsAt(46.18, 21.31, 'Colț')]: () => json([]),
    ...handlers,
  })
  render(
    <MemoryRouter initialEntries={[PAGE]}>
      <App />
    </MemoryRouter>,
  )
  return { calls, user: userEvent.setup() }
}

async function upload(user: ReturnType<typeof userEvent.setup>, ...rows: string[]) {
  const withCode = rows.map((row) => row.replace(/^[^;]*;[^;]*/, `$&;${CODE}`))
  await user.upload(
    await screen.findByLabelText('Fișier CSV'),
    new File([[HEADER, ...withCode].join('\n')], 'magazine.csv', { type: 'text/csv' }),
  )
  await user.click(screen.getByRole('button', { name: 'Adaugă magazinele' }))
}

function changesIn(calls: Call[]) {
  return calls.filter((call) => call.method !== 'GET')
}

beforeEach(() => sessionStorage.setItem('session:firma', 'abc'))

describe('stores from a file', () => {
  test('are added with their managers, each invited once', async () => {
    const { calls, user } = open({
      [placeOf('Mega Image Gară', 'Str. Gării 2, Arad')]: () =>
        json({ ...exact, shopId: 'osm:node:5' }),
      [placeOf('Colț', 'Str. Lungă 4, Arad')]: () => json(exact),
      [placeOf('Piață', 'Piața Mare 2, Arad')]: () => json(exact),
    })

    await upload(
      user,
      'Mega Image Gară;Str. Gării 2, Arad;Ana Pop;ana@example.com;0722 000 000',
      'Colț;Str. Lungă 4, Arad;Ana Pop;Ana@Example.com;',
      'Piață;Piața Mare 2, Arad;;;',
    )

    expect(
      await screen.findByText('Am adăugat 3 magazine. Am trimis link la 1 responsabil.'),
    ).toBeInTheDocument()
    const place = { latitude: 46.18, longitude: 21.31 }
    expect(changesIn(calls).map((call) => call.body)).toEqual([
      { name: 'Ana Pop', email: 'ana@example.com', phone: '0722 000 000' },
      {
        name: 'Mega Image Gară',
        address: 'Str. Gării 2, Arad, 310012',
        ...place,
        shopId: 'osm:node:5',
        managerId: 9,
      },
      { name: 'Colț', address: 'Str. Lungă 4, Arad, 310012', ...place, shopId: null, managerId: 9 },
      {
        name: 'Piață',
        address: 'Piața Mare 2, Arad, 310012',
        ...place,
        shopId: null,
        managerId: null,
      },
    ])
    expect(calls.filter((call) => call.path === '/api/company/stores')).toHaveLength(4)
  })

  test('already added are not searched again', async () => {
    const { calls, user } = open({}, [{ name: 'COLȚ', address: 'str. lungă 4, arad 310012' }])

    await upload(user, 'Colț;Str. Lungă 4, Arad')

    expect(await screen.findByText('1 magazin era adăugat deja.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(0)
  })

  test.each([
    [null, 'Ana Pop;ana@example.com;'],
    [{ id: 9, name: 'Dan Ion' }, 'Ana Pop;ana@example.com;'],
  ])('already added with the manager %j keep it, and the page says so', async (manager, row) => {
    const { calls, user } = open({}, [
      { name: 'Colț', address: 'Str. Lungă 4, Arad, 310012', manager },
    ])

    await upload(user, `Colț;Str. Lungă 4, Arad;${row}`)

    expect(await screen.findByText(/Nu am schimbat responsabilul la: Colț\./)).toBeInTheDocument()
    expect(screen.getByText('1 magazin era adăugat deja.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(0)
  })

  test('already added with the manager from the file need nothing', async () => {
    const ana = { id: 9, name: 'Ana Pop', email: 'ana@example.com', phone: null, enabled: true }
    const { user } = open({ [MANAGERS]: () => json([{ ...ana, passwordSet: true }]) }, [
      { name: 'Colț', address: 'Str. Lungă 4, Arad, 310012', manager: { id: 9, name: 'Ana Pop' } },
    ])

    await upload(user, 'Colț;Str. Lungă 4, Arad;Ana Pop;ana@example.com;')

    expect(await screen.findByText('1 magazin era adăugat deja.')).toBeInTheDocument()
    expect(screen.queryByText(/Nu am schimbat responsabilul/)).not.toBeInTheDocument()
  })

  test.each([[json({ ...exact, exact: false })], [failure(404, 'ADDRESS_NOT_FOUND')]])(
    'saved before without a postal code are neither skipped nor doubled',
    async (answer) => {
      const { calls, user } = open({ [placeOf('Colț', 'Str. Lungă 4, Arad')]: () => answer }, [
        { name: 'Colț', address: 'Str. Lungă 4, Arad' },
      ])

      await upload(user, 'Colț;Str. Lungă 4, Arad')

      const list = within(await screen.findByRole('region', { name: 'De pus pe hartă' }))
      expect(list.getByText(/Ai deja „Colț” la Str\. Lungă 4, Arad\./)).toBeInTheDocument()
      expect(changesIn(calls)).toHaveLength(0)
      await user.click(list.getByRole('button', { name: 'Pune pe hartă' }))
      expect(await screen.findByLabelText('Nume în aplicație')).toHaveValue('Colț')
    },
  )

  test('with mistakes in the file are not added at all', async () => {
    const { calls, user } = open({})

    await upload(user, 'Colț;', 'Piață;Piața Mare 2, Arad')

    const row = within(await screen.findByRole('table', { name: 'Greșeli în fișier' }))
    expect(row.getByText('Lipsește adresa.')).toBeInTheDocument()
    expect(calls.map((call) => call.path)).toEqual(['/api/company/me'])
  })

  test('without an exact place are put on the map by hand', async () => {
    const { calls, user } = open({
      [placeOf('Colț', 'Str. Lungă, Arad')]: () => json({ ...exact, exact: false }),
    })
    await upload(user, 'Colț;Str. Lungă, Arad;Ana Pop;ana@example.com;')
    const list = within(await screen.findByRole('region', { name: 'De pus pe hartă' }))
    expect(list.getByText('Nu am găsit locul exact.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(0)

    await user.click(list.getByRole('button', { name: 'Pune pe hartă' }))
    expect(await screen.findByLabelText('Nume în aplicație')).toHaveValue('Colț')
    expect(screen.getByLabelText('Loc')).toHaveTextContent('neales')
    expect(screen.getByLabelText('Centru')).toHaveTextContent('46.18')
    expect(screen.getByLabelText('Emailul responsabilului')).toHaveValue('ana@example.com')
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(
      await screen.findByText('Am adăugat 1 magazin. Am trimis link la 1 responsabil.'),
    ).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'De pus pe hartă' })).not.toBeInTheDocument()
    expect(changesIn(calls)[1]?.body).toMatchObject({ latitude: 46.2, managerId: 9 })
  })

  test('with more possible shops on the map wait for a choice', async () => {
    const shops = [mega, { ...mega, shopId: 'osm:node:6', distanceMeters: 90 }]
    const { calls, user } = open({
      [placeOf('Mega Image', 'Str. Gării 2, Arad')]: () => json({ ...exact, shopUnclear: true }),
      [shopsAt(46.18, 21.31, 'Mega Image')]: () => json(shops),
    })
    await upload(user, 'Mega Image;Str. Gării 2, Arad')
    expect(
      await screen.findByText('Nu e clar care e magazinul tău pe hartă.'),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Pune pe hartă' }))
    await user.click(await screen.findByRole('radio', { name: 'Mega Image · 90 m' }))
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByText('Am adăugat 1 magazin.')).toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toMatchObject({ latitude: 46.18, shopId: 'osm:node:6' })
  })

  test('that failed are tried again without repeating the others', async () => {
    let isMailWorking = false
    const { calls, user } = open({
      [placeOf('Colț', 'Str. Lungă 4, Arad')]: () => json(exact),
      [placeOf('Piață', 'Piața Mare 2, Arad')]: () => json(exact),
      [ADD_MANAGER]: () =>
        isMailWorking
          ? json({ id: 9, name: 'Ana Pop', email: 'ana@example.com', enabled: true }, 201)
          : failure(503, 'EMAIL_UNAVAILABLE'),
    })
    await upload(
      user,
      'Colț;Str. Lungă 4, Arad;Ana Pop;ana@example.com;',
      'Piață;Piața Mare 2, Arad',
    )
    const list = within(await screen.findByRole('region', { name: 'Neadăugate' }))
    expect(list.getByRole('alert')).toHaveTextContent('Emailul nu poate fi trimis acum.')
    expect(screen.getByText('Am adăugat 1 magazin.')).toBeInTheDocument()

    isMailWorking = true
    await user.click(list.getByRole('button', { name: 'Încearcă din nou' }))

    expect(
      await screen.findByText('Am adăugat 2 magazine. Am trimis link la 1 responsabil.'),
    ).toBeInTheDocument()
    expect(changesIn(calls).filter((call) => call.path === '/api/company/stores')).toHaveLength(2)
  })

  test('next to one with the same name are not added without asking', async () => {
    const { calls, user } = open(
      { [placeOf('Colț', 'Str. Lungă 4, Arad')]: () => json({ ...exact, shopUnclear: true }) },
      [{ name: 'Colț Arad', address: 'Strada Lungă 4', latitude: 46.1801, longitude: 21.31 }],
    )

    await upload(user, 'Colț;Str. Lungă 4, Arad')

    const list = within(await screen.findByRole('region', { name: 'De pus pe hartă' }))
    expect(list.getByText(/Ai deja „Colț Arad” la Strada Lungă 4/)).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(0)
  })

  test.each([
    [{ enabled: false }, 'Ana Pop e dezactivat.'],
    [{ name: 'Dan Ion' }, 'ana@example.com e al lui Dan Ion, nu al lui Ana Pop.'],
  ])('are not given to a manager that is %j', async (change, message) => {
    const ana = { id: 9, name: 'Ana Pop', email: 'ana@example.com', phone: null, enabled: true }
    const { calls, user } = open({
      [MANAGERS]: () => json([{ ...ana, passwordSet: true, ...change }]),
    })

    await upload(user, 'Colț;Str. Lungă 4, Arad;Ana Pop;ana@example.com;')

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    await user.click(screen.getByRole('button', { name: 'Pune pe hartă' }))
    expect(await screen.findByLabelText('Responsabil')).toHaveDisplayValue('Responsabil nou...')
    expect(changesIn(calls)).toHaveLength(0)
  })

  test('keep the new manager when the store cannot be saved', async () => {
    let isSaved = false
    const { calls, user } = open({
      [placeOf('Colț', 'Str. Lungă, Arad')]: () => json({ ...exact, exact: false }),
      [ADD_STORE]: () => (isSaved ? json({}, 201) : failure(409, 'STORE_ALREADY_CLAIMED')),
    })
    await upload(user, 'Colț;Str. Lungă, Arad;Ana Pop;ana@example.com;')
    await user.click(await screen.findByRole('button', { name: 'Pune pe hartă' }))
    await user.click(await screen.findByRole('button', { name: 'Alege pe hartă' }))
    expect(screen.getByRole('button', { name: 'Alt fișier' })).toBeDisabled()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('deja al altei firme')

    await user.click(screen.getByRole('button', { name: 'Renunță' }))
    await user.click(screen.getByRole('button', { name: 'Pune pe hartă' }))
    expect(await screen.findByLabelText('Responsabil')).toHaveDisplayValue('Ana Pop')
    isSaved = true
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(
      await screen.findByText('Am adăugat 1 magazin. Am trimis link la 1 responsabil.'),
    ).toBeInTheDocument()
    expect(changesIn(calls).filter(({ path }) => path.endsWith('managers'))).toHaveLength(1)
  })

  test('saved although the answer was lost are not added again by hand', async () => {
    const stores: Partial<Store>[] = []
    const { calls, user } = open(
      {
        [placeOf('Colț', 'Str. Lungă 4, Arad')]: () => json(exact),
        [ADD_STORE]: (call) => {
          stores.push(call.body as Store)
          return new TypeError('Failed to fetch')
        },
      },
      stores,
    )
    await upload(user, 'Colț;Str. Lungă 4, Arad')
    await user.click(await screen.findByRole('button', { name: 'Pune pe hartă' }))

    expect(await screen.findByText('1 magazin era adăugat deja.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Nume în aplicație')).not.toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('are not added twice when the answer of the form is lost', async () => {
    const stores: Partial<Store>[] = []
    const { calls, user } = open(
      {
        [placeOf('Colț', 'Str. Lungă, Arad')]: () => json({ ...exact, exact: false }),
        [ADD_STORE]: (call) => {
          stores.push(call.body as Store)
          return new TypeError('Failed to fetch')
        },
      },
      stores,
    )
    await upload(user, 'Colț;Str. Lungă, Arad')
    await user.click(await screen.findByRole('button', { name: 'Pune pe hartă' }))
    await user.type(await screen.findByLabelText('Nume în aplicație'), ' Nou')
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))
    expect(await screen.findByRole('alert')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Renunță' }))
    await user.click(screen.getByRole('button', { name: 'Pune pe hartă' }))

    expect(await screen.findByText('1 magazin era adăugat deja.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('that turn out to be saved already do not lose the manager silently', async () => {
    const { calls, user } = open(
      { [placeOf('Colț', 'Str. Lungă, Arad')]: () => json({ ...exact, exact: false }) },
      [{ name: 'Colț Nou', address: 'Str. Lungă, Arad, 310012', manager: null }],
    )
    await upload(user, 'Colț;Str. Lungă, Arad;Ana Pop;ana@example.com;')
    await user.click(await screen.findByRole('button', { name: 'Pune pe hartă' }))
    await user.type(await screen.findByLabelText('Nume în aplicație'), ' Nou')
    await user.click(screen.getByRole('button', { name: 'Alege pe hartă' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByText(/Nu am schimbat responsabilul la: Colț\./)).toBeInTheDocument()
    expect(changesIn(calls).map(({ path }) => path)).toEqual(['/api/company/managers'])
  })

  test('keep the last choices when the first answer was lost', async () => {
    const stores: Partial<Store>[] = []
    const { calls, user } = open(
      {
        [placeOf('Colț', 'Str. Lungă, Arad')]: () => json({ ...exact, exact: false }),
        [ADD_STORE]: (call) => {
          stores.push({ ...(call.body as Store), id: 4, version: 2 })
          return new TypeError('Failed to fetch')
        },
        'PUT /api/company/stores/4': (call) => json(call.body),
      },
      stores,
    )
    await upload(user, 'Colț;Str. Lungă, Arad')
    await user.click(await screen.findByRole('button', { name: 'Pune pe hartă' }))
    await user.click(await screen.findByRole('button', { name: 'Alege pe hartă' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Salvează' }))
    await screen.findByRole('alert')

    await user.type(screen.getByLabelText('Adresă'), ' bis')
    await user.click(screen.getByRole('button', { name: 'Salvează' }))

    expect(await screen.findByText('Am adăugat 1 magazin.')).toBeInTheDocument()
    expect(changesIn(calls)[1]).toMatchObject({
      method: 'PUT',
      body: { address: 'Str. Lungă, Arad, 310012 bis', version: 2 },
    })
  })

  test('sent by hand are not added again by the next try', async () => {
    const stores: Partial<Store>[] = []
    let isMapWorking = false
    const { calls, user } = open(
      {
        [placeOf('Colț', 'Str. Lungă 4, Arad')]: () =>
          isMapWorking ? json(exact) : failure(503, 'MAP_UNAVAILABLE'),
        [ADD_STORE]: (call) => {
          stores.push({ ...(call.body as Store), id: 4 })
          return new TypeError('Failed to fetch')
        },
        'GET /api/company/map/address?text=Str.+Lung%C4%83+4%2C+Arad%2C+310012': () => json(exact),
      },
      stores,
    )
    await upload(user, 'Colț;Str. Lungă 4, Arad')
    await user.click(await screen.findByRole('button', { name: 'Pune pe hartă' }))
    await user.clear(await screen.findByLabelText('Nume în aplicație'))
    await user.type(screen.getByLabelText('Nume în aplicație'), 'Altfel')
    await user.click(screen.getByRole('button', { name: 'Arată pe hartă' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvează' })).toBeEnabled())
    await user.click(await screen.findByRole('button', { name: 'Salvează' }))
    await waitFor(() => expect(stores).toHaveLength(1))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Renunță' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Renunță' }))

    isMapWorking = true
    await user.click(screen.getByRole('button', { name: 'Încearcă din nou' }))

    expect(await screen.findByText('1 magazin era adăugat deja.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('are not shown as waiting when nothing could be read', async () => {
    let isOnline = false
    const { user } = open({
      [MANAGERS]: () => (isOnline ? json([]) : new TypeError('Failed to fetch')),
      [placeOf('Colț', 'Str. Lungă 4, Arad')]: () => json(exact),
    })
    await upload(user, 'Colț;Str. Lungă 4, Arad')
    expect(await screen.findByRole('alert')).toHaveTextContent('Verifică internetul.')

    isOnline = true
    await upload(user, 'Colț;Str. Lungă 4, Arad')

    expect(await screen.findByText('Am adăugat 1 magazin.')).toBeInTheDocument()
  })

  test('that cannot be saved still say who got a link', async () => {
    const { user } = open({
      [placeOf('Colț', 'Str. Lungă 4, Arad')]: () => json(exact),
      [ADD_STORE]: () => failure(409, 'STORE_ALREADY_CLAIMED'),
    })

    await upload(user, 'Colț;Str. Lungă 4, Arad;Ana Pop;ana@example.com;')

    expect(await screen.findByText('Am trimis link la 1 responsabil.')).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('deja al altei firme')
  })

  test('cannot be started twice by leaving the page and coming back', async () => {
    const answers: ((response: Response) => void)[] = []
    const { calls, user } = open({
      [STORES]: () => new Promise<Response>((resolve) => answers.push(resolve)),
      [placeOf('Colț', 'Str. Lungă 4, Arad')]: () => json(exact),
    })
    await upload(user, 'Colț;Str. Lungă 4, Arad')
    await user.click(screen.getByRole('link', { name: 'Înapoi la magazine' }))
    await waitFor(() => expect(answers).toHaveLength(2))
    answers[1]?.(json([]))
    await user.click(await screen.findByRole('link', { name: 'Mai multe magazine' }))

    expect(await screen.findByLabelText('Fișier CSV')).toBeDisabled()
    answers[0]?.(json([]))

    expect(await screen.findByText('Am adăugat 1 magazin.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('are added while another page is open, and stop at logout', async () => {
    const answers: ((response: Response) => void)[] = []
    const later = () => new Promise<Response>((resolve) => answers.push(resolve))
    const { calls, user } = open({
      [placeOf('Unu', 'Str. Lungă 1, Arad')]: later,
      [placeOf('Doi', 'Str. Lungă 2, Arad')]: later,
      [placeOf('Trei', 'Str. Lungă 3, Arad')]: later,
    })
    const added = () => changesIn(calls).map((call) => (call.body as Store).name)
    const managersRead = () => calls.filter(({ path }) => path.endsWith('managers')).length
    await upload(user, 'Unu;Str. Lungă 1, Arad', 'Doi;Str. Lungă 2, Arad', 'Trei;Str. Lungă 3, Arad')
    expect(await screen.findByText(/Se adaugă magazinul 1 din 3/)).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: 'Responsabili' }))
    await user.click(screen.getByRole('link', { name: 'Magazinele mele' }))
    await user.click(await screen.findByRole('link', { name: 'Magazin nou' }))
    expect(screen.getByText(/Așteaptă să se termine/)).toBeInTheDocument()
    expect(managersRead()).toBe(2)
    answers[0]?.(json(exact))
    await waitFor(() => expect(answers).toHaveLength(2))
    expect(added()).toEqual(['Unu'])
    await user.click(screen.getByRole('link', { name: 'Magazinele mele' }))
    await user.click(await screen.findByRole('link', { name: 'Mai multe magazine' }))
    expect(await screen.findByText(/Se adaugă magazinul 2 din 3/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Deconectare' }))
    answers[1]?.(json(exact))
    await new Promise((resolve) => setTimeout(resolve, 50))

    expect(added()).toEqual(['Unu'])
    expect(answers).toHaveLength(2)
  })
})
