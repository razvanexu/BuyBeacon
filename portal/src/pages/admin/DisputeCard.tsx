import { useState } from 'react'
import type { Category, CategoryDispute } from '../../api/types'
import { Badge } from '../../components/Badge'
import { Button } from '../../components/Button'
import { countOf } from '../../components/format'
import { Message } from '../../components/Message'
import { useAction } from '../../components/useAction'
import { categoryLabel } from './categoryLabel'
import { CategorySearch } from './CategorySearch'
import { DisputeVotes } from './DisputeVotes'
import { useCategoryOverride } from './useCategoryOverride'

const NO_CATEGORY = 'na'

interface DisputeCardProps {
  dispute: CategoryDispute
  onChanged: (settledAs?: Category) => Promise<void>
}

export function DisputeCard({ dispute, onChanged }: DisputeCardProps) {
  const { product, category, fixed, choices } = dispute
  const { settle, leaveToVotes } = useCategoryOverride()
  const { isRunning, error, run } = useAction()
  const [open, setOpen] = useState<'search' | 'votes' | null>(null)
  const toggle = (part: 'search' | 'votes') => setOpen(open === part ? null : part)

  const choose = (chosen: Category) =>
    run(async () => {
      await settle(product, chosen.id)
      setOpen(null)
      await onChanged(chosen)
    })

  const leave = () =>
    run(async () => {
      await leaveToVotes(product)
      await onChanged()
    })

  return (
    <article className="card" aria-label={product}>
      <div className="row">
        <h2>{product}</h2>
        {fixed ? <Badge kind="good">Hotărât</Badge> : <Badge kind="waiting">De hotărât</Badge>}
      </div>
      <p>Acum: {categoryLabel(category)}</p>
      {error && <Message kind="error">{error}</Message>}
      <ul className="list choices">
        {choices.map((choice) => (
          <li key={choice.category.id}>
            {choice.category.id !== NO_CATEGORY && (
              <Button
                aria-label={`Alege ${categoryLabel(choice.category)}`}
                disabled={isRunning || (fixed && choice.category.id === category.id)}
                onClick={() => void choose(choice.category)}
              >
                Alege
              </Button>
            )}
            <span>
              {categoryLabel(choice.category)}: {countOf(choice.votes, 'vot', 'voturi')}
            </span>
          </li>
        ))}
      </ul>
      <div className="row">
        <Button aria-expanded={open === 'search'} onClick={() => toggle('search')}>
          Altă categorie
        </Button>
        {choices.length > 0 && (
          <Button aria-expanded={open === 'votes'} onClick={() => toggle('votes')}>
            Voturi
          </Button>
        )}
        {fixed && (
          <Button disabled={isRunning} onClick={() => void leave()}>
            Lasă voturile să decidă
          </Button>
        )}
      </div>
      {open === 'search' && (
        <CategorySearch product={product} disabled={isRunning} onPick={(chosen) => void choose(chosen)} />
      )}
      {open === 'votes' && <DisputeVotes dispute={dispute} onChanged={() => onChanged()} />}
    </article>
  )
}
