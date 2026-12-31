import type { Manager } from '../../api/types'
import type { ManagerInput } from './ManagerFields'
import { hasSameName } from './storeFile'

export function managerWith(email: string, managers: Manager[]): Manager | undefined {
  return managers.find((manager) => manager.email === email.trim().toLowerCase())
}

export function managerProblem(saved: Manager, written: ManagerInput): string | null {
  if (!saved.enabled) return `${saved.name} e dezactivat. Activează-l sau alege alt responsabil.`
  if (!hasSameName(saved.name, written.name)) {
    return `${saved.email} e al lui ${saved.name}, nu al lui ${written.name}.`
  }
  return null
}
