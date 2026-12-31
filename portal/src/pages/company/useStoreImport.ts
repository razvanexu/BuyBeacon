import { useEffect, useRef, useState } from 'react'
import { ApiError } from '../../api/client'
import { errorMessage, UserError } from '../../api/errorMessage'
import type { Manager, Store, StorePlace } from '../../api/types'
import { useSession } from '../../session/SessionContext'
import { managerProblem, managerWith } from './managerWith'
import { metersBetween, type Position } from './position'
import type { StoreInput } from './StoreForm'
import { isWithoutPostalCode, plain, storeKey, type StoreRow } from './storeFile'

const NEAR_METERS = 150
const DONE: RowState['status'][] = ['added', 'known']

export type RowState =
  | { status: 'waiting' }
  | { status: 'added' }
  | { status: 'known'; hasOtherManager?: boolean }
  | { status: 'unplaced'; place: StorePlace | null; near?: Store }
  | { status: 'failed'; message: string; place: StorePlace | null }

export interface ImportRow extends StoreRow {
  state: RowState
}

export interface StoreImport {
  rows: ImportRow[]
  managers: Manager[]
  invited: number
  progress: { done: number; total: number } | null
  isRunning: boolean
  start: (stores: StoreRow[]) => Promise<void>
  retry: () => Promise<void>
  isMissing: (row: StoreRow) => Promise<boolean>
  place: (row: number, input: StoreInput, added: Manager | undefined) => Promise<void>
  clear: () => void
}

