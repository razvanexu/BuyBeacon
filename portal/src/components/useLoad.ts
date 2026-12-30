import { useCallback, useEffect, useState } from 'react'

export type Loading<T> =
  | { status: 'loading' }
  | { status: 'ready'; data: T }
  | { status: 'failed'; error: unknown }

export function useLoad<T>(load: () => Promise<T>) {
  const [state, setState] = useState<Loading<T>>({ status: 'loading' })
  const [version, setVersion] = useState(0)

  useEffect(() => {
    let isCurrent = true
    load().then(
      (data) => isCurrent && setState({ status: 'ready', data }),
      (error: unknown) => isCurrent && setState({ status: 'failed', error }),
    )
    return () => {
      isCurrent = false
    }
  }, [load, version])

  const reload = useCallback(() => setVersion((current) => current + 1), [])
  return { state, reload }
}
