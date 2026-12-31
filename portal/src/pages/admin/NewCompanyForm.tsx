import { type SubmitEvent, useCallback } from 'react'
import type { AuthOptions, Company } from '../../api/types'
import { Button } from '../../components/Button'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { NewPasswordField } from '../../components/NewPasswordField'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'

interface NewCompanyFormProps {
  onCreated: (company: Company) => void
  onCancel: () => void
}

export function NewCompanyForm({ onCreated, onCancel }: NewCompanyFormProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const { state, reload } = useLoad(useCallback(() => call<AuthOptions>('/auth/options'), [call]))

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const json = Object.fromEntries(new FormData(event.currentTarget))
    void run(async () => onCreated(await call('/admin/companies', { method: 'POST', json })))
  }

  return (
    <Loaded state={state} onRetry={reload}>
      {({ accountEmailsEnabled }) => (
        <form className="card" onSubmit={submit} aria-label="Firmă nouă">
          {error && <Message kind="error">{error}</Message>}
          <TextField label="Numele firmei" name="name" maxLength={255} required autoFocus />
          <TextField
            label="Emailul adminului ei"
            name="email"
            type="email"
            autoComplete="off"
            required
            hint={accountEmailsEnabled ? 'Primește un link ca să-și pună parola.' : undefined}
          />
          {!accountEmailsEnabled && <NewPasswordField label="Parolă" />}
          <div className="row">
            <Button type="submit" look="main" disabled={isRunning}>
              Creează
            </Button>
            <Button onClick={onCancel}>Renunță</Button>
          </div>
        </form>
      )}
    </Loaded>
  )
}
