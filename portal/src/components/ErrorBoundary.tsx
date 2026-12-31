import { Component, type ReactNode } from 'react'
import { Button } from './Button'
import { Message } from './Message'

export class ErrorBoundary extends Component<{ children: ReactNode }, { hasFailed: boolean }> {
  override state = { hasFailed: false }

  static getDerivedStateFromError() {
    return { hasFailed: true }
  }

  override render() {
    if (!this.state.hasFailed) return this.props.children
    return (
      <main>
        <Message kind="error">Pagina nu a putut fi afișată. Reîncarc-o peste un minut.</Message>
        <Button onClick={() => window.location.reload()}>Reîncarcă pagina</Button>
      </main>
    )
  }
}
