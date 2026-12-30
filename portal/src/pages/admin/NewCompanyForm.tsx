import type { SubmitEvent } from 'react'
import type { Company } from '../../api/types'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { NewPasswordField } from '../../components/NewPasswordField'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'

interface NewCompanyFormProps {
  onCreated: (company: Company) => void
  onCancel: () => void
}

export function NewCompanyForm({ onCreated, onCancel }: NewCompanyFormProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const json = Object.fromEntries(new FormData(event.currentTarget))
    void run(async () => onCreated(await call('/admin/companies', { method: 'POST', json })))
  }

  return (
    <form className="card" onSubmit={submit} aria-label="Firmă nouă">
      {error && <Message kind="error">{error}</Message>}
      <TextField label="Nume" name="name" maxLength={255} required autoFocus />
      <TextField label="Email" name="email" type="email" autoComplete="off" required />
      <NewPasswordField label="Parolă" />
      <div className="row">
        <Button type="submit" look="main" disabled={isRunning}>
          Creează
        </Button>
        <Button onClick={onCancel}>Renunță</Button>
      </div>
    </form>
  )
}
