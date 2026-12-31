import { type SubmitEvent, useState } from 'react'
import { Link } from 'react-router'
import { request } from '../../api/client'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { COMPANY } from '../../session/sections'
import { PublicPage } from './PublicPage'

export function ForgottenPasswordPage() {
  const { isRunning, error, run } = useAction()
  const [sentTo, setSentTo] = useState<string | null>(null)

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const email = new FormData(event.currentTarget).get('email') as string
    setSentTo(null)
    void run(async () => {
      await request('/company/auth/password-link', { method: 'POST', json: { email } })
      setSentTo(email)
    })
  }

  return (
    <PublicPage title="Parolă nouă">
      {error && <Message kind="error">{error}</Message>}
      {sentTo && (
        <Message kind="success">
          Dacă {sentTo} are cont, primește un link în câteva minute. Verifică și la spam.
        </Message>
      )}
      <form onSubmit={submit}>
        <TextField label="Email" name="email" type="email" autoComplete="username" required />
        <Button type="submit" look="main" disabled={isRunning}>
          Trimite-mi un link
        </Button>
      </form>
      <p>
        <Link to={COMPANY.path}>Înapoi la conectare</Link>
      </p>
    </PublicPage>
  )
}
