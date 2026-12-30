import type { StoreStatus } from '../api/types'
import { Badge } from './Badge'

const LOOKS = {
  PENDING: { kind: 'waiting', label: 'În așteptare' },
  APPROVED: { kind: 'good', label: 'Aprobat' },
  REJECTED: { kind: 'bad', label: 'Respins' },
} as const

export function StoreStatusBadge({ status }: { status: StoreStatus }) {
  const { kind, label } = LOOKS[status]
  return <Badge kind={kind}>{label}</Badge>
}
