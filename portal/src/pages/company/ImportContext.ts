import { createContext, use } from 'react'
import type { StoreImport } from './useStoreImport'

export const ImportContext = createContext<StoreImport | null>(null)

export function useImport(): StoreImport {
  const storeImport = use(ImportContext)
  if (!storeImport) throw new Error('useImport needs an ImportContext above it')
  return storeImport
}
