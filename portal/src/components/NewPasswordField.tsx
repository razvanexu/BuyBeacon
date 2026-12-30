import { useState } from 'react'
import { Button } from './Button'
import { TextField } from './TextField'

const LETTERS = 'abcdefghjkmnpqrstuvwxyz23456789'
const LENGTH = 16

function randomPassword(): string {
  const limit = 256 - (256 % LETTERS.length)
  let password = ''
  while (password.length < LENGTH) {
    const [byte = 255] = crypto.getRandomValues(new Uint8Array(1))
    if (byte < limit) password += LETTERS[byte % LETTERS.length]
  }
  return password
}

export function NewPasswordField({ label }: { label: string }) {
  const [password, setPassword] = useState('')
  return (
    <>
      <TextField
        label={label}
        name="password"
        autoComplete="off"
        spellCheck={false}
        minLength={8}
        required
        value={password}
        onChange={(event) => setPassword(event.target.value)}
        hint="Cel puțin 8 caractere. Copiaz-o și trimite-o firmei."
      />
      <Button onClick={() => setPassword(randomPassword())}>Generează o parolă</Button>
    </>
  )
}
