import { useState } from 'react'
import { Button } from './Button'
import { TextField } from './TextField'

interface CopyFieldProps {
  label: string
  value: string
  copyLabel: string
  hint?: string
}

export function CopyField({ label, value, copyLabel, hint }: CopyFieldProps) {
  const [answer, setAnswer] = useState('')

  async function copy() {
    try {
      await navigator.clipboard.writeText(value)
      setAnswer('Copiat.')
    } catch {
      setAnswer('Nu s-a putut copia. Selectează textul și copiază-l.')
    }
  }

  return (
    <>
      <TextField
        label={label}
        value={value}
        hint={hint}
        readOnly
        autoComplete="off"
        spellCheck={false}
        onFocus={(event) => event.target.select()}
      />
      <div className="row">
        <Button onClick={() => void copy()}>{copyLabel}</Button>
        <span role="status">{answer}</span>
      </div>
    </>
  )
}
