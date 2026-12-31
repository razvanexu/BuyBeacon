import type { SubmitEvent } from 'react'
import type { Manager } from '../../api/types'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { useAction } from '../../components/useAction'
import { ManagerFields, type ManagerInput, readManager } from './ManagerFields'

interface ManagerFormProps {
  manager?: Manager
  onSave: (input: ManagerInput) => Promise<void>
  onCancel: () => void
}

export function ManagerForm({ manager, onSave, onCancel }: ManagerFormProps) {
  const { isRunning, error, run } = useAction()

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const input = readManager(new FormData(event.currentTarget))
    void run(() => onSave(input))
  }

  return (
    <form
      className="card"
      onSubmit={submit}
      aria-label={manager ? `Modifică ${manager.name}` : 'Responsabil nou'}
    >
      {error && <Message kind="error">{error}</Message>}
      <ManagerFields manager={manager} />
      <div className="row">
        <Button type="submit" look="main" disabled={isRunning}>
          Salvează
        </Button>
        <Button onClick={onCancel}>Renunță</Button>
      </div>
    </form>
  )
}
