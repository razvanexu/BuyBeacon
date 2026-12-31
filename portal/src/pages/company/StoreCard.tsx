import { Link } from 'react-router'
import { ApiError } from '../../api/client'
import type { Store } from '../../api/types'
import { ConfirmButton } from '../../components/ConfirmButton'
import { Message } from '../../components/Message'
import { StoreStatusBadge } from '../../components/StoreStatusBadge'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'

interface StoreCardProps {
  store: Store
  onChanged: () => void
}

export function StoreCard({ store, onChanged }: StoreCardProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()

  async function remove() {
    try {
      await call(`/company/stores/${store.id}?version=${store.version}`, { method: 'DELETE' })
      onChanged()
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'STORE_CHANGED') onChanged()
      throw failure
    }
  }

  return (
    <article className="card" aria-label={store.name}>
      <div className="row">
        <h2>{store.name}</h2>
        <StoreStatusBadge status={store.status} />
      </div>
      <p>{store.address}</p>
      {store.status === 'PENDING' && <p>Apare în aplicație după ce îl aprobăm.</p>}
      {store.status === 'REJECTED' && (
        <Message kind="warning">
          {store.rejectionReason} Modifică magazinul ca să îl verificăm din nou.
        </Message>
      )}
      {error && <Message kind="error">{error}</Message>}
      <div className="row">
        <Link className="button" to={`/firma/magazine/${store.id}`}>
          Modifică
        </Link>
        <ConfirmButton
          label="Șterge"
          question="Se șterge și lista lui de produse."
          confirmLabel="Șterge magazinul"
          disabled={isRunning}
          onConfirm={() => void run(remove)}
        />
      </div>
    </article>
  )
}
