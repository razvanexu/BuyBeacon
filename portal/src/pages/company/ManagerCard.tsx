import { useState } from 'react'
import type { Manager, Store } from '../../api/types'
import { Badge } from '../../components/Badge'
import { Button } from '../../components/Button'
import { ConfirmButton } from '../../components/ConfirmButton'
import { Message } from '../../components/Message'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'
import { linkSent } from './linkSent'
import type { ManagerInput } from './ManagerFields'
import { ManagerForm } from './ManagerForm'

interface ManagerCardProps {
  manager: Manager
  stores: Store[]
  onChanged: (notice: string) => Promise<void>
}

export function ManagerCard({ manager, stores, onChanged }: ManagerCardProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const [isEditing, setIsEditing] = useState(false)
  const path = `/company/managers/${manager.id}`

  async function save(input: ManagerInput) {
    const changes: Partial<ManagerInput> = {}
    if (input.name !== manager.name) changes.name = input.name
    if (input.email !== manager.email) changes.email = input.email
    if (input.phone !== (manager.phone ?? '')) changes.phone = input.phone
    const saved = await call<Manager>(path, { method: 'PATCH', json: changes })
    setIsEditing(false)
    const hasNewEmail = changes.email !== undefined && saved.email !== manager.email
    await onChanged(
      hasNewEmail && saved.enabled ? linkSent(saved) : `„${saved.name}” a fost salvat.`,
    )
  }

  async function setEnabled(enabled: boolean) {
    const { name } = await call<Manager>(path, { method: 'PATCH', json: { enabled } })
    await onChanged(`„${name}” a fost ${enabled ? 'activat' : 'dezactivat'}.`)
  }

  async function sendLink() {
    await call(`${path}/password-link`, { method: 'POST' })
    await onChanged(linkSent(manager))
  }

  if (isEditing) {
    return <ManagerForm manager={manager} onSave={save} onCancel={() => setIsEditing(false)} />
  }
  return (
    <article className="card" aria-label={manager.name}>
      <div className="row">
        <h2>{manager.name}</h2>
        {!manager.enabled && <Badge kind="bad">Dezactivat</Badge>}
        {manager.enabled && !manager.passwordSet && <Badge kind="waiting">Fără parolă încă</Badge>}
      </div>
      <p>{manager.email}</p>
      {manager.phone && <p>{manager.phone}</p>}
      <p>
        {stores.length === 0
          ? 'Nu are niciun magazin.'
          : `Magazine: ${stores.map((store) => store.name).join(', ')}`}
      </p>
      {error && <Message kind="error">{error}</Message>}
      <div className="row">
        <Button onClick={() => setIsEditing(true)}>Modifică</Button>
        {manager.enabled && !manager.passwordSet && (
          <Button disabled={isRunning} onClick={() => void run(sendLink)}>
            Retrimite linkul
          </Button>
        )}
        {manager.enabled ? (
          <ConfirmButton
            label="Dezactivează"
            question="Nu mai poate intra în portal."
            confirmLabel="Dezactivează responsabilul"
            disabled={isRunning}
            onConfirm={() => void run(() => setEnabled(false))}
          />
        ) : (
          <Button disabled={isRunning} onClick={() => void run(() => setEnabled(true))}>
            Activează
          </Button>
        )}
      </div>
    </article>
  )
}
