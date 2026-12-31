import { createContext, use } from 'react'
import type { CompanyProfile } from '../../api/types'

export const AccountContext = createContext<CompanyProfile | null>(null)

export function useAccount(): CompanyProfile {
  const account = use(AccountContext)
  if (!account) throw new Error('useAccount needs a CompanyPages above it')
  return account
}
