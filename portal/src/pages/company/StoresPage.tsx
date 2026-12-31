import { useCallback } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import type { Store } from '../../api/types'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { useAccount } from './AccountContext'
import { StoreCard } from './StoreCard'
import { StoreProducts } from './StoreProducts'

export function StoresPage() {
  const { call } = useSession()
  const { notice } = (useLocation().state ?? {}) as { notice?: string }
  const navigate = useNavigate()
  const account = useAccount()
  const isAdmin = account.role === 'ADMIN'
  const { state, reload } = useLoad(useCallback(() => call<Store[]>('/company/stores'), [call]))

  function refresh() {
    void navigate('/firma', { replace: true })
    return reload()
  }

  return (
    <Loaded state={state} onRetry={reload}>
      {(stores) => (
        <>
          <div className="row">
            <h1>{account.name}</h1>
            {isAdmin && (
              <>
                <Link className="button button-main" to="/firma/magazin-nou">
                  Magazin nou
                </Link>
                <Link className="button" to="/firma/mai-multe-magazine">
                  Mai multe magazine
                </Link>
              </>
            )}
          </div>
          {notice && <Message kind="success">{notice}</Message>}
          {stores.length === 0 && (
            <p>
              {isAdmin
                ? 'Adaugă primul magazin, ca să apară în aplicație.'
                : 'Nu ai niciun magazin deocamdată.'}
            </p>
          )}
          <ul className="list">
            {stores.map((store) => (
              <li key={store.id}>
                <StoreCard store={store} isOnly={stores.length === 1} onChanged={refresh} />
              </li>
            ))}
          </ul>
          {stores.length === 1 && stores[0] && (
            <StoreProducts
              key={stores[0].id}
              store={stores[0]}
              stores={stores}
              onChanged={reload}
            />
          )}
        </>
      )}
    </Loaded>
  )
}
