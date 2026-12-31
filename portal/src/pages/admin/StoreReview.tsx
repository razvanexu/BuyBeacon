import { type SubmitEvent, useState } from 'react'
import { ApiError } from '../../api/client'
import { UserError } from '../../api/errorMessage'
import type { CompanyStore } from '../../api/types'
import { Badge } from '../../components/Badge'
import { Button } from '../../components/Button'
import { MapLinks } from '../../components/MapLinks'
import { Message } from '../../components/Message'
import { StoreStatusBadge } from '../../components/StoreStatusBadge'
import { TextArea } from '../../components/TextArea'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'

interface StoreReviewProps {
  entry: CompanyStore
  stores: CompanyStore[]
  onChanged: () => Promise<void>
}

export function StoreReview({ entry, stores, onChanged }: StoreReviewProps) {
  const { store, companyName, companyEnabled } = entry
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const [isRejecting, setIsRejecting] = useState(false)

  async function review(status: 'APPROVED' | 'REJECTED', reason?: string) {
    try {
      await call(`/admin/stores/${store.id}/status`, {
        method: 'PATCH',
        json: { status, reason, version: store.version },
      })
    } catch (failure) {
      if (!(failure instanceof ApiError)) throw failure
      if (failure.code === 'STORE_CHANGED') await onChanged()
      const holder = stores.find(
        (other) =>
          other.store.id !== store.id &&
          other.store.status === 'APPROVED' &&
          other.store.shopId === store.shopId,
      )
      if (failure.code !== 'STORE_ALREADY_CLAIMED' || !holder) throw failure
      throw new UserError(
        `Locul de pe hartă e deja aprobat pentru ${holder.companyName}, ` +
          `magazinul „${holder.store.name}”. Respinge-l întâi pe acela.`,
      )
    }
    setIsRejecting(false)
    await onChanged()
  }

  function reject(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const reason = new FormData(event.currentTarget).get('reason') as string
    void run(() => review('REJECTED', reason))
  }

  return (
    <article className="card" aria-label={store.name}>
      <div className="row">
        <h2>{store.name}</h2>
        <StoreStatusBadge status={store.status} />
        {!companyEnabled && <Badge kind="bad">Firmă dezactivată</Badge>}
      </div>
      <p>{companyName}</p>
      <p>{store.address}</p>
      <MapLinks store={store} />
      {store.rejectionReason && <p>Motivul respingerii: {store.rejectionReason}</p>}
      {error && <Message kind="error">{error}</Message>}
      {isRejecting ? (
        <form onSubmit={reject}>
          <TextArea label="De ce îl respingi?" name="reason" maxLength={500} required autoFocus />
          <div className="row">
            <Button type="submit" look="danger" disabled={isRunning}>
              Respinge
            </Button>
            <Button onClick={() => setIsRejecting(false)}>Renunță</Button>
          </div>
        </form>
      ) : (
        <div className="row">
          {store.status !== 'APPROVED' && (
            <Button
              look="main"
              disabled={isRunning}
              onClick={() => void run(() => review('APPROVED'))}
            >
              Aprobă
            </Button>
          )}
          {store.status !== 'REJECTED' && (
            <Button look="danger" disabled={isRunning} onClick={() => setIsRejecting(true)}>
              Respinge...
            </Button>
          )}
        </div>
      )}
    </article>
  )
}
