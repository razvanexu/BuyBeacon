import { type SubmitEvent, useState } from 'react'
import { Button } from '../../components/Button'
import { TextField } from '../../components/TextField'

interface ProductUploadProps {
  disabled: boolean
  onUpload: (file: File) => Promise<unknown>
}

export function ProductUpload({ disabled, onUpload }: ProductUploadProps) {
  const [file, setFile] = useState<File | null>(null)
  const [isSending, setIsSending] = useState(false)

  async function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    if (!file) return
    setIsSending(true)
    await onUpload(file)
    setIsSending(false)
    form.reset()
    setFile(null)
  }

  return (
    <form className="wide" onSubmit={(event) => void submit(event)} aria-label="Încarcă produsele">
      <TextField
        label="Fișier CSV"
        type="file"
        accept=".csv,text/csv"
        disabled={disabled}
        onChange={(event) => setFile(event.target.files?.[0] ?? null)}
        hint="Coloane: nume, categorie, stoc. Doar numele e obligatoriu. Fișierul înlocuiește toată lista. Actualizează stocul cel puțin o dată pe săptămână, iar pe cel de 1-5 bucăți zilnic."
      />
      <Button type="submit" look="main" disabled={disabled || !file}>
        {isSending ? 'Se încarcă...' : 'Încarcă lista'}
      </Button>
    </form>
  )
}
