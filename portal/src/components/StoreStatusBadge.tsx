import type { StoreStatus } from '../api/types'
import { Badge } from './Badge'

const LOOKS = {
  ACTIVE: { kind: 'good', label: 'Activ' },
  DISABLED: { kind: 'bad', label: 'Dezactivat' },
} as const

export function StoreStatusBadge({ status }: { status: StoreStatus }) {
  const { kind, label } = LOOKS[status]
  return <Badge kind={kind}>{label}</Badge>
}
