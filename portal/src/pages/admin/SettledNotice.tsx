import type { Category, CategoryDispute } from '../../api/types'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { useAction } from '../../components/useAction'
import { categoryLabel } from './categoryLabel'
import { useCategoryOverride } from './useCategoryOverride'

interface SettledNoticeProps {
  before: CategoryDispute
  category: Category
  onUndone: () => Promise<void>
}

export function SettledNotice({ before, category, onUndone }: SettledNoticeProps) {
  const { settle, leaveToVotes } = useCategoryOverride()
  const { isRunning, error, run } = useAction()

  const undo = () =>
    run(async () => {
      if (before.fixed) await settle(before.product, before.category.id)
      else await leaveToVotes(before.product)
      await onUndone()
    })

  return (
    <div className="notice">
      <Message kind={error ? 'error' : 'success'}>
        <div className="row">
          <span>
            {error ?? `„${before.product}” e acum la ${categoryLabel(category)}.`}
          </span>
          <Button disabled={isRunning} onClick={() => void undo()}>
            Anulează
          </Button>
        </div>
      </Message>
    </div>
  )
}
