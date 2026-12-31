import { useId } from 'react'
import type { Manager } from '../../api/types'
import { ManagerFields, type ManagerInput } from './ManagerFields'

export const NEW_MANAGER = 'new'

interface ManagerChoiceProps {
  managers: Manager[]
  chosen: string
  onChoose: (value: string) => void
  draft?: ManagerInput | null
}

export function ManagerChoice({ managers, chosen, onChoose, draft }: ManagerChoiceProps) {
  const id = useId()
  return (
    <>
      <div className="field">
        <label htmlFor={id}>Responsabil</label>
        <select id={id} value={chosen} onChange={(event) => onChoose(event.target.value)}>
          <option value="">Nimeni</option>
          {managers
            .filter((manager) => manager.enabled || String(manager.id) === chosen)
            .map((manager) => (
              <option key={manager.id} value={manager.id}>
                {manager.enabled ? manager.name : `${manager.name} (dezactivat)`}
              </option>
            ))}
          <option value={NEW_MANAGER}>Responsabil nou...</option>
        </select>
        <small className="hint">Încarcă produsele acestui magazin.</small>
      </div>
      {chosen === NEW_MANAGER && <ManagerFields draft={draft} />}
    </>
  )
}
