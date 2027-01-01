import { createContext, use, useState } from 'react'
import type { Store, StoreApiKey } from '../../api/types'

interface NewKey extends StoreApiKey {
  madeFrom: Store
}

interface NewKeys {
  keys: Record<number, NewKey | null>
  setKey: (storeId: number, key: NewKey | null) => void
}

export const NewKeysContext = createContext<NewKeys | null>(null)

export function useNewKeysState(): NewKeys {
  const [keys, setKeys] = useState<NewKeys['keys']>({})
  return { keys, setKey: (storeId, key) => setKeys((current) => ({ ...current, [storeId]: key })) }
}

export function useNewKey(store: Store) {
  const newKeys = use(NewKeysContext)
  if (!newKeys) throw new Error('useNewKey needs a NewKeysContext above it')
  const { keys, setKey } = newKeys
  const made = keys[store.id]
  const isCurrent = made?.madeFrom === store || made?.createdAt === store.apiKeyCreatedAt
  return {
    newKey: made && isCurrent ? made.key : null,
    show: (key: StoreApiKey) => setKey(store.id, { ...key, madeFrom: store }),
    hide: () => setKey(store.id, null),
  }
}
