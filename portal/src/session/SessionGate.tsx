import { type ReactNode, useMemo, useState } from 'react'
import { ApiError, request } from '../api/client'
import { SESSION_EXPIRED } from '../api/errorMessage'
import { LoginPage } from '../pages/LoginPage'
import { type Session, SessionContext } from './SessionContext'
import type { Section } from './sections'

interface SessionGateProps {
  section: Section
  children: ReactNode
}

export function SessionGate({ section, children }: SessionGateProps) {
  const storageKey = `session:${section.key}`
  const [token, setToken] = useState(() => sessionStorage.getItem(storageKey))
  const [notice, setNotice] = useState<string | null>(null)

  const session = useMemo<Session | null>(() => {
    if (!token) return null
    const end = (reason: string | null) => {
      if (sessionStorage.getItem(storageKey) !== token) return
      sessionStorage.removeItem(storageKey)
      setToken(null)
      setNotice(reason)
    }
    return {
      call: async (path, options) => {
        try {
          return await request(path, { ...options, token })
        } catch (error) {
          if (error instanceof ApiError && error.status === 401) end(SESSION_EXPIRED)
          throw error
        }
      },
      logout: () => end(null),
    }
  }, [token, storageKey])

  async function login(email: string, password: string) {
    const answer = await request<{ token: string }>(section.loginPath, {
      method: 'POST',
      json: { email, password },
    })
    await request(section.checkPath, { token: answer.token })
    sessionStorage.setItem(storageKey, answer.token)
    setNotice(null)
    setToken(answer.token)
  }

  if (!session) return <LoginPage title={section.title} notice={notice} onLogin={login} />
  return <SessionContext value={session}>{children}</SessionContext>
}