export function useStoreImport(): StoreImport {
  const { call } = useSession()
  const [rows, setRows] = useState<ImportRow[]>([])
  const [managers, setManagers] = useState<Manager[]>([])
  const [invited, setInvited] = useState<number[]>([])
  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null)
  const [isRunning, setIsRunning] = useState(false)
  const isBusy = useRef(false)
  const sentByHand = useRef(new Map<number, StoreInput[]>())
  const isOpen = useRef(true)

  useEffect(() => {
    isOpen.current = true
    return () => {
      isOpen.current = false
    }
  }, [])

  const isUnfinished = progress !== null || rows.some(({ state }) => !DONE.includes(state.status))
  useEffect(() => {
    if (!isUnfinished) return
    const askFirst = (event: BeforeUnloadEvent) => event.preventDefault()
    window.addEventListener('beforeunload', askFirst)
    return () => window.removeEventListener('beforeunload', askFirst)
  }, [isUnfinished])

  async function once(action: () => Promise<void>) {
    if (isBusy.current) throw new UserError('Se adaugă deja magazine. Așteaptă să se termine.')
    isBusy.current = true
    setIsRunning(true)
    try {
      await action()
    } finally {
      isBusy.current = false
      setIsRunning(false)
    }
  }

  function show(row: number, state: RowState) {
    setRows((shown) => shown.map((other) => (other.row === row ? { ...other, state } : other)))
  }

  function showManager(added: Manager) {
    setManagers((others) => [...others.filter(({ id }) => id !== added.id), added])
    setInvited((others) => [...others.filter((id) => id !== added.id), added.id])
  }

  async function findPlace({ name, address }: StoreRow): Promise<StorePlace | null> {
    try {
      const query = new URLSearchParams({ name, address })
      return await call<StorePlace>(`/company/map/store-place?${query}`)
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'ADDRESS_NOT_FOUND') return null
      throw failure
    }
  }

  async function readSaved() {
    const [stores, saved] = await Promise.all([
      call<Store[]>('/company/stores'),
      call<Manager[]>('/company/managers'),
    ])
    setManagers(saved)
    return { stores, team: [...saved] }
  }

  async function addAll(todo: StoreRow[], { stores, team }: { stores: Store[]; team: Manager[] }) {
    async function managerId({ manager }: StoreRow): Promise<number | null> {
      if (!manager) return null
      const saved = managerWith(manager.email, team)
      if (saved) return saved.id
      const added = await call<Manager>('/company/managers', { method: 'POST', json: manager })
      team.push(added)
      showManager(added)
      return added.id
    }

    async function add(row: StoreRow): Promise<RowState> {
      const saved = row.manager && managerWith(row.manager.email, team)
      const known = stores.find((store) => storeKey(store) === storeKey(row))
      if (known) {
        const hasOtherManager = row.manager !== null && (!saved || saved.id !== known.manager?.id)
        return { status: 'known', hasOtherManager }
      }
      const problem = saved && row.manager && managerProblem(saved, row.manager)
      if (problem) return { status: 'failed', message: problem, place: null }
      let place: StorePlace | null = null
      try {
        place = await findPlace(row)
        const near =
          stores.find((store) => isWithoutPostalCode(store, row)) ??
          (place?.exact ? storeAt(place, row.name, stores) : undefined)
        if (near || !place?.exact || place.shopUnclear) return { status: 'unplaced', place, near }
        if (!isOpen.current) return { status: 'waiting' }
        const json: StoreInput = {
          name: row.name,
          address: row.address,
          latitude: place.latitude,
          longitude: place.longitude,
          shopId: place.shopId,
          managerId: await managerId(row),
        }
        stores.push(await call<Store>('/company/stores', { method: 'POST', json }))
        return { status: 'added' }
      } catch (failure) {
        return { status: 'failed', message: errorMessage(failure), place }
      }
    }

    try {
      for (const [done, row] of todo.entries()) {
        setProgress({ done, total: todo.length })
        const state = await add(row)
        if (!isOpen.current) return
        show(row.row, state)
      }
    } finally {
      setProgress(null)
    }
  }

  async function start(todo: StoreRow[]) {
    const saved = await readSaved()
    setInvited([])
    sentByHand.current.clear()
    setRows(todo.map((store) => ({ ...store, state: { status: 'waiting' } })))
    await addAll(todo, saved)
  }

  async function retry() {
    const saved = await readSaved()
    const failed = rows.filter(({ state }) => ['waiting', 'failed'].includes(state.status))
    const sent = failed.filter(({ row }) => savedByHand(saved.stores, row))
    sent.forEach(({ row }) => show(row, { status: 'known' }))
    await addAll(
      failed.filter((row) => !sent.includes(row)),
      saved,
    )
  }

  function savedByHand(stores: Store[], row: number): Store | undefined {
    const sent = (sentByHand.current.get(row) ?? []).map(storeKey)
    return stores.find((store) => sent.includes(storeKey(store)))
  }

  async function isMissing(row: StoreRow): Promise<boolean> {
    const { stores } = await readSaved()
    const isSaved =
      stores.some((store) => storeKey(store) === storeKey(row)) ||
      savedByHand(stores, row.row) !== undefined
    if (isSaved) show(row.row, { status: 'known' })
    return !isSaved
  }

  async function place(row: number, json: StoreInput, added: Manager | undefined) {
    if (added) showManager(added)
    const stores = await call<Store[]>('/company/stores')
    const mine = savedByHand(stores, row)
    const other = stores.find((store) => storeKey(store) === storeKey(json))
    if (!mine && other) {
      const hasOtherManager = json.managerId !== null && json.managerId !== other.manager?.id
      show(row, { status: 'known', hasOtherManager })
      return
    }
    sentByHand.current.set(row, [...(sentByHand.current.get(row) ?? []), json])
    if (mine) {
      const change = { ...json, version: mine.version }
      await call<Store>(`/company/stores/${mine.id}`, { method: 'PUT', json: change })
    } else {
      await call<Store>('/company/stores', { method: 'POST', json })
    }
    show(row, { status: 'added' })
  }

  return {
    rows,
    managers,
    invited: invited.length,
    progress,
    isRunning,
    start: (todo) => once(() => start(todo)),
    retry: () => once(retry),
    isMissing,
    place: (row, input, added) => once(() => place(row, input, added)),
    clear: () => setRows([]),
  }
}

function storeAt(place: Position, name: string, stores: Store[]): Store | undefined {
  return stores.find(
    (store) => isPartOfName(store.name, name) && metersBetween(place, store) <= NEAR_METERS,
  )
}

function isPartOfName(one: string, other: string): boolean {
  const first = plain(one).split(' ')
  const second = plain(other).split(' ')
  return (
    first.every((word) => second.includes(word)) || second.every((word) => first.includes(word))
  )
}
