import { type SetStateAction, useCallback, useEffect, useRef, useState } from 'react'

export type Loading<T> =
  | { status: 'loading' }
  | { status: 'ready'; data: T; reloadError: unknown }
  | { status: 'failed'; error: unknown }

export function useLoad<T>(load: () => Promise<T>) {
  const [state, setState] = useState<Loading<T>>({ status: 'loading' })
  const lastRead = useRef<symbol | null>(null)

  const read = useCallback(
    async (isReload: boolean) => {
      const id = Symbol()
      lastRead.current = id
      const show = (next: SetStateAction<Loading<T>>) => {
        if (id === lastRead.current) setState(next)
      }
      try {
        const data = await load()
        show({ status: 'ready', data, reloadError: null })
      } catch (error) {
        show((current) =>
          isReload && current.status === 'ready'
            ? { ...current, reloadError: error }
            : { status: 'failed', error },
        )
      }
    },
    [load],
  )

  useEffect(() => {
    void read(false)
    return () => {
      lastRead.current = null
    }
  }, [read])

  const reload = useCallback(() => read(true), [read])
  return { state, reload }
}
