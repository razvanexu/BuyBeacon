import type { ReactNode } from 'react'
import { errorMessage } from '../api/errorMessage'
import { Button } from './Button'
import { Message } from './Message'
import type { Loading } from './useLoad'

interface LoadedProps<T> {
  state: Loading<T>
  onRetry: () => void
  children: (data: T) => ReactNode
}

export function Loaded<T>({ state, onRetry, children }: LoadedProps<T>) {
  if (state.status === 'loading') return <p role="status">Se încarcă...</p>
  if (state.status === 'failed') {
    return (
      <>
        <Message kind="error">{errorMessage(state.error)}</Message>
        <Button onClick={onRetry}>Încearcă din nou</Button>
      </>
    )
  }
  return children(state.data)
}
