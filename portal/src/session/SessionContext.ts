import { createContext, use } from 'react'
import type { RequestOptions } from '../api/client'

export interface Session {
  call: <T>(path: string, options?: Omit<RequestOptions, 'token'>) => Promise<T>
  logout: () => void
}

export const SessionContext = createContext<Session | null>(null)

export function useSession(): Session {
  const session = use(SessionContext)
  if (!session) throw new Error('useSession needs a SessionGate above it')
  return session
}
