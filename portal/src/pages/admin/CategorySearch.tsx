import { type SubmitEvent, useState } from 'react'
import type { Category } from '../../api/types'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'
import { categoryLabel } from './categoryLabel'

interface CategorySearchProps {
  product: string
  disabled: boolean
  onPick: (category: Category) => void
}

export function CategorySearch({ product, disabled, onPick }: CategorySearchProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const [found, setFound] = useState<Category[] | null>(null)

  function search(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const query = new URLSearchParams({
      q: new FormData(event.currentTarget).get('q') as string,
    })
    void run(async () => setFound(await call<Category[]>(`/taxonomy/search?${query}`)))
  }

  return (
    <>
      <form onSubmit={search} aria-label="Altă categorie">
        <TextField label="Caută o categorie" name="q" defaultValue={product} required autoFocus />
        <Button type="submit" disabled={isRunning}>
          Caută
        </Button>
      </form>
      {error && <Message kind="error">{error}</Message>}
      {found?.length === 0 && <p>Nicio categorie găsită. Încearcă alt cuvânt.</p>}
      {found && (
        <ul className="list choices" aria-label="Categorii găsite">
          {found.map((category) => (
            <li key={category.id}>
              <Button
                aria-label={`Alege ${categoryLabel(category)}`}
                disabled={disabled}
                onClick={() => onPick(category)}
              >
                Alege
              </Button>
              <span>{categoryLabel(category)}</span>
            </li>
          ))}
        </ul>
      )}
    </>
  )
}
