import { useCallback } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import type { Company, Store } from '../../api/types'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { StoreCard } from './StoreCard'

export function StoresPage() {
  const { call } = useSession()
  const { notice } = (useLocation().state ?? {}) as { notice?: string }
  const navigate = useNavigate()
  const { state, reload } = useLoad(
    useCallback(
      () => Promise.all([call<Company>('/company/me'), call<Store[]>('/company/stores')]),
      [call],
    ),
  )

  function refresh() {
    void navigate('/firma', { replace: true })
    reload()
  }

  return (
    <Loaded state={state} onRetry={reload}>
      {([company, stores]) => (
        <>
          <div className="row">
            <h1>{company.name}</h1>
            <Link className="button button-main" to="/firma/magazin-nou">
              Magazin nou
            </Link>
          </div>
          {notice && <Message kind="success">{notice}</Message>}
          {stores.length === 0 && <p>Adaugă primul magazin, ca să apară în aplicație.</p>}
          <ul className="list">
            {stores.map((store) => (
              <li key={store.id}>
                <StoreCard store={store} onChanged={refresh} />
              </li>
            ))}
          </ul>
        </>
      )}
    </Loaded>
  )
}
