import type { SubmitEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { request } from '../../api/client'
import { UserError } from '../../api/errorMessage'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { COMPANY } from '../../session/sections'
import { saveToken } from '../../session/tokens'
import { PublicPage } from './PublicPage'

export function PasswordPage() {
  const link = useLocation().hash.slice(1)
  const navigate = useNavigate()
  const { isRunning, error, run } = useAction()

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    void run(async () => {
      const password = form.get('password') as string
      if (password !== form.get('again')) throw new UserError('Parolele nu sunt la fel.')
      const answer = await request<{ token: string }>('/company/auth/password', {
        method: 'POST',
        json: { token: link, password },
      })
      saveToken(COMPANY, answer.token)
      await navigate(COMPANY.path, { replace: true })
    })
  }

  return (
    <PublicPage title="Pune-ți parola">
      {error && <Message kind="error">{error}</Message>}
      <form onSubmit={submit}>
        <TextField
          label="Parolă"
          name="password"
          type="password"
          autoComplete="new-password"
          minLength={8}
          required
          autoFocus
          hint="Cel puțin 8 caractere."
        />
        <TextField
          label="Încă o dată"
          name="again"
          type="password"
          autoComplete="new-password"
          required
        />
        <Button type="submit" look="main" disabled={isRunning}>
          {isRunning ? 'Se salvează...' : 'Salvează parola'}
        </Button>
      </form>
      <p>
        <Link to="/firma/parola-uitata">Trimite-mi alt link</Link>
      </p>
    </PublicPage>
  )
}
