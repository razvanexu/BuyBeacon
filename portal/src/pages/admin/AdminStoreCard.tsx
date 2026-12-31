import { type SubmitEvent, useState } from 'react'
import { ApiError } from '../../api/client'
import { UserError } from '../../api/errorMessage'
import type { CompanyStore, StoreStatus } from '../../api/types'
import { Badge } from '../../components/Badge'
import { Button } from '../../components/Button'
import { MapLinks } from '../../components/MapLinks'
import { Message } from '../../components/Message'
import { StoreStatusBadge } from '../../components/StoreStatusBadge'
import { TextArea } from '../../components/TextArea'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'

interface AdminStoreCardProps {
  entry: CompanyStore
  stores: CompanyStore[]
  onChanged: () => Promise<void>
}

export function AdminStoreCard({ entry, stores, onChanged }: AdminStoreCardProps) {
  const { store, companyName, companyEnabled } = entry
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const [isDisabling, setIsDisabling] = useState(false)

  async function changeStatus(status: StoreStatus, reason?: string) {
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
          other.store.status === 'ACTIVE' &&
          other.store.shopId === store.shopId,
      )
      if (failure.code !== 'STORE_ALREADY_CLAIMED' || !holder) throw failure
      throw new UserError(
        `Magazinul de pe hartă e deja al firmei ${holder.companyName}, ` +
          `magazinul „${holder.store.name}”. Dezactivează-l întâi pe acela.`,
      )
    }
    setIsDisabling(false)
    await onChanged()
  }

  function disable(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const reason = new FormData(event.currentTarget).get('reason') as string
    void run(() => changeStatus('DISABLED', reason))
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
      {store.manager && <p>Responsabil: {store.manager.name}</p>}
      <MapLinks store={store} />
      {store.disabledReason && <p>Motiv: {store.disabledReason}</p>}
      {error && <Message kind="error">{error}</Message>}
      {store.status === 'DISABLED' ? (
        <div className="row">
          <Button
            look="main"
            disabled={isRunning}
            onClick={() => void run(() => changeStatus('ACTIVE'))}
          >
            Activează
          </Button>
        </div>
      ) : isDisabling ? (
        <form onSubmit={disable}>
          <TextArea
            label="De ce îl dezactivezi? Firma vede motivul."
            name="reason"
            maxLength={500}
            required
            autoFocus
          />
          <div className="row">
            <Button type="submit" look="danger" disabled={isRunning}>
              Dezactivează
            </Button>
            <Button onClick={() => setIsDisabling(false)}>Renunță</Button>
          </div>
        </form>
      ) : (
        <div className="row">
          <Button look="danger" disabled={isRunning} onClick={() => setIsDisabling(true)}>
            Dezactivează...
          </Button>
        </div>
      )}
    </article>
  )
}
