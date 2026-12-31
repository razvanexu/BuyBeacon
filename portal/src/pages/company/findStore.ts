import { UserError } from '../../api/errorMessage'
import type { Store } from '../../api/types'

export function findStore(stores: Store[], id: number): Store {
  const store = stores.find((candidate) => candidate.id === id)
  if (!store) throw new UserError('Magazinul nu există.')
  return store
}
