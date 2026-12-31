import { type SubmitEvent, useCallback, useState } from 'react'
import type { AuthOptions, Company } from '../../api/types'
import { Button } from '../../components/Button'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { NewPasswordField } from '../../components/NewPasswordField'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'

interface CompanyAccountProps {
  company: Company
  onChanged: (notice: string) => Promise<void>
}

export function CompanyAccount({ company, onChanged }: CompanyAccountProps) {
  const { call } = useSession()
  const { state, reload } = useLoad(useCallback(() => call<AuthOptions>('/auth/options'), [call]))
  return (
    <Loaded state={state} onRetry={reload}>
      {({ accountEmailsEnabled }) =>
        accountEmailsEnabled ? (
          <EmailForm key={company.email} company={company} onChanged={onChanged} />
        ) : (
          <PasswordForm company={company} onChanged={onChanged} />
        )
      }
    </Loaded>
  )
}

function EmailForm({ company, onChanged }: CompanyAccountProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const path = `/admin/companies/${company.id}`

  function changeEmail(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const json = { email: new FormData(event.currentTarget).get('email') }
    void run(async () => {
      const saved = await call<Company>(`${path}/email`, { method: 'PUT', json })
      await onChanged(
        saved.email === company.email
          ? 'Emailul e același.'
          : saved.enabled
            ? `Am trimis un link la ${saved.email}.`
            : 'Emailul a fost schimbat.',
      )
    })
  }

  async function sendLink() {
    await call(`${path}/password-link`, { method: 'POST' })
    await onChanged(`Am trimis un link la ${company.email}.`)
  }

  return (
    <form className="card" onSubmit={changeEmail} aria-label="Contul firmei">
      {error && <Message kind="error">{error}</Message>}
      <TextField
        label="Emailul adminului firmei"
        name="email"
        type="email"
        autoComplete="off"
        required
        defaultValue={company.email}
        hint="Dacă îl schimbi, adresa nouă primește un link, iar parola veche nu mai merge."
      />
      <div className="row">
        <Button type="submit" disabled={isRunning}>
          Schimbă emailul
        </Button>
        {company.enabled && (
          <Button disabled={isRunning} onClick={() => void run(sendLink)}>
            {company.passwordSet ? 'Trimite link de parolă nouă' : 'Retrimite linkul'}
          </Button>
        )}
      </div>
    </form>
  )
}

function PasswordForm({ company, onChanged }: CompanyAccountProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const [passwordsSet, setPasswordsSet] = useState(0)

  function savePassword(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const json = { password: new FormData(event.currentTarget).get('password') }
    void run(async () => {
      await call(`/admin/companies/${company.id}`, { method: 'PATCH', json })
      setPasswordsSet((count) => count + 1)
      await onChanged('Parola a fost schimbată.')
    })
  }

  return (
    <form className="card" key={passwordsSet} onSubmit={savePassword} aria-label="Contul firmei">
      {error && <Message kind="error">{error}</Message>}
      <NewPasswordField label="Parolă nouă" />
      <Button type="submit" disabled={isRunning}>
        Schimbă parola
      </Button>
    </form>
  )
}
