import type { Category } from '../../api/types'

export function categoryLabel({ name, parentName }: Category): string {
  return parentName ? `${name} (${parentName})` : name
}
