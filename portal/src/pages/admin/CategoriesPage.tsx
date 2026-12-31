import { useCallback, useState } from 'react'
import type { Category, CategoryDispute } from '../../api/types'
import { Button } from '../../components/Button'
import { Loaded } from '../../components/Loaded'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { DisputeCard } from './DisputeCard'
import { SettledNotice } from './SettledNotice'

const PAGE_SIZE = 50

export function CategoriesPage() {
  const [offset, setOffset] = useState(0)
  return (
    <>
      <h1>Categorii</h1>
      <p>
        Produse la care oamenii au ales categorii diferite. Cine a votat își păstrează categoria.
        Pentru toți ceilalți hotărăști tu.
      </p>
      <Disputes key={offset} offset={offset} onMove={setOffset} />
    </>
  )
}

interface DisputesProps {
  offset: number
  onMove: (offset: number) => void
}

function Disputes({ offset, onMove }: DisputesProps) {
  const { call } = useSession()
  const [settled, setSettled] = useState<{ before: CategoryDispute; category: Category } | null>(
    null,
  )
  const { state, reload } = useLoad(
    useCallback(
      () =>
        call<CategoryDispute[]>(
          `/admin/product-categories/disputes?offset=${offset}&limit=${PAGE_SIZE + 1}`,
        ),
      [call, offset],
    ),
  )

  async function show(dispute: CategoryDispute, category?: Category) {
    setSettled(category ? { before: dispute, category } : null)
    await reload()
  }

  return (
    <Loaded state={state} onRetry={reload}>
      {(disputes) => (
        <>
          {settled && (
            <SettledNotice
              key={`${settled.before.product}|${settled.category.id}`}
              {...settled}
              onUndone={() => show(settled.before)}
            />
          )}
          {disputes.length === 0 && (
            <p>{offset === 0 ? 'Nu e nimic de hotărât.' : 'Pe pagina asta nu mai e nimic.'}</p>
          )}
          <ul className="list">
            {disputes.slice(0, PAGE_SIZE).map((dispute) => (
              <li key={dispute.product}>
                <DisputeCard dispute={dispute} onChanged={(category) => show(dispute, category)} />
              </li>
            ))}
          </ul>
          <div className="row">
            {offset > 0 && <Button onClick={() => onMove(offset - PAGE_SIZE)}>Înapoi</Button>}
            {disputes.length > PAGE_SIZE && (
              <Button onClick={() => onMove(offset + PAGE_SIZE)}>Următoarele</Button>
            )}
          </div>
        </>
      )}
    </Loaded>
  )
}
