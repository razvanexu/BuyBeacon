import { useCallback } from 'react'
import type { CategoryDispute, CategoryVote } from '../../api/types'
import { ConfirmButton } from '../../components/ConfirmButton'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { useAction } from '../../components/useAction'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { categoryLabel } from './categoryLabel'

interface DisputeVotesProps {
  dispute: CategoryDispute
  onChanged: () => Promise<void>
}

export function DisputeVotes({ dispute: { product, choices }, onChanged }: DisputeVotesProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const query = new URLSearchParams({ product }).toString()
  const { state, reload } = useLoad(
    useCallback(
      () => call<CategoryVote[]>(`/admin/product-categories/votes?${query}`),
      [call, query],
    ),
  )

  const remove = (userId: number) =>
    run(async () => {
      await call(`/admin/product-categories/votes?${query}&userId=${userId}`, { method: 'DELETE' })
      await Promise.all([reload(), onChanged()])
    })

  function chosenBy({ categoryId }: CategoryVote): string {
    const choice = choices.find(({ category }) => category.id === categoryId)
    return choice ? categoryLabel(choice.category) : 'altă categorie'
  }

  return (
    <Loaded state={state} onRetry={reload}>
      {(votes) => (
        <>
          {error && <Message kind="error">{error}</Message>}
          <ul className="list choices" aria-label="Voturi">
            {votes.map((vote) => (
              <li key={vote.userId}>
                <span>
                  Utilizatorul {vote.userId}: {chosenBy(vote)}
                </span>
                <ConfirmButton
                  label="Șterge votul"
                  question="Ștergi votul?"
                  confirmLabel="Șterge"
                  disabled={isRunning}
                  onConfirm={() => void remove(vote.userId)}
                />
              </li>
            ))}
          </ul>
        </>
      )}
    </Loaded>
  )
}
