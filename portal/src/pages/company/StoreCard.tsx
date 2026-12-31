import { Link } from 'react-router'
import { ApiError } from '../../api/client'
import type { Store } from '../../api/types'
import { ConfirmButton } from '../../components/ConfirmButton'
import { dateTime } from '../../components/format'
import { Message } from '../../components/Message'
import { StoreStatusBadge } from '../../components/StoreStatusBadge'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'

interface StoreCardProps {
  store: Store
  isOnly: boolean
  onChanged: () => Promise<void>
}

export function StoreCard({ store, isOnly, onChanged }: StoreCardProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()

  async function remove() {
    try {
      await call(`/company/stores/${store.id}?version=${store.version}`, { method: 'DELETE' })
      await onChanged()
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'STORE_CHANGED') await onChanged()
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
      {!isOnly && <ProductsState store={store} />}
      {error && <Message kind="error">{error}</Message>}
      <div className="row">
        {!isOnly && (
          <Link className="button button-main" to={`/firma/magazine/${store.id}/produse`}>
            Produse
          </Link>
        )}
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

function ProductsState({ store }: { store: Store }) {
  if (!store.hasProducts || !store.productsUploadedAt) return <p>Nu are produse.</p>
  if (store.productsOutdated) {
    return (
      <Message kind="warning">Magazinul s-a mutat. Încarcă din nou lista de produse.</Message>
    )
  }
  return <p>Produse actualizate: {dateTime(store.productsUploadedAt)}</p>
}
