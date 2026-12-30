import type { ReactNode } from 'react'

interface MessageProps {
  kind: 'error' | 'warning' | 'success' | 'info'
  children: ReactNode
}

export function Message({ kind, children }: MessageProps) {
  return (
    <div className={`message message-${kind}`} role={kind === 'error' ? 'alert' : 'status'}>
      {children}
    </div>
  )
}
