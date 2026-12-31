import type { ReactNode } from 'react'

interface BadgeProps {
  kind: 'good' | 'waiting' | 'bad' | 'plain'
  children: ReactNode
}

export function Badge({ kind, children }: BadgeProps) {
  return <span className={`badge badge-${kind}`}>{children}</span>
}
