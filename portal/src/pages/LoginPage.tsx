import type { SubmitEvent } from 'react'
import { Link } from 'react-router'
import { Button } from '../components/Button'
import { Message } from '../components/Message'
import { TextField } from '../components/TextField'
import { useAction } from '../components/useAction'
import type { Section } from '../session/sections'

interface LoginPageProps {
  section: Section
  notice: string | null
  onLogin: (email: string, password: string) => Promise<void>
}

export function LoginPage({ section, notice, onLogin }: LoginPageProps) {
  const { title, forgottenPasswordPath } = section
  const { isRunning, error, run } = useAction()
  const message = error ?? notice

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    void run(() => onLogin(form.get('email') as string, form.get('password') as string))
  }

  return (
    <main className="login">
      <title>{`${title} · BuyBeacon`}</title>
      <h1>BuyBeacon</h1>
      <p>{title}</p>
      {message && <Message kind={error ? 'error' : 'info'}>{message}</Message>}
      <form onSubmit={submit}>
        <TextField label="Email" name="email" type="email" autoComplete="username" required />
        <TextField
          label="Parolă"
          name="password"
          type="password"
          autoComplete="current-password"
          required
        />
        <Button type="submit" look="main" disabled={isRunning}>
          {isRunning ? 'Se conectează...' : 'Conectează-te'}
        </Button>
      </form>
      {forgottenPasswordPath && (
        <p>
          <Link to={forgottenPasswordPath}>Ai uitat parola?</Link>
        </p>
      )}
    </main>
  )
}
