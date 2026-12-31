import type { Manager } from '../../api/types'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { StoreForm, type StoreInput } from './StoreForm'
import type { ImportRow, RowState } from './useStoreImport'

interface StoreRowCardProps {
  row: ImportRow
  managers: Manager[]
  isOpen: boolean
  disabled: boolean
  onOpen: () => void
  onClose: () => void
  onPlace: (input: StoreInput, invited: Manager | undefined) => Promise<void>
}

export function StoreRowCard(props: StoreRowCardProps) {
  const { row, managers, isOpen, disabled, onOpen, onClose, onPlace } = props
  const { name, address, manager, state } = row
  const place = 'place' in state ? state.place : null
  const reason = reasonOf(state)

  if (isOpen) {
    return (
      <StoreForm
        draft={{ name, address, manager, place }}
        managers={managers}
        onSave={onPlace}
        onCancel={onClose}
      />
    )
  }
  return (
    <article className="card" aria-label={name}>
      <h3>{name}</h3>
      <p>{address}</p>
      {state.status === 'failed' ? <Message kind="error">{reason}</Message> : <p>{reason}</p>}
      <div className="row">
        <Button disabled={disabled} onClick={onOpen}>
          Pune pe hartă
        </Button>
      </div>
    </article>
  )
}

function reasonOf(state: RowState): string {
  if (state.status === 'failed') return state.message
  if (state.status !== 'unplaced') return 'Nu a fost adăugat încă.'
  if (state.near) {
    return `Ai deja „${state.near.name}” la ${state.near.address}. Dacă e alt magazin, pune-l pe hartă.`
  }
  if (!state.place) return 'Nu am găsit adresa.'
  if (state.place.exact) return 'Nu e clar care e magazinul tău pe hartă.'
  return 'Nu am găsit locul exact.'
}
