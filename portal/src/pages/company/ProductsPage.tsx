import { useCallback } from 'react'
import { Link, useParams } from 'react-router'
import type { Store } from '../../api/types'
import { Loaded } from '../../components/Loaded'
import { StoreStatusBadge } from '../../components/StoreStatusBadge'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { findStore } from './findStore'
import { StoreProducts } from './StoreProducts'

export function ProductsPage() {
  const id = Number(useParams().id)
  const { call } = useSession()
  const { state, reload } = useLoad(
    useCallback(async () => {
      const stores = await call<Store[]>('/company/stores')
      return { store: findStore(stores, id), stores }
    }, [call, id]),
  )
  return (
    <>
      <p>
        <Link to="/firma">Înapoi la magazine</Link>
      </p>
      <Loaded state={state} onRetry={reload}>
        {({ store, stores }) => (
          <>
            <div className="row">
              <h1>{store.name}</h1>
              <StoreStatusBadge status={store.status} />
            </div>
            <p>{store.address}</p>
            <StoreProducts key={store.id} store={store} stores={stores} onChanged={reload} />
          </>
        )}
      </Loaded>
    </>
  )
}
