import { type SubmitEvent, useState } from 'react'
import { Button } from '../../components/Button'
import { countOf } from '../../components/format'
import { saveFile } from '../../components/saveFile'
import { TextField } from '../../components/TextField'
import { STORE_FILE_MODEL, type StoreRowProblem } from './storeFile'

interface StoreFileFormProps {
  disabled: boolean
  problems: StoreRowProblem[]
  onUpload: (file: File) => Promise<unknown>
}

export function StoreFileForm({ disabled, problems, onUpload }: StoreFileFormProps) {
  const [file, setFile] = useState<File | null>(null)

  async function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    if (!file) return
    await onUpload(file)
    form.reset()
    setFile(null)
  }

  return (
    <>
      {problems.length > 0 && (
        <div className="table">
          <table aria-label="Greșeli în fișier">
            <caption>
              {countOf(problems.length, 'greșeală', 'greșeli')}. Nu am adăugat nimic.
            </caption>
            <thead>
              <tr>
                <th scope="col">Rând</th>
                <th scope="col">Problemă</th>
              </tr>
            </thead>
            <tbody>
              {problems.map(({ row, problem }) => (
                <tr key={row}>
                  <td>{row}</td>
                  <td>{problem}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <form className="card wide" onSubmit={(event) => void submit(event)} aria-label="Fișierul">
        <TextField
          label="Fișier CSV"
          type="file"
          accept=".csv,text/csv"
          disabled={disabled}
          onChange={(event) => setFile(event.target.files?.[0] ?? null)}
          hint="Coloane: magazin, adresa, cod postal, responsabil, email, telefon. Primele trei sunt obligatorii. Scrie adresa cu stradă, număr și localitate."
        />
        <p>Responsabilii noi primesc pe email un link ca să-și pună parola.</p>
        <div className="row">
          <Button type="submit" look="main" disabled={disabled || !file}>
            Adaugă magazinele
          </Button>
          <Button
            onClick={() =>
              saveFile(new Blob([STORE_FILE_MODEL], { type: 'text/csv' }), 'Magazine.csv')
            }
          >
            Descarcă un model
          </Button>
        </div>
      </form>
    </>
  )
}
