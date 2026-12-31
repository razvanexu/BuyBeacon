import { useId, useState } from 'react'
import type { Store } from '../../api/types'
import { Button } from '../../components/Button'
import { ConfirmButton } from '../../components/ConfirmButton'

interface ProductCopyProps {
  stores: Store[]
  hasProducts: boolean
  disabled: boolean
  onCopy: (fromStoreId: string) => void
}

const LABEL = 'Copiază produsele'

export function ProductCopy({ stores, hasProducts, disabled, onCopy }: ProductCopyProps) {
  const id = useId()
  const [fromStoreId, setFromStoreId] = useState('')
  const isDisabled = disabled || fromStoreId === ''

  if (stores.length === 0) return null
  return (
    <>
      <div className="field">
        <label htmlFor={id}>Din alt magazin</label>
        <select
          id={id}
          aria-describedby={`${id}-hint`}
          value={fromStoreId}
          onChange={(event) => setFromStoreId(event.target.value)}
        >
          <option value="">Alege magazinul</option>
          {stores.map((store) => (
            <option key={store.id} value={store.id}>
              {store.name}, {store.address}
            </option>
          ))}
        </select>
        <small id={`${id}-hint`} className="hint">
          Se copiază numele și categoriile, fără stoc.
        </small>
      </div>
      <div className="row">
        {hasProducts ? (
          <ConfirmButton
            label={LABEL}
            question="Înlocuiești lista de acum?"
            confirmLabel="Înlocuiește lista"
            disabled={isDisabled}
            onConfirm={() => onCopy(fromStoreId)}
          />
        ) : (
          <Button disabled={isDisabled} onClick={() => onCopy(fromStoreId)}>
            {LABEL}
          </Button>
        )}
      </div>
    </>
  )
}
