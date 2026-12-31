import type { ReactNode } from 'react'
import { errorMessage } from '../api/errorMessage'
import { Button } from './Button'
import { Message } from './Message'
import type { Loading } from './useLoad'

interface LoadedProps<T> {
  state: Loading<T>
  onRetry: () => Promise<void>
  children: (data: T) => ReactNode
}

export function Loaded<T>({ state, onRetry, children }: LoadedProps<T>) {
  if (state.status === 'loading') return <p role="status">Se încarcă...</p>
  const retry = <Button onClick={() => void onRetry()}>Încearcă din nou</Button>
  if (state.status === 'failed') {
    return (
      <>
        <Message kind="error">{errorMessage(state.error)}</Message>
        {retry}
      </>
    )
  }
  return (
    <>
      {state.reloadError !== null && (
        <Message kind="warning">
          <p>Datele de mai jos pot fi vechi. {errorMessage(state.reloadError)}</p>
          {retry}
        </Message>
      )}
      {children(state.data)}
    </>
  )
}
