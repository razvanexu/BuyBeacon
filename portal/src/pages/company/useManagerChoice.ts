import { useState } from 'react'
import type { Manager, Store } from '../../api/types'
import { useSession } from '../../session/SessionContext'
import { NEW_MANAGER } from './ManagerChoice'
import { type ManagerInput, readManager } from './ManagerFields'
import { managerProblem, managerWith } from './managerWith'

export interface SavedManager {
  managerId: number | null
  invited: Manager | undefined
}

export function useManagerChoice(saved: Manager[], store?: Store, draft?: ManagerInput | null) {
  const { call } = useSession()
  const [added, setAdded] = useState<Manager[]>([])
  const [picked, setPicked] = useState<string | null>(null)
  const known = draft && managerWith(draft.email, saved)
  const drafted = draft && (known && !managerProblem(known, draft) ? String(known.id) : NEW_MANAGER)
  const chosen = picked ?? drafted ?? String(store?.manager?.id ?? '')

  async function save(form: FormData): Promise<SavedManager> {
    if (chosen === NEW_MANAGER) {
      const manager = await call<Manager>('/company/managers', {
        method: 'POST',
        json: readManager(form),
      })
      setAdded((others) => [...others, manager])
      setPicked(String(manager.id))
      return { managerId: manager.id, invited: manager }
    }
    const managerId = chosen === '' ? null : Number(chosen)
    return { managerId, invited: added.find(({ id }) => id === managerId) }
  }

  return {
    managers: [...saved, ...added.filter(({ id }) => saved.every((known) => known.id !== id))],
    chosen,
    choose: setPicked,
    save,
  }
}
